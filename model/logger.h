#ifndef PWD_RECORD_LOGGER_H
#define PWD_RECORD_LOGGER_H
#include <thread>
#include <iostream>
#include <queue>
#include <condition_variable>

namespace pwd{
enum class Type{
    INFO, ERROR
};
class LoggerBuilder;
class Logger;

class Logger {
private:
    std::thread out;
    std::queue<std::pair<Type, std::string>> msg;
    std::condition_variable cv;
    std::mutex outMutex;
    std::atomic<bool> open{true};
    friend class LoggerBuilder;

    Logger();

    void work();

public:
    static Logger &getLogger();

    void log(Type, const std::string&, bool newLine);
    void info(const std::string&, bool newLine = true);
    void error(const std::string&, bool newLine = true);

    Logger(const Logger&)=delete;
    Logger(Logger&&)=delete;
    Logger& operator=(const Logger&)=delete;
    Logger& operator=(Logger&&)=delete;
    ~Logger();
};
}


#endif //PWD_RECORD_LOGGER_H
