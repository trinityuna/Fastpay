#ifndef DIGITAL_SIGNATURE_H
#define DIGITAL_SIGNATURE_H

#include <vector>
#include <string>

// Digital signature utilities
namespace DigitalSignature {
    std::vector<uint8_t> sign(const std::string& message, const std::vector<uint8_t>& privateKey);
    bool verify(const std::string& message, const std::vector<uint8_t>& signature, const std::vector<uint8_t>& publicKey);
}

#endif // DIGITAL_SIGNATURE_H
