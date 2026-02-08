#ifndef ULTRASOUND_H
#define ULTRASOUND_H

#include <vector>
#include <cstdint>

std::vector<float> encodeToUltrasound(const std::vector<uint8_t>& data);
std::vector<uint8_t> decodeFromUltrasound(const std::vector<float>& audio);

#endif // ULTRASOUND_H
