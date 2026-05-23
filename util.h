#pragma once
#ifndef PWD_RECORD_UTIL_H
#define PWD_RECORD_UTIL_H

#include <string>
#include <vector>

namespace pwdUtil{
    // 1-yes 0-no -1-quit
    int verify(const std::string& quest);
#ifdef __linux__
    std::string expandTilde();
#endif
    std::string getStr(const std::string& quest);
    int getInt(const std::string& quest);
    std::string getInfoSecure(const std::string& prompt);

    // High-level: password → PBKDF2 → key → AES-GCM (salt embedded in output)
    std::string encrypt(const std::string& plaintext, const std::string& password);
    std::string decrypt(const std::string& ciphertext, const std::string& password);

    // Low-level: key-based AES-256-GCM (no PBKDF2, caller provides derived key)
    constexpr int KEY_LEN = 32;
    constexpr int SALT_LEN = 32;
    void deriveKey(const std::string& password, const std::vector<unsigned char>& salt,
                   unsigned char* key);
    std::string aesEncrypt(const std::string& plaintext, const unsigned char* key);
    std::string aesDecrypt(const std::string& ciphertext, const unsigned char* key);
    void randomBytes(unsigned char* buf, int len);
    void clipboardCopy(const std::string& text);
}

#endif //PWD_RECORD_UTIL_H
