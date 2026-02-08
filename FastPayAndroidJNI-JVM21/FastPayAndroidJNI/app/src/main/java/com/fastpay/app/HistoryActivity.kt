package com.fastpay.app

import android.os.Bundle
import android.widget.Button
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.*

class HistoryActivity : AppCompatActivity() {
    
    private lateinit var tableLayout: TableLayout
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        
        tableLayout = findViewById(R.id.historyTable)
        
        loadHistory()
        
        findViewById<Button>(R.id.closeButton).setOnClickListener {
            finish()
        }
    }
    
    private fun loadHistory() {
        val records = TransactionHistory.load(this)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        
        for (record in records) {
            val row = TableRow(this)
            
            // ID (shortened)
            addTextView(row, record.id.take(8))
            
            // Type
            addTextView(row, record.type)
            
            // Role
            addTextView(row, record.role)
            
            // Peer
            addTextView(row, record.peerId)
            
            // Amount
            addTextView(row, record.amount)
            
            // Nonce
            addTextView(row, record.nonce)
            
            // Status
            addTextView(row, record.status)
            
            tableLayout.addView(row)
        }
        
        if (records.isEmpty()) {
            val row = TableRow(this)
            val textView = TextView(this)
            textView.text = "No transactions yet"
            textView.setPadding(16, 16, 16, 16)
            row.addView(textView)
            tableLayout.addView(row)
        }
    }
    
    private fun addTextView(row: TableRow, text: String) {
        val textView = TextView(this)
        textView.text = text
        textView.setPadding(8, 8, 8, 8)
        textView.textSize = 12f
        row.addView(textView)
    }
}
