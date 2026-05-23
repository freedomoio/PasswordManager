#ifndef PWD_RECORD_ENTRY_H
#define PWD_RECORD_ENTRY_H
#include <string>

namespace pwd {
struct Entry{
    std::string uuid;
    std::string name;
    std::string url;
    std::string username;
    std::string password;
    std::string update_time;
    std::string create_time;
};
}

#endif //PWD_RECORD_ENTRY_H
