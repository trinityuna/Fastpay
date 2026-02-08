#ifndef AES_H
#define AES_H

#include <vector>
#include <string>
#include <cstdint>

class AES {
public:
    AES(const std::vector<uint8_t>& key);
    ~AES();
    
    std::vector<uint8_t> encrypt(const std::vector<uint8_t>& plaintext);
    std::vector<uint8_t> decrypt(const std::vector<uint8_t>& ciphertext);
    
private:
    std::vector<uint8_t> key_;
};

#endif // AES_H
