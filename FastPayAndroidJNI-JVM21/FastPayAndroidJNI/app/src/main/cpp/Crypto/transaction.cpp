#include <string>
#include <vector>
#include <cstdint>

// Transaction validation stubs
bool validateTransaction(const std::string& senderId, const std::string& receiverId, double amount) {
    return amount > 0;
}

std::string createTransactionMessage(const std::string& senderId, const std::string& receiverId, 
                                     const std::string& amount, const std::string& nonce) {
    return senderId + "|" + receiverId + "|" + amount + "|" + nonce;
}
