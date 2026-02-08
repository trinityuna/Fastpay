#include "AES.h"
#include <openssl/evp.h>
#include <openssl/rand.h>
#include <openssl/aes.h>
#include <cstring>
#include <stdexcept>

static constexpr size_t AES_BLOCK_SIZE = 16;
static constexpr size_t IV_SIZE = 16;
static constexpr size_t KEY_SIZE = 32; // AES-256

AES::AES(const std::vector<uint8_t>& key) : key_(key) {
    // Ensure key is 32 bytes for AES-256
    if (key_.size() < KEY_SIZE) {
        key_.resize(KEY_SIZE, 0);
    } else if (key_.size() > KEY_SIZE) {
        key_.resize(KEY_SIZE);
    }
}

AES::~AES() {
    // Clear sensitive key data
    if (!key_.empty()) {
        memset(key_.data(), 0, key_.size());
    }
}

std::vector<uint8_t> AES::encrypt(const std::vector<uint8_t>& plaintext) {
    if (plaintext.empty()) {
        return {};
    }
    
    // Generate random IV
    uint8_t iv[IV_SIZE];
    if (RAND_bytes(iv, IV_SIZE) != 1) {
        return {};
    }
    
    EVP_CIPHER_CTX* ctx = EVP_CIPHER_CTX_new();
    if (!ctx) {
        return {};
    }
    
    // Initialize encryption
    if (EVP_EncryptInit_ex(ctx, EVP_aes_256_cbc(), nullptr, key_.data(), iv) != 1) {
        EVP_CIPHER_CTX_free(ctx);
        return {};
    }
    
    // Allocate output buffer (plaintext + one block for padding)
    std::vector<uint8_t> ciphertext(plaintext.size() + AES_BLOCK_SIZE);
    int len = 0;
    int ciphertext_len = 0;
    
    // Encrypt
    if (EVP_EncryptUpdate(ctx, ciphertext.data(), &len, plaintext.data(), 
                          static_cast<int>(plaintext.size())) != 1) {
        EVP_CIPHER_CTX_free(ctx);
        return {};
    }
    ciphertext_len = len;
    
    // Finalize
    if (EVP_EncryptFinal_ex(ctx, ciphertext.data() + len, &len) != 1) {
        EVP_CIPHER_CTX_free(ctx);
        return {};
    }
    ciphertext_len += len;
    ciphertext.resize(ciphertext_len);
    
    EVP_CIPHER_CTX_free(ctx);
    
    // Prepend IV to ciphertext
    std::vector<uint8_t> result;
    result.reserve(IV_SIZE + ciphertext.size());
    result.insert(result.end(), iv, iv + IV_SIZE);
    result.insert(result.end(), ciphertext.begin(), ciphertext.end());
    
    return result;
}

std::vector<uint8_t> AES::decrypt(const std::vector<uint8_t>& ciphertext) {
    // Need at least IV
    if (ciphertext.size() < IV_SIZE) {
        return {};
    }
    
    // Extract IV
    std::vector<uint8_t> iv(ciphertext.begin(), ciphertext.begin() + IV_SIZE);
    std::vector<uint8_t> encrypted_data(ciphertext.begin() + IV_SIZE, ciphertext.end());
    
    if (encrypted_data.empty()) {
        return {};
    }
    
    EVP_CIPHER_CTX* ctx = EVP_CIPHER_CTX_new();
    if (!ctx) {
        return {};
    }
    
    // Initialize decryption
    if (EVP_DecryptInit_ex(ctx, EVP_aes_256_cbc(), nullptr, key_.data(), iv.data()) != 1) {
        EVP_CIPHER_CTX_free(ctx);
        return {};
    }
    
    // Allocate output buffer
    std::vector<uint8_t> plaintext(encrypted_data.size());
    int len = 0;
    int plaintext_len = 0;
    
    // Decrypt
    if (EVP_DecryptUpdate(ctx, plaintext.data(), &len, encrypted_data.data(),
                          static_cast<int>(encrypted_data.size())) != 1) {
        EVP_CIPHER_CTX_free(ctx);
        return {};
    }
    plaintext_len = len;
    
    // Finalize
    if (EVP_DecryptFinal_ex(ctx, plaintext.data() + len, &len) != 1) {
        EVP_CIPHER_CTX_free(ctx);
        return {};
    }
    plaintext_len += len;
    plaintext.resize(plaintext_len);
    
    EVP_CIPHER_CTX_free(ctx);
    
    return plaintext;
}
