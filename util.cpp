#include "util.h"
#include "cli/cmds.h"
#include <cstdlib>
#include <cstring>
#include <iostream>
#include <limits>
#include <vector>
#include <thread>
#include <chrono>
#include <termios.h>
#include <unistd.h>

#include <openssl/evp.h>
#include <openssl/rand.h>
#include <openssl/bio.h>
#include <openssl/buffer.h>

using namespace std;
using namespace pwd;

int pwdUtil::verify(const string& quest) {
    logger.info(quest+"(y/n/q) ", false);
    string line;
    getline(cin, line);
    char c = line.empty() ? '\n' : line[0];
    if (c == 'y') return 1;
    if (c == 'n') return 0;
    return -1;
}
#ifdef __linux__
std::string pwdUtil::expandTilde() {
    return getenv("HOME");
}
#endif
string pwdUtil::getStr(const string& quest){
    logger.info(quest+": ", false);
    string result;
    getline(cin, result);
    return result;
}
int pwdUtil::getInt(const string& quest){
    logger.info(quest+": ", false);
    int result;
    cin >> result;
    return result;
}
string pwdUtil::getInfoSecure(const std::string &prompt){
    logger.info(prompt+": ", false);

    if (isatty(STDIN_FILENO)) {
        struct termios old{}, noEcho{};
        tcgetattr(STDIN_FILENO, &old);
        noEcho = old;
        noEcho.c_lflag &= ~ECHO;
        tcsetattr(STDIN_FILENO, TCSANOW, &noEcho);

        string info;
        getline(cin, info);

        tcsetattr(STDIN_FILENO, TCSANOW, &old);
        logger.info("");
        return info;
    }

    string info;
    getline(cin, info);
    return info;
}

namespace {
    const int SALT_LEN = 32;
    const int IV_LEN = 12;
    const int TAG_LEN = 16;
    const int KEY_LEN = 32;
    const int PBKDF2_ITER = 100000;

    string b64Encode(const vector<unsigned char>& data) {
        BIO* bio = BIO_new(BIO_s_mem());
        BIO* b64 = BIO_new(BIO_f_base64());
        BIO_set_flags(b64, BIO_FLAGS_BASE64_NO_NL);
        bio = BIO_push(b64, bio);
        BIO_write(bio, data.data(), data.size());
        BIO_flush(bio);
        BUF_MEM* buf = nullptr;
        BIO_get_mem_ptr(bio, &buf);
        string result(buf->data, buf->length);
        BIO_free_all(bio);
        return result;
    }

    vector<unsigned char> b64Decode(const string& encoded) {
        BIO* bio = BIO_new_mem_buf(encoded.data(), encoded.size());
        BIO* b64 = BIO_new(BIO_f_base64());
        BIO_set_flags(b64, BIO_FLAGS_BASE64_NO_NL);
        bio = BIO_push(b64, bio);
        vector<unsigned char> result(encoded.size());
        int len = BIO_read(bio, result.data(), result.size());
        if (len > 0) result.resize(len);
        else result.clear();
        BIO_free_all(bio);
        return result;
    }
}

void pwdUtil::deriveKey(const string& password, const vector<unsigned char>& salt,
                        unsigned char* key) {
    PKCS5_PBKDF2_HMAC(password.c_str(), password.size(),
                       salt.data(), salt.size(), 100000,
                       EVP_sha256(), KEY_LEN, key);
}

void pwdUtil::randomBytes(unsigned char* buf, int len) {
    RAND_bytes(buf, len);
}

string pwdUtil::aesEncrypt(const string& plaintext, const unsigned char* key) {
    unsigned char iv[12];
    RAND_bytes(iv, 12);

    EVP_CIPHER_CTX* ctx = EVP_CIPHER_CTX_new();
    EVP_EncryptInit_ex(ctx, EVP_aes_256_gcm(), nullptr, nullptr, nullptr);
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_SET_IVLEN, 12, nullptr);
    EVP_EncryptInit_ex(ctx, nullptr, nullptr, key, iv);

    vector<unsigned char> ciphertext(plaintext.size() + EVP_MAX_BLOCK_LENGTH);
    int len = 0, ctLen = 0;
    EVP_EncryptUpdate(ctx, ciphertext.data(), &len,
                      reinterpret_cast<const unsigned char*>(plaintext.data()), plaintext.size());
    ctLen = len;
    EVP_EncryptFinal_ex(ctx, ciphertext.data() + ctLen, &len);
    ctLen += len;

    unsigned char tag[16];
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_GET_TAG, 16, tag);
    EVP_CIPHER_CTX_free(ctx);

    vector<unsigned char> output;
    output.insert(output.end(), iv, iv + 12);
    output.insert(output.end(), ciphertext.begin(), ciphertext.begin() + ctLen);
    output.insert(output.end(), tag, tag + 16);

    return b64Encode(output);
}

