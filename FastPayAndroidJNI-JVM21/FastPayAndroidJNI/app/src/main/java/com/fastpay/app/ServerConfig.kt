package com.fastpay.app

object ServerConfig {
    // ⭐ Live production server on Render
    const val PRODUCTION_SERVER = "https://trinity-mlg4.onrender.com"
    
    // For local development (Android emulator uses 10.0.2.2 to access host)
    const val DEV_SERVER = "http://10.0.2.2:8000"
    
    // 🔥 CURRENT SERVER - Using live production server
    const val CURRENT_SERVER = PRODUCTION_SERVER
}
