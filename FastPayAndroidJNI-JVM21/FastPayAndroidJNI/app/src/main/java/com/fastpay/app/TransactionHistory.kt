package com.fastpay.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.*

object TransactionHistory {
    
    private const val PREFS_NAME = "transaction_history"
    private const val KEY_TRANSACTIONS = "transactions"
    
    fun save(context: Context, record: TransactionRecord) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_TRANSACTIONS, "[]") ?: "[]"
        val array = JSONArray(existing)
        
        val json = JSONObject().apply {
            put("id", record.id)
            put("type", record.type)
            put("role", record.role)
            put("peerId", record.peerId)
            put("amount", record.amount)
            put("nonce", record.nonce)
            put("status", record.status)
            put("createdAt", record.createdAt.time)
        }
        
        array.put(json)
        prefs.edit().putString(KEY_TRANSACTIONS, array.toString()).apply()
    }
    
    fun load(context: Context): List<TransactionRecord> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_TRANSACTIONS, "[]") ?: "[]"
        val array = JSONArray(existing)
        
        val records = mutableListOf<TransactionRecord>()
        for (i in 0 until array.length()) {
            val json = array.getJSONObject(i)
            records.add(
                TransactionRecord(
                    id = json.getString("id"),
                    type = json.getString("type"),
                    role = json.getString("role"),
                    peerId = json.getString("peerId"),
                    amount = json.getString("amount"),
                    nonce = json.getString("nonce"),
                    status = json.getString("status"),
                    createdAt = Date(json.getLong("createdAt"))
                )
            )
        }
        
        return records
    }
    
    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}