string pwdUtil::aesDecrypt(const string& ciphertext, const unsigned char* key) {
    auto raw = b64Decode(ciphertext);
    if (raw.size() < 12 + 16) return {};

    const unsigned char* iv = raw.data();
    const unsigned char* ct = raw.data() + 12;
    int ctLen = raw.size() - 12 - 16;
    const unsigned char* tag = raw.data() + raw.size() - 16;

    EVP_CIPHER_CTX* ctx = EVP_CIPHER_CTX_new();
    EVP_DecryptInit_ex(ctx, EVP_aes_256_gcm(), nullptr, nullptr, nullptr);
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_SET_IVLEN, 12, nullptr);
    EVP_DecryptInit_ex(ctx, nullptr, nullptr, key, iv);

    vector<unsigned char> plaintext(ctLen + EVP_MAX_BLOCK_LENGTH);
    int len = 0, ptLen = 0;
    EVP_DecryptUpdate(ctx, plaintext.data(), &len, ct, ctLen);
    ptLen = len;

    unsigned char mutableTag[16];
    memcpy(mutableTag, tag, 16);
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_SET_TAG, 16, mutableTag);
    int ret = EVP_DecryptFinal_ex(ctx, plaintext.data() + ptLen, &len);
    EVP_CIPHER_CTX_free(ctx);

    if (ret <= 0) return {};

    ptLen += len;
    return string(plaintext.begin(), plaintext.begin() + ptLen);
}

string pwdUtil::encrypt(const string& plaintext, const string& password) {
    unsigned char salt[SALT_LEN];
    if (!RAND_bytes(salt, SALT_LEN)) return {};

    unsigned char key[KEY_LEN];
    PKCS5_PBKDF2_HMAC(password.c_str(), password.size(),
                       salt, SALT_LEN, PBKDF2_ITER,
                       EVP_sha256(), KEY_LEN, key);

    unsigned char iv[IV_LEN];
    if (!RAND_bytes(iv, IV_LEN)) { OPENSSL_cleanse(key, KEY_LEN); return {}; }

    EVP_CIPHER_CTX* ctx = EVP_CIPHER_CTX_new();
    EVP_EncryptInit_ex(ctx, EVP_aes_256_gcm(), nullptr, nullptr, nullptr);
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_SET_IVLEN, IV_LEN, nullptr);
    EVP_EncryptInit_ex(ctx, nullptr, nullptr, key, iv);

    vector<unsigned char> ciphertext(plaintext.size() + EVP_MAX_BLOCK_LENGTH);
    int len = 0, ctLen = 0;
    EVP_EncryptUpdate(ctx, ciphertext.data(), &len,
                      reinterpret_cast<const unsigned char*>(plaintext.data()), plaintext.size());
    ctLen = len;
    EVP_EncryptFinal_ex(ctx, ciphertext.data() + ctLen, &len);
    ctLen += len;

    unsigned char tag[TAG_LEN];
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_GET_TAG, TAG_LEN, tag);
    EVP_CIPHER_CTX_free(ctx);

    vector<unsigned char> output;
    output.insert(output.end(), salt, salt + SALT_LEN);
    output.insert(output.end(), iv, iv + IV_LEN);
    output.insert(output.end(), ciphertext.begin(), ciphertext.begin() + ctLen);
    output.insert(output.end(), tag, tag + TAG_LEN);

    string result = b64Encode(output);

    OPENSSL_cleanse(key, KEY_LEN);
    return result;
}

string pwdUtil::decrypt(const string& ciphertext, const string& password) {
    auto raw = b64Decode(ciphertext);
    if (raw.size() < SALT_LEN + IV_LEN + TAG_LEN) return {};

    const unsigned char* salt = raw.data();
    const unsigned char* iv = raw.data() + SALT_LEN;
    const unsigned char* ct = raw.data() + SALT_LEN + IV_LEN;
    int ctLen = raw.size() - SALT_LEN - IV_LEN - TAG_LEN;
    const unsigned char* tag = raw.data() + raw.size() - TAG_LEN;

    unsigned char key[KEY_LEN];
    PKCS5_PBKDF2_HMAC(password.c_str(), password.size(),
                       salt, SALT_LEN, PBKDF2_ITER,
                       EVP_sha256(), KEY_LEN, key);

    EVP_CIPHER_CTX* ctx = EVP_CIPHER_CTX_new();
    EVP_DecryptInit_ex(ctx, EVP_aes_256_gcm(), nullptr, nullptr, nullptr);
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_SET_IVLEN, IV_LEN, nullptr);
    EVP_DecryptInit_ex(ctx, nullptr, nullptr, key, iv);

    vector<unsigned char> plaintext(ctLen + EVP_MAX_BLOCK_LENGTH);
    int len = 0, ptLen = 0;
    EVP_DecryptUpdate(ctx, plaintext.data(), &len, ct, ctLen);
    ptLen = len;

    unsigned char mutableTag[TAG_LEN];
    memcpy(mutableTag, tag, TAG_LEN);
    EVP_CIPHER_CTX_ctrl(ctx, EVP_CTRL_GCM_SET_TAG, TAG_LEN, mutableTag);
    int ret = EVP_DecryptFinal_ex(ctx, plaintext.data() + ptLen, &len);
    EVP_CIPHER_CTX_free(ctx);

    OPENSSL_cleanse(key, KEY_LEN);

    if (ret <= 0) return {};

    ptLen += len;
    return string(plaintext.begin(), plaintext.begin() + ptLen);
}

void pwdUtil::clipboardCopy(const string& text) {
    FILE* pipe = popen("wl-copy 2>/dev/null", "w");
    if (!pipe) {
        logger.error("wl-copy not found. Install wl-clipboard.");
        return;
    }
    fwrite(text.data(), 1, text.size(), pipe);
    pclose(pipe);

    thread([] {
        this_thread::sleep_for(chrono::seconds(30));
        if (FILE* pipe = popen("wl-copy -c 2>/dev/null", "w")) pclose(pipe);
    }).detach();
}