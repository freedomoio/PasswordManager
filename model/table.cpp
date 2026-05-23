#include "table.h"
#include "../cli/cmds.h"
#include "../sole/sole.hpp"
#include <filesystem>
#include <openssl/crypto.h>

using namespace std;
using namespace pwd;

Table::Table(const std::string &path){
    if(!filesystem::exists(path)){
        throw invalid_argument("[Error] The specific file doesn't exists.");
    }
    filesystem::path p(path);
    this->tableName = p.stem().generic_string();
    int rc = sqlite3_open_v2(p.generic_string().c_str(), &db, SQLITE_OPEN_READWRITE, nullptr);
    if(rc != SQLITE_OK){
        throw runtime_error("[Error] Can't open the file.");
    }

    char* errMsg = nullptr;
    string sql = "create table if not exists ";
    sql += p.stem().filename().generic_string()
    + " ("
       "uuid TEXT PRIMARY KEY,"
       "name TEXT NOT NULL,"
       "url TEXT,"
       "username TEXT,"
       "password TEXT,"
       "create_time TEXT,"
       "update_time TEXT"
       ");";
    rc = sqlite3_exec(db, sql.c_str(), nullptr, nullptr, &errMsg);
    if(rc != SQLITE_OK){
        throw runtime_error("[Error] Can't create table for the file.");
    }

    // __metadata table for optional encryption
    sqlite3_exec(db, "create table if not exists __metadata (salt BLOB, verify_data TEXT)",
                 nullptr, nullptr, nullptr);

    sqlite3_stmt* stmt;
    rc = sqlite3_prepare_v2(db, "select salt, verify_data from __metadata limit 1",
                            -1, &stmt, nullptr);
    if (rc == SQLITE_OK && sqlite3_step(stmt) == SQLITE_ROW) {
        int sLen = sqlite3_column_bytes(stmt, 0);
        auto sData = static_cast<const unsigned char*>(sqlite3_column_blob(stmt, 0));
        salt.assign(sData, sData + sLen);
        verifyData = reinterpret_cast<const char*>(sqlite3_column_text(stmt, 1));
    } else {
        locked = false;
    }
    sqlite3_finalize(stmt);
}

bool Table::isEncrypted() const {
    return !salt.empty();
}

bool Table::isUnlocked() const {
    return !locked;
}

bool Table::unlock(const string& masterPassword) {
    if (!isEncrypted()) { locked = false; return true; }
    pwdUtil::deriveKey(masterPassword, salt, key);
    string result = pwdUtil::aesDecrypt(verifyData, key);
    if (result != "pwd-record-unlock") {
        OPENSSL_cleanse(key, pwdUtil::KEY_LEN);
        return false;
    }
    locked = false;
    return true;
}

void Table::lock() {
    OPENSSL_cleanse(key, pwdUtil::KEY_LEN);
    locked = true;
}

bool Table::initialize(const string& masterPassword) {
    salt.resize(pwdUtil::SALT_LEN);
    pwdUtil::randomBytes(salt.data(), pwdUtil::SALT_LEN);
    pwdUtil::deriveKey(masterPassword, salt, key);
    verifyData = pwdUtil::aesEncrypt("pwd-record-unlock", key);

    sqlite3_exec(db, "create table if not exists __metadata (salt BLOB, verify_data TEXT)",
                 nullptr, nullptr, nullptr);
    sqlite3_exec(db, "delete from __metadata", nullptr, nullptr, nullptr);

    sqlite3_stmt* stmt;
    sqlite3_prepare_v2(db, "insert into __metadata (salt, verify_data) VALUES (?, ?)",
                       -1, &stmt, nullptr);
    sqlite3_bind_blob(stmt, 1, salt.data(), salt.size(), SQLITE_TRANSIENT);
    sqlite3_bind_text(stmt, 2, verifyData.c_str(), -1, SQLITE_TRANSIENT);
    int rc = sqlite3_step(stmt);
    sqlite3_finalize(stmt);

    if (rc != SQLITE_DONE) return false;
    locked = false;
    return true;
}

const string &Table::getName() {
    return this->tableName;
}

bool Table::addData(const Entry& data) {
    if (locked) {
        logger.error("[Error] Table is locked. Unlock first.");
        return false;
    }
    if(data.name.empty() || data.username.empty() || data.password.empty()){
        logger.error("[Error] The name/username/password can't be null");
        return false;
    }

    string encUser = isEncrypted() ? pwdUtil::aesEncrypt(data.username, key) : data.username;
    string encPass = isEncrypted() ? pwdUtil::aesEncrypt(data.password, key) : data.password;

    string sql = "insert into ";
    sql += this->tableName + "(uuid, name, url, username, password, create_time, update_time) "
           "values(?, ?, ?, ?, ?, ?, ?)";
    sqlite3_stmt* state;
    sqlite3_prepare_v2(db, sql.c_str(), -1, &state, nullptr);

    sqlite3_bind_text(state, 1, data.uuid.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 2, data.name.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 3, data.url.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 4, encUser.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 5, encPass.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 6, data.create_time.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 7, data.update_time.c_str(), -1, SQLITE_STATIC);

    int rc = sqlite3_step(state);
    if(rc != SQLITE_DONE){
        logger.error(string("[Error] Inserted failed: ") + sqlite3_errmsg(db));
        sqlite3_finalize(state);
        return false;
    }
    logger.info("Inserted successfully.");
    return true;
}

