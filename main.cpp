#include <iostream>
#include <sstream>
#include "cli/cmds.h"

int main() {
    std::string input;
    pwd::logger.info(pwd::PROMPT_OK, false);
    while(true){
        std::getline(std::cin, input);
        if(input.empty()) continue;
        if("quit" == input) break;
        std::istringstream iss(input);

        std::string cmd;
        std::string token;
        iss >> cmd;
        std::vector<std::string> args;
        while(iss >> token){
            args.push_back(token);
        }

        int res = pwd::manager.execute(cmd, args);
        if(res == -1){
            pwd::logger.error("Unknown command.");
        }
        pwd::logger.info(res == 1 ? pwd::PROMPT_OK : pwd::PROMPT_BAD, false);
    }
    return 0;
}
