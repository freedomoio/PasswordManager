#include "cmds.h"
#include <filesystem>
#include <fstream>
#include <iostream>
#include "../util.h"
//#include "../model/entry.h"
#include "../sole/sole.hpp"
#include <chrono>
#include <format>
using namespace std;

pwd::CLIManager pwd::manager(std::vector<std::pair<std::string, std::function<bool(const std::vector<std::string>&)>>>{
        {"connect", pwd::connect},
        {"disconnect", pwd::disconnect},
        {"create", pwd::create},
        {"delete", pwd::del},
        {"help", pwd::help},
        {"switch", pwd::switchTable},
        {"table", pwd::table},
        {"add", pwd::add},
        {"remove", pwd::remove},
        {"update", pwd::update},
        {"query", pwd::query},
        {"where", pwd::where},
        {"test", [](const std::vector<std::string>& vec){return true;}}
});
pwd::Logger& pwd::logger = pwd::Logger::getLogger();
pwd::Table* pwd::nowTable = nullptr;
string pwd::databasePath;

bool checkConnect(){// not a command
    if(pwd::databasePath.empty()){
        pwd::logger.error("you haven't connect a database yet. Please use \"connect\" command to connect one.");
        return false;
    }
    if(!filesystem::exists(pwd::databasePath)){
        pwd::logger.error("The database has disconnected. Please reconnect a new one.");
        pwd::databasePath = "";
        return false;
    }
    return true;
}
// connect <tableName>
// (without its extension)
bool pwd::connect(const std::vector<std::string> &args) {
    if(args.size() != 1){
        logger.error("\"connect\" command must have one argument, which presents the database's path.");
        return false;
    }
    string path = args[0];
    if(path[0] == '~' && path[1] == '/'){
        path.replace(path.begin(), path.begin()+1, pwdUtil::expandTilde());
    }
    if(!filesystem::exists(path)){
        logger.error("This path doesn't exists. Please input a correct path.");
        return false;
    }
    databasePath = path;
    return true;
}

bool pwd::disconnect(const std::vector<std::string> &args) {
    if(!args.empty()){
        logger.error("\"disconnect\" command won't have any argument.");
        return false;
    }
    if(!checkConnect()){
        logger.error("You haven't connect to any database.");
        return false;
    }
    databasePath = "";
    return true;
}
// create <filename>
// (without its extension)
bool pwd::create(const std::vector<std::string>& args){
    if(!checkConnect()) return false;
    if(args.size() != 1){
        logger.error("\"init\" command must have one argument, which specify the filename.");
        return false;
    }
    try{
        if (!std::filesystem::exists(args[0])) {
            if (!std::filesystem::create_directory(args[0])) {
                logger.error("the file creation is failed.");
                return false;
            }
        }
        // create a vault file.
        filesystem::path p(databasePath);
        p /= args[0] + ".vault";
        if (std::filesystem::exists(p)) {
            logger.error("the file is already exists.");
            return false;
        }
        std::ofstream file(p, ios_base::app);
        if (!file.is_open()) {
            logger.error("File creation failed.");
            return false;
        }
        file.close();

        // set up the database schema and optional encryption
        delete nowTable;
        nowTable = new Table(p.string());
        if (pwdUtil::verify("Set a master password") == 1) {
            string pw = pwdUtil::getInfoSecure("Master password: ");
            string confirm = pwdUtil::getInfoSecure("Confirm master password:");
            if (pw != confirm) {
                logger.error("Passwords do not match.");
                delete nowTable;
                nowTable = nullptr;
                filesystem::remove(p);
                return false;
            }
            if (!nowTable->initialize(pw)) {
                logger.error("Failed to initialize encryption.");
                delete nowTable;
                nowTable = nullptr;
                filesystem::remove(p);
                return false;
            }
            pw.assign(pw.size(), '\0');
            confirm.assign(confirm.size(), '\0');
        }
    }catch(const std::filesystem::filesystem_error& e){
        logger.error("File operation failed: "+string(e.what()));
        return false;
    }catch(const std::exception& e){
        logger.error("A deadly problem is toggled: "+string(e.what()));
        return false;
    }
    return true;
}

