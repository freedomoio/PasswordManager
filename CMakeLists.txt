cmake_minimum_required(VERSION 4.2)
project(pwd_record)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_FLAGS_DEBUG "-O0 -g")

find_package(SQLite3 REQUIRED)
find_package(OpenSSL REQUIRED)

add_executable(pwd_record main.cpp
        model/entry.h
        cli/cli_manager.h
        cli/cmds.h
        controller/controller.cpp
         controller/controller.h
         model/table.h
        cli/cmds.cpp
        model/logger.cpp
        model/logger.h
        model/table.cpp
        util.h
        util.cpp
        sole/sole.hpp
)
target_link_libraries(pwd_record PRIVATE SQLite::SQLite3 OpenSSL::Crypto)