package com.fastpay.app

import android.content.Context
import android.content.SharedPreferences
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.*

data class TransactionRecord(
    val id: String,
    val type: String,  // "online" | "offline"
    val role: String,  // "sender" | "receiver"
    val peerId: String,
    val amount: String,
    val nonce: String,
    val status: String,  // "pending" | "completed" | "failed" | "frozen"
    val createdAt: Date
)

/**
 * Transaction Engine - Kotlin wrapper around C++ native code
 * 
 * This class uses JNI to call the original C++ TransactionEngine code,
 * keeping all the cryptographic and business logic in C++ while
 * providing a Kotlin API for the Android UI.
 */
class TransactionEngine(private val context: Context) {
    
    private val prefs: SharedPreferences = 
        context.getSharedPreferences("fastpay_prefs", Context.MODE_PRIVATE)
    private val client = OkHttpClient()
    private val nativeEngine = NativeTransactionEngine()
    
    private var accountFrozen = false
    private var serverBaseUrl = ServerConfig.CURRENT_SERVER
    private val localHistory = mutableListOf<TransactionRecord>()
    
    // Callbacks
    var onAccountFrozen: (() -> Unit)? = null
    var onOnlineTransactionCompleted: ((String) -> Unit)? = null
    var onOnlineTransactionFailed: ((String) -> Unit)? = null
    var onOfflineTransactionVerified: ((String) -> Unit)? = null
    var onOfflineVerificationFailed: (() -> Unit)? = null
    var onHistoryUpdated: (() -> Unit)? = null
    
    companion object {
        // Use C++ native methods via JNI
        fun getTimestampNonce(): String {
            return NativeTransactionEngine.getTimestampNonce()
        }
        
        fun publicKeyFromPhoneNumber(phoneNumber: String): ByteArray {
            return NativeTransactionEngine.publicKeyFromPhoneNumber(phoneNumber)
        }
        
        fun publicKeyHexFromPhoneNumber(phoneNumber: String): String {
            return NativeTransactionEngine.publicKeyHexFromPhoneNumber(phoneNumber)
        }
        
        fun generateTransactionId(): String {
            return NativeTransactionEngine.generateTransactionId()
        }
    }
    
    // PIN Management using C++ hashing
    fun setPin(pin: String): Boolean {
        if (pin.length !in 4..6) return false
        val hashed = NativeTransactionEngine.hashPin(pin)
        prefs.edit().putString("upi_pin_hash", hashed).apply()
        return true
    }
    
    fun verifyPin(pin: String): Boolean {
        val stored = prefs.getString("upi_pin_hash", "") ?: ""
        if (stored.isEmpty()) return false
        return NativeTransactionEngine.verifyPinHash(pin, stored)
    }
    
    fun hasPinSet(): Boolean {
        return prefs.contains("upi_pin_hash")
    }
    
    fun changePin(oldPin: String, newPin: String): Boolean {
        if (!verifyPin(oldPin)) return false
        return setPin(newPin)
    }
    
    // Transaction ID verification
    fun checkTransactionIdMatch(localTransactionId: String, serverTransactionId: String): Boolean {
        val match = localTransactionId == serverTransactionId
        if (!match) {
            freezeAccountOnVerificationFailure()
        }
        return match
    }
    
    fun setServerBaseUrl(baseUrl: String) {
        serverBaseUrl = baseUrl.trimEnd('/')
    }
    
    fun getServerBaseUrl(): String = serverBaseUrl
    
