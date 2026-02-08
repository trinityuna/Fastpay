package com.fastpay.app

import android.media.*
import kotlin.math.sin

class UltrasoundHelper {
    
    private var audioTrack: AudioTrack? = null
    private var audioRecord: AudioRecord? = null
    private var isEmitting = false
    private var isListening = false
    
    var onKeyReceived: ((ByteArray) -> Unit)? = null
    
    companion object {
        private const val SAMPLE_RATE = 44100
        private const val CARRIER_FREQ = 18000 // 18 kHz ultrasound
        private const val BUFFER_SIZE = 4096
    }
    
    fun startEmitting(payload: ByteArray) {
        stop()
        
        val audioData = modulateData(payload)
        
        val minBufferSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        
        audioTrack = AudioTrack(
            AudioManager.STREAM_MUSIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBufferSize, audioData.size * 2),
            AudioTrack.MODE_STATIC
        )
        
        audioTrack?.write(audioData, 0, audioData.size)
        audioTrack?.setLoopPoints(0, audioData.size / 2, -1)
        audioTrack?.play()
        
        isEmitting = true
    }
    
    fun startListening() {
        stop()
        
        val minBufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBufferSize
            )
            
            audioRecord?.startRecording()
            isListening = true
            
            // Start listening thread
            Thread {
                listenForKey()
            }.start()
            
        } catch (e: SecurityException) {
            // Permission not granted
        }
    }
    
    private fun listenForKey() {
        val buffer = ShortArray(BUFFER_SIZE)
        val fullBuffer = mutableListOf<Short>()
        
        while (isListening) {
            val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
            if (read > 0) {
                fullBuffer.addAll(buffer.take(read))
                
                // Check if we have enough data (2x buffer as per spec)
                if (fullBuffer.size >= BUFFER_SIZE * 2) {
                    val data = fullBuffer.toShortArray()
                    val demodulated = demodulateData(data)
                    
                    // Look for header
                    val header = "FASTPAY_ONLINE_V1".toByteArray()
                    val headerStr = String(header)
                    val dataStr = String(demodulated)
                    
                    if (dataStr.contains(headerStr)) {
                        val idx = dataStr.indexOf(headerStr)
                        val keyStart = idx + header.size
                        
                        if (keyStart < demodulated.size) {
                            val key = demodulated.copyOfRange(keyStart, demodulated.size)
                            onKeyReceived?.invoke(key)
                            stop()
                            break
                        }
                    }
                    
                    fullBuffer.clear()
                }
            }
        }
    }
    
    fun stop() {
        isEmitting = false
        isListening = false
        
        audioTrack?.apply {
            stop()
            release()
        }
        audioTrack = null
        
        audioRecord?.apply {
            stop()
            release()
        }
        audioRecord = null
    }
    
    private fun modulateData(data: ByteArray): ShortArray {
        // Simple amplitude modulation
        val samplesPerBit = SAMPLE_RATE / 1000 // 1ms per bit
        val totalSamples = data.size * 8 * samplesPerBit
        val result = ShortArray(totalSamples)
        
        var sampleIndex = 0
        for (byte in data) {
            for (bit in 7 downTo 0) {
                val bitValue = (byte.toInt() shr bit) and 1
                val amplitude = if (bitValue == 1) Short.MAX_VALUE / 2 else 0
                
                for (i in 0 until samplesPerBit) {
                    val t = sampleIndex.toDouble() / SAMPLE_RATE
                    val carrier = sin(2.0 * Math.PI * CARRIER_FREQ * t)
                    result[sampleIndex] = (amplitude * carrier).toInt().toShort()
                    sampleIndex++
                }
            }
        }
        
        return result
    }
    
    private fun demodulateData(samples: ShortArray): ByteArray {
        // Simple envelope detection
        val samplesPerBit = SAMPLE_RATE / 1000
        val numBits = samples.size / samplesPerBit
        val bits = mutableListOf<Int>()
        
        for (bitIndex in 0 until numBits) {
            val start = bitIndex * samplesPerBit
            val end = minOf(start + samplesPerBit, samples.size)
            
            var energy = 0.0
            for (i in start until end) {
                energy += samples[i] * samples[i]
            }
            energy /= (end - start)
            
            // Threshold detection
            bits.add(if (energy > 10000) 1 else 0)
        }
        
        // Convert bits to bytes
        val bytes = mutableListOf<Byte>()
        for (byteIndex in 0 until bits.size / 8) {
            var byte = 0
            for (bitIndex in 0 until 8) {
                byte = (byte shl 1) or bits[byteIndex * 8 + bitIndex]
            }
            bytes.add(byte.toByte())
        }
        
        return bytes.toByteArray()
    }
}