bool pwd::del(const std::vector<std::string> &args) {
    if(args.empty()){
        logger.error("\"delete\" command must have at least one argument.");
        return false;
    }
    bool suc = true;
    for(const auto& ent : filesystem::directory_iterator(databasePath)){
        if(!ent.is_regular_file() || ent.path().extension() != ".vault") continue;
        const string& file = ent.path().stem().filename().generic_string();// get tableName
        for(const string& name : args){
            if(name == file && pwdUtil::verify("Do you confirm delete the table?")){
                if(!filesystem::remove(filesystem::path(databasePath)/(file+".vault"))){
                    suc = false;
                    logger.error("\"" + file + "\" deletion failed.");
                }else logger.info("\""+file+"\" deletion succeed.");
            }
        }
    }
    return suc;
}
// TODO: The final work to do.
bool pwd::help(const std::vector<std::string>& args){
    return false;
}
// TODO: Show the current table with asterisk in all tables.
bool pwd::table(const std::vector<std::string> &args) {
    if(!checkConnect()) return false;
    if(!args.empty()){
        logger.error("\"table\" command won't have ant argument.");
        return false;
    }
    filesystem::directory_iterator it(databasePath);
    for(const auto& ent : it){
        if(!ent.is_regular_file() || ent.path().extension() != ".vault") continue;
        if(nowTable != nullptr && nowTable->getName() == ent.path().filename()){
            logger.info("*", false);
        }
        logger.info("\t"+ent.path().stem().filename().generic_string());
    }
    return true;
}
bool pwd::switchTable(const std::vector<std::string>& args){
    if(!checkConnect()) return false;
    if(args.size() != 1){
        logger.error("\"switch\" command need one argument, which represents a new table.");
        return false;
    }
    delete nowTable;

    filesystem::directory_iterator it(databasePath);
    for(auto const& ent : it){
        if(ent.path().stem().filename().generic_string() == args[0]){
            try{
                nowTable = new Table(filesystem::path(databasePath) / (args[0] + ".vault"));
            }catch(const exception& e){
                logger.error(e.what());
                nowTable = nullptr;
                return false;
            }
            if (nowTable->isEncrypted()) {
                string pw = pwdUtil::getInfoSecure("Master password for " + args[0] + ": ");
                if (!nowTable->unlock(pw)) {
                    logger.error("Wrong master password.");
                    delete nowTable;
                    nowTable = nullptr;
                    return false;
                }
                pw.assign(pw.size(), '\0');
            }
            return true;
        }
    }
    logger.error("The specific table name doesn't exist. Use \"table\" to list all available tables.");
    return false;
}
// add
// (without any additional option or data)
// (A form will appear, and you should fill it.)
bool pwd::add(const std::vector<std::string>& args){
    if(!checkConnect()) return false;
    if(nowTable == nullptr || !nowTable->isUnlocked()){
        logger.error("[Error] No unlocked table selected. Use \"switch\" to select one.");
        return false;
    }
    // get information from input panel.
    string name, url, user, pwd;
    if(!args.empty()){
        string *para = nullptr;
        for (const auto &arg: args) {
            if (para == nullptr) {
                if (arg[0] != '-') {
                    logger.error("You should input option here instead of parameter.");
                    return false;
                }
                if (arg == "-n") {
                    para = &name;
                } else if (arg == "-l") {
                    para = &url;
                } else if (arg == "-u") {
                    para = &user;
                } else if (arg == "-p") {
                    para = &pwd;
                } else {
                    logger.error("Unknown option: " + arg);
                    return false;
                }
            } else {
                if (arg[0] == '-') {
                    logger.error("You should input parameter here instead of option.");
                    return false;
                }
                *para = arg;
                para = nullptr;
            }
        }
    }else{
        name = pwdUtil::getStr("Name(Not null)");
        url = pwdUtil::getStr("URL");
        user = pwdUtil::getStr("User(Not null)");
        pwd = pwdUtil::getInfoSecure("Password(Not null)");
        string aPwd = pwdUtil::getInfoSecure("Password Again");
        if(pwd != aPwd){
            logger.error("Unmatchable password.");
            return false;
        }
        aPwd = "";
    }
    if(name.empty() || user.empty() || pwd.empty()){
        logger.error("The name/username/password can't be empty.");
        return false;
    }
    pwd::Entry entry{sole::uuid4().str(), name, url, user, pwd};
    user = pwd = "";
    chrono::system_clock::time_point now = chrono::system_clock::now();
    string time = format("{:%Y-%m-%d %H-%M-%S}", now);
    entry.update_time = entry.create_time = time;
    nowTable->addData(entry);
    return true;
}
// remove <name>
bool pwd::remove(const std::vector<std::string>& args){
    if(!checkConnect()) return false;
    if(nowTable == nullptr || !nowTable->isUnlocked()){
        logger.error("[Error] No unlocked table selected.");
        return false;
    }

    string name;
    if (!args.empty()) {
        string* para = nullptr;
        for (const auto& arg : args) {
            if (para == nullptr) {
                if (arg[0] != '-' || arg != "-n") {
                    logger.error("Usage: remove -n <name>");
                    return false;
                }
                para = &name;
            } else {
                if (arg[0] == '-') {
                    logger.error("Expected name after -n.");
                    return false;
                }
                *para = arg;
                para = nullptr;
            }
        }
    } else {
        name = pwdUtil::getStr("Name to remove");
    }

    if (name.empty()) {
        logger.error("Name cannot be empty.");
        return false;
    }

    auto entries = nowTable->getDataByName(name);
    if (entries.empty()) {
        logger.error("No entries found with name: " + name);
        return false;
    }

    if (entries.size() == 1) {
        if (pwdUtil::verify("Delete \"" + entries[0].name + "\"?") == 1) {
            return nowTable->removeData(entries[0].uuid);
        }
        return true;
    }

    logger.info("Multiple entries found:");
    for (size_t i = 0; i < entries.size(); i++) {
        logger.info(to_string(i) + ": " + entries[i].name + " (" + entries[i].url + ")");
    }
    int idx = pwdUtil::getInt("Enter index to delete");
    if (idx >= 0 && idx < static_cast<int>(entries.size())) {
        if (pwdUtil::verify("Confirm delete?") == 1) {
            return nowTable->removeData(entries[idx].uuid);
        }
    }
    return true;
}

