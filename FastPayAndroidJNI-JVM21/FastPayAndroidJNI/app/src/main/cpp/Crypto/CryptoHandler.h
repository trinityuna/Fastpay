#ifndef CRYPTO_HANDLER_H
#define CRYPTO_HANDLER_H

#include <vector>
#include <string>

// Crypto handler utilities
namespace CryptoHandler {
    std::string generateRandomId();
    std::vector<uint8_t> hashData(const std::vector<uint8_t>& data);
}

#endif // CRYPTO_HANDLER_H
