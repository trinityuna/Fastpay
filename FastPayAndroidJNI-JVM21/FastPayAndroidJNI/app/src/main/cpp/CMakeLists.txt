cmake_minimum_required(VERSION 3.22.1)

project("fastpay")

# Find required Android libraries
find_library(log-lib log)
find_library(android-lib android)

# Add the shared library
add_library(fastpay SHARED
        fastpay_jni.cpp
        Crypto/AES.cpp
        Crypto/ECDSA.cpp
        Crypto/RSA.cpp
        Crypto/Ultrasound.cpp
        Crypto/transaction.cpp
)

# Include directories
target_include_directories(fastpay PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}
        ${CMAKE_CURRENT_SOURCE_DIR}/Crypto
)

# Link libraries
# Note: OpenSSL (crypto/ssl) is included in Android NDK by default
target_link_libraries(fastpay
        crypto
        ssl
        ${log-lib}
        ${android-lib}
)

# Compiler flags
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -std=c++17 -Wall -Wno-unused-parameter -fexceptions")
