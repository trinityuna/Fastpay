#include <vector>
#include <cstdint>

// Ultrasound encoding/decoding stubs
std::vector<float> encodeToUltrasound(const std::vector<uint8_t>& data) {
    std::vector<float> result;
    for (uint8_t byte : data) {
        result.push_back(static_cast<float>(byte) / 255.0f);
    }
    return result;
}

std::vector<uint8_t> decodeFromUltrasound(const std::vector<float>& audio) {
    std::vector<uint8_t> result;
    for (float sample : audio) {
        result.push_back(static_cast<uint8_t>(sample * 255.0f));
    }
    return result;
}