vector<Entry> Table::getDataByName(const string& name) {
    vector<Entry> results;
    string sql = "select uuid, name, url, username, password, update_time, create_time from "
                 + this->tableName + " where name = ?";
    sqlite3_stmt* state;
    sqlite3_prepare_v2(db, sql.c_str(), -1, &state, nullptr);
    sqlite3_bind_text(state, 1, name.c_str(), -1, SQLITE_STATIC);

    while (sqlite3_step(state) == SQLITE_ROW) {
        Entry res;
        res.uuid = reinterpret_cast<const char*>(sqlite3_column_text(state, 0));
        res.name = reinterpret_cast<const char*>(sqlite3_column_text(state, 1));
        res.url = reinterpret_cast<const char*>(sqlite3_column_text(state, 2));
        string encUser = reinterpret_cast<const char*>(sqlite3_column_text(state, 3));
        string encPass = reinterpret_cast<const char*>(sqlite3_column_text(state, 4));
        res.username = isEncrypted() ? pwdUtil::aesDecrypt(encUser, key) : encUser;
        res.password = isEncrypted() ? pwdUtil::aesDecrypt(encPass, key) : encPass;
        res.update_time = reinterpret_cast<const char*>(sqlite3_column_text(state, 5));
        res.create_time = reinterpret_cast<const char*>(sqlite3_column_text(state, 6));
        results.push_back(move(res));
    }
    sqlite3_finalize(state);
    return results;
}

vector<Entry> Table::getDataByURL(const string& url) {
    vector<Entry> results;
    string sql = "select uuid, name, url, username, password, update_time, create_time from "
                 + this->tableName + " where url = ?";
    sqlite3_stmt* state;
    sqlite3_prepare_v2(db, sql.c_str(), -1, &state, nullptr);
    sqlite3_bind_text(state, 1, url.c_str(), -1, SQLITE_STATIC);

    while (sqlite3_step(state) == SQLITE_ROW) {
        Entry res;
        res.uuid = reinterpret_cast<const char*>(sqlite3_column_text(state, 0));
        res.name = reinterpret_cast<const char*>(sqlite3_column_text(state, 1));
        res.url = reinterpret_cast<const char*>(sqlite3_column_text(state, 2));
        string encUser = reinterpret_cast<const char*>(sqlite3_column_text(state, 3));
        string encPass = reinterpret_cast<const char*>(sqlite3_column_text(state, 4));
        res.username = isEncrypted() ? pwdUtil::aesDecrypt(encUser, key) : encUser;
        res.password = isEncrypted() ? pwdUtil::aesDecrypt(encPass, key) : encPass;
        res.update_time = reinterpret_cast<const char*>(sqlite3_column_text(state, 5));
        res.create_time = reinterpret_cast<const char*>(sqlite3_column_text(state, 6));
        results.push_back(move(res));
    }
    sqlite3_finalize(state);
    return results;
}

bool Table::removeData(const string& uuid) {
    string sql = "delete from " + this->tableName + " where uuid = ?";
    sqlite3_stmt* state;
    sqlite3_prepare_v2(db, sql.c_str(), -1, &state, nullptr);
    sqlite3_bind_text(state, 1, uuid.c_str(), -1, SQLITE_STATIC);
    int rc = sqlite3_step(state);
    sqlite3_finalize(state);
    if (rc != SQLITE_DONE) {
        logger.error(string("[Error] Delete failed: ") + sqlite3_errmsg(db));
        return false;
    }
    logger.info("Deleted successfully.");
    return true;
}

bool Table::updateData(const Entry& entry) {
    string encUser = isEncrypted() ? pwdUtil::aesEncrypt(entry.username, key) : entry.username;
    string encPass = isEncrypted() ? pwdUtil::aesEncrypt(entry.password, key) : entry.password;

    string sql = "update " + this->tableName
                 + " set name=?, url=?, username=?, password=?, update_time=? where uuid=?";
    sqlite3_stmt* state;
    sqlite3_prepare_v2(db, sql.c_str(), -1, &state, nullptr);
    sqlite3_bind_text(state, 1, entry.name.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 2, entry.url.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 3, encUser.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 4, encPass.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 5, entry.update_time.c_str(), -1, SQLITE_STATIC);
    sqlite3_bind_text(state, 6, entry.uuid.c_str(), -1, SQLITE_STATIC);
    int rc = sqlite3_step(state);
    sqlite3_finalize(state);
    if (rc != SQLITE_DONE) {
        logger.error(string("[Error] Update failed: ") + sqlite3_errmsg(db));
        return false;
    }
    logger.info("Updated successfully.");
    return true;
}

Table::~Table(){
    OPENSSL_cleanse(key, pwdUtil::KEY_LEN);
    sqlite3_close(db);
}
