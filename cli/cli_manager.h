#pragma once
#ifndef PWD_RECORD_CLI_MANAGER_H
#define PWD_RECORD_CLI_MANAGER_H

#include <unordered_map>
#include <string>
#include <functional>
#include <vector>

namespace pwd{
class CLIManager{
private:
    std::unordered_map<std::string, std::function<bool(const std::vector<std::string>&)>> cmd_map;
public:
    CLIManager()=default;
    CLIManager(const std::vector<std::pair<std::string, std::function<bool(const std::vector<std::string>&)>>>& cmds){
        for(auto p : cmds){
            cmd_map.emplace(p.first, p.second);
        }
    }
    void addCmd(const std::string& cmd, const std::function<bool(const std::vector<std::string>&)>& func){
        auto it = cmd_map.find(cmd);
        if(it == cmd_map.end()){
            cmd_map.emplace(cmd, func);
        }
    }
    void addCmd(const std::pair<std::string, std::function<bool(const std::vector<std::string>&)>>& pair){
        addCmd(pair.first, pair.second);
    }
    /*
     * return 1 = true
     * return 0 = false
     * return -1 = unknown cmd
     */
    int execute(const std::string& cmd, const std::vector<std::string>& args) const{
        auto it = cmd_map.find(cmd);
        if(it == cmd_map.end()) return -1;
        return it->second(args);
    }
};
}

#endif //PWD_RECORD_CLI_MANAGER_H
