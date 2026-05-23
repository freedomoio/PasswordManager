#ifndef PWD_RECORD_TABLE_H
#define PWD_RECORD_TABLE_H

#include <string>
#include <vector>
#include <sqlite3.h>
#include "../model/entry.h"
#include "../util.h"

namespace pwd{
class Table{
private:
    std::string tableName;
    sqlite3* db = nullptr;

    unsigned char key[pwdUtil::KEY_LEN]{};
    bool locked = true;
    std::vector<unsigned char> salt;
    std::string verifyData;

public:
    Table()=delete;
    Table(const std::string& path);
    ~Table();

    [[nodiscard]] bool isEncrypted() const;
    [[nodiscard]] bool isUnlocked() const;
    bool unlock(const std::string& masterPassword);
    void lock();
    bool initialize(const std::string& masterPassword);

    bool addData(const Entry&);
    bool removeData(const std::string& uuid);
    bool updateData(const Entry& entry);
    std::vector<Entry> getDataByName(const std::string& name);
    std::vector<Entry> getDataByURL(const std::string& url);
    const std::string& getName();
};
}

#endif //PWD_RECORD_TABLE_H
