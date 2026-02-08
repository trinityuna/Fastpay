package com.fastpay.app

/**
 * Native C++ Transaction Engine via JNI
 * 
 * This class wraps the original C++ TransactionEngine code,
 * allowing us to reuse the tested C++ logic while having
 * a Kotlin/Android frontend.
 */
class NativeTransactionEngine {
    
    companion object {
        // Load native library
        init {
            System.loadLibrary("fastpay")
        }
        
        // Static native methods
        @JvmStatic
        external fun getTimestampNonce(): String
        
        @JvmStatic
        external fun publicKeyFromPhoneNumber(phoneNumber: String): ByteArray
        
        @JvmStatic
        external fun publicKeyHexFromPhoneNumber(phoneNumber: String): String
        
        @JvmStatic
        external fun hashPin(pin: String): String
        
        @JvmStatic
        external fun verifyPinHash(pin: String, storedHash: String): Boolean
        
        @JvmStatic
        external fun generateTransactionId(): String
    }
    
    // Instance native methods
    external fun buildOnlineEmitPayload(header: ByteArray, publicKey: ByteArray): ByteArray
    
    external fun extractKeyFromMicBuffer(micBuffer: ByteArray, header: ByteArray): ByteArray
    
    external fun signOfflineTransaction(
        senderId: String,
        receiverId: String,
        amount: String,
        nonce: String,
        privateKey: ByteArray
    ): ByteArray
    
    external fun verifyOfflineTransaction(
        message: String,
        signature: ByteArray,
        publicKey: ByteArray
    ): Boolean
    
    external fun signReceipt(originalMessage: String, privateKey: ByteArray): ByteArray
    
    external fun encryptAES(data: ByteArray, key: ByteArray): ByteArray
    
    external fun decryptAES(data: ByteArray, key: ByteArray): ByteArray
}