// update <name>
// interactive form: shows current values, empty = keep
bool pwd::update(const std::vector<std::string>& args){
    if(!checkConnect()) return false;
    if(nowTable == nullptr || !nowTable->isUnlocked()){
        logger.error("[Error] No unlocked table selected.");
        return false;
    }
    if(args.empty()){
        logger.error("Nothing will be updated.");
        return false;
    }

    string name;
    if (!args.empty()) {
        string* para = nullptr;
        for (const auto& arg : args) {
            if (para == nullptr) {
                if (arg[0] != '-' || arg != "-n") {
                    logger.error("Usage: update -n <name>");
                    return false;
                }
                para = &name;
            } else {
                if (arg[0] == '-') {
                    logger.error("Expected name after -n.");
                    return false;
                }
                *para = arg;
                para = nullptr;
            }
        }
    } else {
        name = pwdUtil::getStr("Name to update: ");
    }

    if (name.empty()) {
        logger.error("Name cannot be empty.");
        return false;
    }

    auto entries = nowTable->getDataByName(name);
    if (entries.empty()) {
        logger.error("No entries found with name: " + name);
        return false;
    }

    Entry entry = entries[0];

    string newName = pwdUtil::getStr("Name (" + entry.name + ")");
    string newUrl  = pwdUtil::getStr("URL (" + entry.url + ")");
    string newUser = pwdUtil::getInfoSecure("Username (" + entry.username + ")");
    logger.info("(leave password blank to keep current) ", false);
    string newPass = pwdUtil::getInfoSecure("Password");

    if (!newName.empty()) entry.name = newName;
    if (!newUrl.empty())  entry.url  = newUrl;
    if (!newUser.empty()) entry.username = newUser;
    if (!newPass.empty()) entry.password = newPass;

    entry.update_time = format("{:%Y-%m-%d %H-%M-%S}", chrono::system_clock::now());
    return nowTable->updateData(entry);
}

// query
// * -n <name>
// * -u <url>
// (specify the parameter type with option.)
bool pwd::query(const std::vector<std::string>& args){
    if(!checkConnect()) return false;
    if(args.empty()){
        logger.error("\"query\" command should have at least one parameter.");
        return false;
    }
    if(args.size() != 2){
        logger.error("\"query\" command should have one option and one matching parameter.");
        return false;
    }
    if(args[0][0] != '-'){
        logger.error("Usage: query -n <name> Or query -u <url>");
        return false;
    }
    if(args[0] == "-n"){
        vector<Entry> res = nowTable->getDataByName(args[1]);
        if(res.empty()){
            logger.info("No record inside.");
        }else if(res.size() == 1){
            pwdUtil::clipboardCopy(res[0].password);
            res[0] = {};
            logger.info("Password copied to clipboard (clears in 30s).");
        }else{
            string user = pwdUtil::getStr("Multiple records matching, specify your username: ");
            for(const Entry& entry : res){
                if(entry.username == user){
                    pwdUtil::clipboardCopy(entry.password);
                    logger.info("Password copied to clipboard (clears in 30s).");
                    break;
                }
            }
        }
    }else if(args[0] == "-u"){
        vector<Entry> res = nowTable->getDataByURL(args[1]);
        if(res.empty()){
            logger.info("No record inside.");
        }else if(res.size() == 1){
            pwdUtil::clipboardCopy(res[0].password);
            res[0] = {};
            logger.info("Password copied to clipboard (clears in 30s).");
        }else{
            string user = pwdUtil::getStr("Multiple records matching, specify your username: ");
            for(const Entry& entry : res){
                if(entry.username == user){
                    pwdUtil::clipboardCopy(entry.password);
                    logger.info("Password copied to clipboard (clears in 30s).");
                    break;
                }
            }
        }
    }else{
        logger.error("Unknown option: " + args[0]);
        return false;
    }
    return true;
}
// show the path of current database, if it exists.
bool pwd::where(const std::vector<std::string> &args) {
    if(!checkConnect()) return false;
    if(!args.empty()){
        logger.error("\"where\" command doesn't need any arguments.");
        return false;
    }
    logger.info("Now, the database is located at " + databasePath);
    return true;
}