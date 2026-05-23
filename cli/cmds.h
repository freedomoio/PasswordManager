#pragma once
#ifndef PWD_RECORD_CMDS_H
#define PWD_RECORD_CMDS_H

#include "cli_manager.h"
#include "../model/logger.h"
#include "../controller/controller.h"
#include "../model/table.h"

namespace pwd{
    const std::string PROMPT_OK = "passman$> ";
    const std::string PROMPT_BAD = "badman $> ";
    // create a table to store data
    bool connect(const std::vector<std::string>& args);
    bool disconnect(const std::vector<std::string>& args);
    bool create(const std::vector<std::string>& args);
    bool del(const std::vector<std::string>& args);
    bool help(const std::vector<std::string>& args);
    bool table(const std::vector<std::string>& args);
    bool switchTable(const std::vector<std::string>& args);
    bool add(const std::vector<std::string>& args);
    bool remove(const std::vector<std::string>& args);
    bool update(const std::vector<std::string>& args);
    bool query(const std::vector<std::string>& args);
    bool where(const std::vector<std::string>& args);

    //Controller controller;
    extern std::string databasePath;
    extern Table* nowTable;
    extern CLIManager manager;
    extern Logger& logger;
}

#endif //PWD_RECORD_CMDS_H
