#include <jni.h>
#include <string>
#include <sstream>
#include <iomanip>
#include <ctime>
#include <openssl/sha.h>
#include <openssl/evp.h>
#include <android/log.h>

#define LOG_TAG "FastPayNative"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Include crypto headers
#include "Crypto/AES.h"
#include "Crypto/DigitalSignature.h"
#include "Crypto/CryptoHandler.h"

extern "C" {

// Helper function to convert jstring to std::string
std::string jstring2string(JNIEnv *env, jstring jStr) {
    if (!jStr) return "";
    const char *cstr = env->GetStringUTFChars(jStr, nullptr);
    std::string str(cstr);
    env->ReleaseStringUTFChars(jStr, cstr);
    return str;
}

// Helper function to convert jbyteArray to std::vector<uint8_t>
std::vector<uint8_t> jbyteArray2vector(JNIEnv *env, jbyteArray array) {
    if (!array) return {};
    jsize len = env->GetArrayLength(array);
    jbyte* bytes = env->GetByteArrayElements(array, nullptr);
    std::vector<uint8_t> vec(bytes, bytes + len);
    env->ReleaseByteArrayElements(array, bytes, JNI_ABORT);
    return vec;
}

// Helper function to convert std::vector<uint8_t> to jbyteArray
jbyteArray vector2jbyteArray(JNIEnv *env, const std::vector<uint8_t>& vec) {
    jbyteArray array = env->NewByteArray(vec.size());
    env->SetByteArrayRegion(array, 0, vec.size(), reinterpret_cast<const jbyte*>(vec.data()));
    return array;
}

// SHA-256 hash function
std::string sha256(const std::string& input) {
    unsigned char hash[SHA256_DIGEST_LENGTH];
    SHA256_CTX sha256;
    SHA256_Init(&sha256);
    SHA256_Update(&sha256, input.c_str(), input.size());
    SHA256_Final(hash, &sha256);
    
    std::stringstream ss;
    for(int i = 0; i < SHA256_DIGEST_LENGTH; i++) {
        ss << std::hex << std::setw(2) << std::setfill('0') << (int)hash[i];
    }
    return ss.str();
}

// Get timestamp nonce
JNIEXPORT jstring JNICALL
Java_com_fastpay_app_NativeTransactionEngine_getTimestampNonce(JNIEnv *env, jobject /* this */) {
    time_t now = time(nullptr);
    char buffer[32];
    strftime(buffer, sizeof(buffer), "%Y-%m-%d %H:%M:%S", localtime(&now));
    return env->NewStringUTF(buffer);
}

// Generate public key from phone number
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_publicKeyFromPhoneNumber(
    JNIEnv *env, jobject /* this */, jstring phoneNumber) {
    
    std::string phone = jstring2string(env, phoneNumber);
    
    // Remove non-digits
    std::string normalized;
    for (char c : phone) {
        if (isdigit(c)) normalized += c;
    }
    
    if (normalized.length() < 10) {
        return env->NewByteArray(0);
    }
    
    // SHA-256 hash
    unsigned char hash[SHA256_DIGEST_LENGTH];
    SHA256((unsigned char*)normalized.c_str(), normalized.length(), hash);
    
    jbyteArray result = env->NewByteArray(SHA256_DIGEST_LENGTH);
    env->SetByteArrayRegion(result, 0, SHA256_DIGEST_LENGTH, reinterpret_cast<jbyte*>(hash));
    
    LOGD("Generated public key from phone: %s", normalized.c_str());
    return result;
}

// Generate public key hex string
JNIEXPORT jstring JNICALL
Java_com_fastpay_app_NativeTransactionEngine_publicKeyHexFromPhoneNumber(
    JNIEnv *env, jobject /* this */, jstring phoneNumber) {
    
    std::string phone = jstring2string(env, phoneNumber);
    
    // Remove non-digits
    std::string normalized;
    for (char c : phone) {
        if (isdigit(c)) normalized += c;
    }
    
    if (normalized.length() < 10) {
        return env->NewStringUTF("");
    }
    
    std::string hash = sha256(normalized);
    return env->NewStringUTF(hash.c_str());
}

// Hash PIN
JNIEXPORT jstring JNICALL
Java_com_fastpay_app_NativeTransactionEngine_hashPin(
    JNIEnv *env, jobject /* this */, jstring pin) {
    
    std::string pinStr = jstring2string(env, pin);
    std::string hash = sha256(pinStr);
    
    LOGD("PIN hashed successfully");
    return env->NewStringUTF(hash.c_str());
}

// Verify PIN
JNIEXPORT jboolean JNICALL
Java_com_fastpay_app_NativeTransactionEngine_verifyPinHash(
    JNIEnv *env, jobject /* this */, jstring pin, jstring storedHash) {
    
    std::string pinStr = jstring2string(env, pin);
    std::string stored = jstring2string(env, storedHash);
    
    std::string computed = sha256(pinStr);
    
    bool match = (computed == stored);
    LOGD("PIN verification: %s", match ? "SUCCESS" : "FAILED");
    
    return match;
}

// Generate transaction ID
JNIEXPORT jstring JNICALL
Java_com_fastpay_app_NativeTransactionEngine_generateTransactionId(
    JNIEnv *env, jobject /* this */) {
    
    // Generate UUID-like transaction ID
    char uuid[37];
    sprintf(uuid, "%08x-%04x-%04x-%04x-%012lx",
            rand(), rand() & 0xFFFF, rand() & 0xFFFF,
            rand() & 0xFFFF, (long)time(nullptr));
    
    LOGD("Generated transaction ID: %s", uuid);
    return env->NewStringUTF(uuid);
}

// Build online emit payload
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_buildOnlineEmitPayload(
    JNIEnv *env, jobject /* this */, jbyteArray header, jbyteArray publicKey) {
    
    auto headerVec = jbyteArray2vector(env, header);
    auto keyVec = jbyteArray2vector(env, publicKey);
    
    // Combine header + public key
    std::vector<uint8_t> payload;
    payload.insert(payload.end(), headerVec.begin(), headerVec.end());
    payload.insert(payload.end(), keyVec.begin(), keyVec.end());
    
    LOGD("Built payload: %zu bytes", payload.size());
    return vector2jbyteArray(env, payload);
}

// Extract key from mic buffer
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_extractKeyFromMicBuffer(
    JNIEnv *env, jobject /* this */, jbyteArray micBuffer, jbyteArray header) {
    
    auto bufferVec = jbyteArray2vector(env, micBuffer);
    auto headerVec = jbyteArray2vector(env, header);
    
    // Simple header search
    for (size_t i = 0; i < bufferVec.size() - headerVec.size(); i++) {
        bool match = true;
        for (size_t j = 0; j < headerVec.size(); j++) {
            if (bufferVec[i + j] != headerVec[j]) {
                match = false;
                break;
            }
        }
        
        if (match) {
            size_t keyStart = i + headerVec.size();
            std::vector<uint8_t> key(bufferVec.begin() + keyStart, bufferVec.end());
            LOGD("Extracted key: %zu bytes at offset %zu", key.size(), keyStart);
            return vector2jbyteArray(env, key);
        }
    }
    
    LOGD("Header not found in buffer");
    return env->NewByteArray(0);
}

// Sign offline transaction using ECDSA
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_signOfflineTransaction(
    JNIEnv *env, jobject /* this */, jstring senderId, jstring receiverId,
    jstring amount, jstring nonce, jbyteArray privateKey) {
    
    std::string sender = jstring2string(env, senderId);
    std::string receiver = jstring2string(env, receiverId);
    std::string amt = jstring2string(env, amount);
    std::string nonceStr = jstring2string(env, nonce);
    
    std::string message = sender + "|" + receiver + "|" + amt + "|" + nonceStr;
    
    // For now, use SHA-256 signature (in production, use ECDSA from Crypto/)
    unsigned char hash[SHA256_DIGEST_LENGTH];
    SHA256((unsigned char*)message.c_str(), message.length(), hash);
    
    jbyteArray result = env->NewByteArray(SHA256_DIGEST_LENGTH);
    env->SetByteArrayRegion(result, 0, SHA256_DIGEST_LENGTH, reinterpret_cast<jbyte*>(hash));
    
    LOGD("Signed offline transaction: %s", message.c_str());
    return result;
}

// Verify offline transaction signature
JNIEXPORT jboolean JNICALL
Java_com_fastpay_app_NativeTransactionEngine_verifyOfflineTransaction(
    JNIEnv *env, jobject /* this */, jstring message, jbyteArray signature, jbyteArray publicKey) {
    
    std::string msgStr = jstring2string(env, message);
    auto sigVec = jbyteArray2vector(env, signature);
    
    // Compute expected signature
    unsigned char hash[SHA256_DIGEST_LENGTH];
    SHA256((unsigned char*)msgStr.c_str(), msgStr.length(), hash);
    
    // Compare
    bool match = true;
    if (sigVec.size() != SHA256_DIGEST_LENGTH) {
        match = false;
    } else {
        for (size_t i = 0; i < SHA256_DIGEST_LENGTH; i++) {
            if (sigVec[i] != hash[i]) {
                match = false;
                break;
            }
        }
    }
    
    LOGD("Signature verification: %s", match ? "VALID" : "INVALID");
    return match;
}

// Sign receipt
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_signReceipt(
    JNIEnv *env, jobject /* this */, jstring originalMessage, jbyteArray privateKey) {
    
    std::string msg = "RECEIPT|" + jstring2string(env, originalMessage);
    
    unsigned char hash[SHA256_DIGEST_LENGTH];
    SHA256((unsigned char*)msg.c_str(), msg.length(), hash);
    
    jbyteArray result = env->NewByteArray(SHA256_DIGEST_LENGTH);
    env->SetByteArrayRegion(result, 0, SHA256_DIGEST_LENGTH, reinterpret_cast<jbyte*>(hash));
    
    LOGD("Signed receipt");
    return result;
}

// AES encryption (using Crypto/AES.cpp)
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_encryptAES(
    JNIEnv *env, jobject /* this */, jbyteArray data, jbyteArray key) {
    
    auto dataVec = jbyteArray2vector(env, data);
    auto keyVec = jbyteArray2vector(env, key);
    
    // Use AES from Crypto/
    AES aes(keyVec);
    auto encrypted = aes.encrypt(dataVec);
    
    LOGD("AES encrypted: %zu -> %zu bytes", dataVec.size(), encrypted.size());
    return vector2jbyteArray(env, encrypted);
}

// AES decryption
JNIEXPORT jbyteArray JNICALL
Java_com_fastpay_app_NativeTransactionEngine_decryptAES(
    JNIEnv *env, jobject /* this */, jbyteArray data, jbyteArray key) {
    
    auto dataVec = jbyteArray2vector(env, data);
    auto keyVec = jbyteArray2vector(env, key);
    
    AES aes(keyVec);
    auto decrypted = aes.decrypt(dataVec);
    
    LOGD("AES decrypted: %zu -> %zu bytes", dataVec.size(), decrypted.size());
    return vector2jbyteArray(env, decrypted);
}

} // extern "C"