    // Online transaction to server
    fun submitOnlineTransactionToServer(
        senderId: String,
        receiverId: String,
        amount: String,
        pin: String
    ) {
        if (!verifyPin(pin)) {
            onOnlineTransactionFailed?.invoke("Invalid PIN")
            return
        }
        
        if (accountFrozen) {
            onOnlineTransactionFailed?.invoke("Account is frozen")
            return
        }
        
        val localTxId = generateTransactionId()
        val nonce = getTimestampNonce()
        
        val json = JSONObject().apply {
            put("sender_id", senderId)
            put("receiver_id", receiverId)
            put("amount", amount)
            put("nonce", nonce)
            put("transaction_id", localTxId)
        }
        
        val requestBody = json.toString()
            .toRequestBody("application/json".toMediaType())
        
        val request = Request.Builder()
            .url("$serverBaseUrl/transaction")
            .post(requestBody)
            .build()
        
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onOnlineTransactionFailed?.invoke("Network error: ${e.message}")
            }
            
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!response.isSuccessful) {
                        onOnlineTransactionFailed?.invoke("Server error: ${response.code}")
                        return
                    }
                    
                    val responseBody = response.body?.string() ?: ""
                    val jsonResponse = JSONObject(responseBody)
                    val serverTxId = jsonResponse.optString("transaction_id", "")
                    
                    if (checkTransactionIdMatch(localTxId, serverTxId)) {
                        val record = TransactionRecord(
                            id = localTxId,
                            type = "online",
                            role = "sender",
                            peerId = receiverId,
                            amount = amount,
                            nonce = nonce,
                            status = "completed",
                            createdAt = Date()
                        )
                        addToLocalHistory(record)
                        onOnlineTransactionCompleted?.invoke(serverTxId)
                    } else {
                        onOnlineTransactionFailed?.invoke("Transaction ID mismatch - account frozen")
                    }
                }
            }
        })
    }
    
    // Online transaction (local) using C++ crypto
    fun buildOnlineEmitPayload(headerIdentifier: ByteArray, publicKeyPem: ByteArray): ByteArray {
        return nativeEngine.buildOnlineEmitPayload(headerIdentifier, publicKeyPem)
    }
    
    fun extractKeyFromMicBuffer(micBuffer2x: ByteArray, header: ByteArray): ByteArray {
        return nativeEngine.extractKeyFromMicBuffer(micBuffer2x, header)
    }
    
    fun submitOnlineTransaction(
        senderUpiId: String,
        amount: String,
        receiverPublicKeyPem: ByteArray,
        pin: String
    ): Boolean {
        if (!verifyPin(pin)) return false
        if (accountFrozen) return false
        
        val txId = generateTransactionId()
        val nonce = getTimestampNonce()
        
        val record = TransactionRecord(
            id = txId,
            type = "online",
            role = "sender",
            peerId = "receiver",
            amount = amount,
            nonce = nonce,
            status = "completed",
            createdAt = Date()
        )
        
        addToLocalHistory(record)
        return true
    }
    
    // Offline transaction using C++ ECDSA/RSA signatures
    fun signOfflineTransaction(
        senderId: String,
        receiverId: String,
        amount: String,
        nonce: String,
        senderPrivateKeyPem: ByteArray
    ): ByteArray {
        if (accountFrozen) return ByteArray(0)
        
        // Call C++ native method for cryptographic signing
        return nativeEngine.signOfflineTransaction(
            senderId, receiverId, amount, nonce, senderPrivateKeyPem
        )
    }
    
    fun verifyOfflineTransaction(
        message: String,
        signature: ByteArray,
        senderPublicKeyPem: ByteArray
    ): Boolean {
        // Call C++ native method for cryptographic verification
        return nativeEngine.verifyOfflineTransaction(message, signature, senderPublicKeyPem)
    }
    
    fun signReceipt(originalMessage: String, receiverPrivateKeyPem: ByteArray): ByteArray {
        // Call C++ native method
        return nativeEngine.signReceipt(originalMessage, receiverPrivateKeyPem)
    }
    
    fun submitOfflineWhenOnline(record: TransactionRecord) {
        addToLocalHistory(record)
        
        // When online, sync to server
        if (serverBaseUrl.isNotEmpty()) {
            val json = JSONObject().apply {
                put("id", record.id)
                put("type", record.type)
                put("role", record.role)
                put("peer_id", record.peerId)
                put("amount", record.amount)
                put("nonce", record.nonce)
                put("status", record.status)
            }
            
            val requestBody = json.toString()
                .toRequestBody("application/json".toMediaType())
            
            val request = Request.Builder()
                .url("$serverBaseUrl/offline_sync")
                .post(requestBody)
                .build()
            
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // Will retry later
                }
                
                override fun onResponse(call: Call, response: Response) {
                    response.close()
                }
            })
        }
    }
    
    fun freezeAccountOnVerificationFailure() {
        accountFrozen = true
        prefs.edit().putBoolean("account_frozen", true).apply()
        onAccountFrozen?.invoke()
    }
    
    // History
    fun getLocalHistory(): List<TransactionRecord> {
        return localHistory.toList()
    }
    
    fun addToLocalHistory(record: TransactionRecord) {
        localHistory.add(record)
        TransactionHistory.save(context, record)
        onHistoryUpdated?.invoke()
    }
    
    fun isAccountFrozen(): Boolean = accountFrozen
    
    // AES encryption/decryption using C++ implementation
    fun encryptAES(data: ByteArray, key: ByteArray): ByteArray {
        return nativeEngine.encryptAES(data, key)
    }
    
    fun decryptAES(data: ByteArray, key: ByteArray): ByteArray {
        return nativeEngine.decryptAES(data, key)
    }
}
