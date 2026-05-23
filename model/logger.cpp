#include "logger.h"
using namespace std;
using namespace pwd;

Logger::Logger():out(&Logger::work, this){}

Logger& Logger::getLogger() {
    static Logger logger;
    return logger;
}

Logger::~Logger() {
    open = false;
    this->cv.notify_all();
    if(this->out.joinable()) this->out.join();
}

void Logger::work() {
    unique_lock<std::mutex> lock(this->outMutex);
    while(this->open){
        this->cv.wait(lock, [this]()->bool{
            return !open || !this->msg.empty();
        });
        if(!open) break;
        while(!msg.empty()){
            auto node = msg.front();
            switch(node.first){
                case Type::INFO: {
                    cout << node.second << flush;
                    break;
                }
                case Type::ERROR: {
                    cout << "[ERROR] " << node.second << flush;
                    break;
                }
            }
            msg.pop();
        }
    }
}

void Logger::log(Type type, const string & str, bool newLine) {
    lock_guard<mutex> lock(outMutex);
    if(str.empty()){
        if(!newLine) return;
        this->msg.emplace(type, "\n");
        this->cv.notify_all();
        return;
    }
    this->msg.emplace(type, str + (newLine && str[str.length()-1] != '\n' ? "\n" : ""));
    this->cv.notify_all();
}
void Logger::info(const string& str, bool newLine){
    this->log(Type::INFO, str, newLine);
}
void Logger::error(const string& str, bool newLine){
    this->log(Type::ERROR, str, newLine);
}