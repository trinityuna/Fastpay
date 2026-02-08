package com.fastpay.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.tabs.TabLayout
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {
    
    private lateinit var transactionEngine: TransactionEngine
    private lateinit var ultrasoundHelper: UltrasoundHelper
    
    // UI Components
    private lateinit var phoneNumberEditText: EditText
    private lateinit var publicKeyLabel: TextView
    private lateinit var serverUrlEditText: EditText
    private lateinit var onlineButton: Button
    private lateinit var offlineButton: Button
    private lateinit var modeContainer: LinearLayout
    private lateinit var onlinePanel: View
    private lateinit var offlinePanel: View
    
    // Online UI
    private lateinit var onlineAmountEditText: EditText
    private lateinit var onlineNonceLabel: TextView
    
    // Offline UI
    private lateinit var offlineSenderEditText: EditText
    private lateinit var offlineReceiverEditText: EditText
    private lateinit var offlineAmountEditText: EditText
    
    private val AUDIO_PERMISSION_CODE = 101
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        
        // Initialize engines
        transactionEngine = TransactionEngine(this)
        ultrasoundHelper = UltrasoundHelper()
        
        // Setup listeners
        setupEngineListeners()
        
        // Initialize UI
        initializeViews()
        setupListeners()
        
        // Request permissions
        checkAudioPermission()
        
        // Ensure PIN is set
        ensurePinSet()
        
        // Set default mode
        showOnlineMode()
    }
    
    private fun initializeViews() {
        // Identity section
        phoneNumberEditText = findViewById(R.id.phoneNumberEditText)
        publicKeyLabel = findViewById(R.id.publicKeyLabel)
        serverUrlEditText = findViewById(R.id.serverUrlEditText)
        
        // Mode buttons
        onlineButton = findViewById(R.id.onlineButton)
        offlineButton = findViewById(R.id.offlineButton)
        
        // Panels
        onlinePanel = findViewById(R.id.onlinePanel)
        offlinePanel = findViewById(R.id.offlinePanel)
        
        // Online components
        onlineAmountEditText = findViewById(R.id.onlineAmountEditText)
        onlineNonceLabel = findViewById(R.id.onlineNonceLabel)
        
        // Offline components
        offlineSenderEditText = findViewById(R.id.offlineSenderEditText)
        offlineReceiverEditText = findViewById(R.id.offlineReceiverEditText)
        offlineAmountEditText = findViewById(R.id.offlineAmountEditText)
        
        // Set server URL
        serverUrlEditText.setText(ServerConfig.CURRENT_SERVER)
    }
    
    private fun setupListeners() {
        // Phone number changed
        phoneNumberEditText.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                updatePublicKeyDisplay()
            }
        })
        
        // Mode buttons
        onlineButton.setOnClickListener { showOnlineMode() }
        offlineButton.setOnClickListener { showOfflineMode() }
        
        // Online buttons
        findViewById<Button>(R.id.emitButton).setOnClickListener { onOnlineReceiveEmit() }
        findViewById<Button>(R.id.captureButton).setOnClickListener { onOnlineSendCapture() }
        findViewById<Button>(R.id.submitButton).setOnClickListener { onOnlineSendSubmit() }
        
        // Offline buttons
        findViewById<Button>(R.id.signButton).setOnClickListener { onOfflineSendSign() }
        findViewById<Button>(R.id.verifyButton).setOnClickListener { onOfflineReceiveVerify() }
        
        // History button
        findViewById<Button>(R.id.historyButton).setOnClickListener { showHistory() }
    }
    
    private fun setupEngineListeners() {
        transactionEngine.onAccountFrozen = { onAccountFrozen() }
        transactionEngine.onOnlineTransactionCompleted = { txId -> onOnlineTransactionCompleted(txId) }
        transactionEngine.onOnlineTransactionFailed = { error -> onOnlineTransactionFailed(error) }
        
        ultrasoundHelper.onKeyReceived = { key -> onKeyReceivedFromMic(key) }
    }
    
    private fun updatePublicKeyDisplay() {
        val phone = phoneNumberEditText.text.toString().trim()
        if (phone.isEmpty()) {
            publicKeyLabel.text = "(Enter phone to generate)"
            return
        }
        
        val pk = TransactionEngine.publicKeyHexFromPhoneNumber(phone)
        if (pk.isEmpty()) {
            publicKeyLabel.text = "(Invalid phone)"
            return
        }
        
        val displayKey = if (pk.length > 32) {
            "${pk.substring(0, 24)}…${pk.substring(pk.length - 8)}"
        } else {
            pk
        }
        publicKeyLabel.text = displayKey
    }
    
    private fun showOnlineMode() {
        onlineButton.isSelected = true
        offlineButton.isSelected = false
        onlinePanel.visibility = View.VISIBLE
        offlinePanel.visibility = View.GONE
    }
    
    private fun showOfflineMode() {
        onlineButton.isSelected = false
        offlineButton.isSelected = true
        onlinePanel.visibility = View.GONE
        offlinePanel.visibility = View.VISIBLE
    }
    
    private fun ensurePinSet() {
        if (!transactionEngine.hasPinSet()) {
            showSetPinDialog()
        }
    }
    
    private fun showSetPinDialog() {
        val input = EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or 
                         android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.hint = "Enter 4-6 digit PIN"
        
        AlertDialog.Builder(this)
            .setTitle("Set UPI PIN")
            .setMessage("Set your secure PIN for transactions")
            .setView(input)
            .setPositiveButton("Set") { _, _ ->
                val pin = input.text.toString()
                if (pin.length in 4..6) {
                    transactionEngine.setPin(pin)
                    Toast.makeText(this, "PIN set successfully", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "PIN must be 4-6 digits", Toast.LENGTH_SHORT).show()
                    showSetPinDialog()
                }
            }
            .setCancelable(false)
            .show()
    }
    
    private fun askPin(title: String, callback: (String) -> Unit) {
        val input = EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or 
                         android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.hint = "Enter PIN"
        
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                callback(input.text.toString())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    private fun onOnlineReceiveEmit() {
        val phone = phoneNumberEditText.text.toString().trim()
        val pubKey = TransactionEngine.publicKeyFromPhoneNumber(phone).ifEmpty { 
            "FASTPAY_DEMO_KEY".toByteArray() 
        }
        
        val header = "FASTPAY_ONLINE_V1".toByteArray()
        val payload = transactionEngine.buildOnlineEmitPayload(header, pubKey)
        
        ultrasoundHelper.startEmitting(payload)
        
        AlertDialog.Builder(this)
            .setTitle("Online Receive")
            .setMessage("Emitting ultrasound (header + public key). Sender captures 2x and extracts key.")
            .setPositiveButton("OK", null)
            .show()
    }
    
    private fun onOnlineSendCapture() {
        ultrasoundHelper.startListening()
        onlineNonceLabel.text = currentNonce()
        
        AlertDialog.Builder(this)
            .setTitle("Online Send")
            .setMessage("Listening on mic (buffer 2x). When header is found, key will be extracted.")
            .setPositiveButton("OK", null)
            .show()
    }
    
    private fun onKeyReceivedFromMic(key: ByteArray) {
        AlertDialog.Builder(this)
            .setTitle("Key Received")
            .setMessage("Public key extracted. Enter amount and tap 'Initiate transaction' to pay with UPI PIN.")
            .setPositiveButton("OK", null)
            .show()
    }
    
    private fun onOnlineSendSubmit() {
        val amount = onlineAmountEditText.text.toString().trim()
        if (amount.isEmpty()) {
            Toast.makeText(this, "Enter amount", Toast.LENGTH_SHORT).show()
            return
        }
        
        askPin("Enter UPI PIN to approve") { pin ->
            if (pin.isEmpty()) return@askPin
            
            val serverUrl = serverUrlEditText.text.toString().trim()
            if (serverUrl.isNotEmpty()) {
                transactionEngine.setServerBaseUrl(serverUrl)
                transactionEngine.submitOnlineTransactionToServer(
                    "sender@fastpay", 
                    "receiver@fastpay", 
                    amount, 
                    pin
                )
            } else {
                val receiverKey = "DEMO_KEY".toByteArray()
                val success = transactionEngine.submitOnlineTransaction(
                    "sender@fastpay", 
                    amount, 
                    receiverKey, 
                    pin
                )
                
                if (success) {
                    Toast.makeText(this, "Transaction initiated. Nonce: ${currentNonce()}", 
                                 Toast.LENGTH_LONG).show()
                    onlineAmountEditText.text.clear()
                } else {
                    Toast.makeText(this, "Transaction failed. Check your UPI PIN.", 
                                 Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    
    private fun onOnlineTransactionCompleted(txId: String) {
        runOnUiThread {
            AlertDialog.Builder(this)
                .setTitle("Transaction Complete")
                .setMessage("Transaction ID: $txId")
                .setPositiveButton("OK", null)
                .show()
            onlineAmountEditText.text.clear()
        }
    }
    
    private fun onOnlineTransactionFailed(error: String) {
        runOnUiThread {
            AlertDialog.Builder(this)
                .setTitle("Transaction Failed")
                .setMessage(error)
                .setPositiveButton("OK", null)
                .show()
        }
    }
    
    private fun onOfflineSendSign() {
        val senderId = offlineSenderEditText.text.toString().trim()
        val receiverId = offlineReceiverEditText.text.toString().trim()
        val amount = offlineAmountEditText.text.toString().trim()
        
        if (senderId.isEmpty() || receiverId.isEmpty() || amount.isEmpty()) {
            Toast.makeText(this, "Fill sender, receiver, amount", Toast.LENGTH_SHORT).show()
            return
        }
        
        askPin("Enter UPI PIN to approve signing") { pin ->
            if (pin.isEmpty()) return@askPin
            
            if (!transactionEngine.verifyPin(pin)) {
                Toast.makeText(this, "UPI PIN incorrect", Toast.LENGTH_SHORT).show()
                return@askPin
            }
            
            val nonce = currentNonce()
            val sig = transactionEngine.signOfflineTransaction(
                senderId, receiverId, amount, nonce, ByteArray(0)
            )
            
            if (sig.isNotEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("Offline Send")
                    .setMessage("Transaction signed. Nonce: $nonce\nSend to receiver for verification.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }
    
    private fun onOfflineReceiveVerify() {
        val nonce = currentNonce()
        val message = "cold_sender@fastpay|cold_receiver@fastpay|50.00|$nonce"
        val signature = transactionEngine.signOfflineTransaction(
            "cold_sender@fastpay", "cold_receiver@fastpay", "50.00", nonce, ByteArray(0)
        )
        
        val ok = transactionEngine.verifyOfflineTransaction(message, signature, ByteArray(0))
        
        if (ok) {
            transactionEngine.signReceipt(message, ByteArray(0))
            
            val record = TransactionRecord(
                id = System.currentTimeMillis().toString(),
                type = "offline",
                role = "receiver",
                peerId = "cold_sender@fastpay",
                amount = "50.00",
                nonce = nonce,
                status = "completed",
                createdAt = Date()
            )
            
            transactionEngine.submitOfflineWhenOnline(record)
            
            AlertDialog.Builder(this)
                .setTitle("Offline Receive")
                .setMessage("Verified. Receipt emitted. When both come online, transaction will be stored on server.")
                .setPositiveButton("OK", null)
                .show()
        } else {
            transactionEngine.freezeAccountOnVerificationFailure()
            AlertDialog.Builder(this)
                .setTitle("Verification Failed")
                .setMessage("Transaction failed. Account frozen.")
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setPositiveButton("OK", null)
                .show()
        }
    }
    
    private fun onAccountFrozen() {
        runOnUiThread {
            AlertDialog.Builder(this)
                .setTitle("Account Frozen")
                .setMessage("Verification failed. Account is frozen.")
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setPositiveButton("OK", null)
                .show()
        }
    }
    
    private fun showHistory() {
        val intent = android.content.Intent(this, HistoryActivity::class.java)
        startActivity(intent)
    }
    
    private fun currentNonce(): String {
        return TransactionEngine.getTimestampNonce()
    }
    
    private fun checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this, 
                arrayOf(Manifest.permission.RECORD_AUDIO),
                AUDIO_PERMISSION_CODE
            )
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AUDIO_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Audio permission granted", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Audio permission required for ultrasound", 
                             Toast.LENGTH_LONG).show()
            }
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        ultrasoundHelper.stop()
    }
}
