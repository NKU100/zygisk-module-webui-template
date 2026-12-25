/* Copyright 2022-2023 John "topjohnwu" Wu
 *
 * Permission to use, copy, modify, and/or distribute this software for any
 * purpose with or without fee is hereby granted.
 *
 * THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES WITH
 * REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY
 * AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY SPECIAL, DIRECT,
 * INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM
 * LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR
 * OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR
 * PERFORMANCE OF THIS SOFTWARE.
 */

/* Zygisk Module WebUI Template — example implementation
 *
 * Reads config.json written by the WebUI and logs according to per-package settings.
 *
 * Architecture note:
 *   preAppSpecialize() runs inside the app process (app UID), which cannot write to
 *   /data/adb/. Log lines are therefore sent to the companion process (root) via IPC,
 *   and the companion appends them to daily files under logs/.
 *
 * Companion protocol (uint8_t opcode first):
 *   OP_READ_CONFIG (0): companion replies with uint32_t len + config bytes.
 *   OP_WRITE_LOG   (1): module sends uint32_t len + log line; companion returns nothing.
 */

#include <unistd.h>
#include <fcntl.h>
#include <android/log.h>
#include <dirent.h>
#include <string>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <ctime>
#include <mutex>
#include <sys/file.h>
#include <sys/stat.h>

#include "zygisk.hpp"
#include "yyjson.h"

using zygisk::Api;
using zygisk::AppSpecializeArgs;
using zygisk::ServerSpecializeArgs;

// Write exactly n bytes, handling partial writes.
static ssize_t write_all(int fd, const void *buf, size_t n) {
    const char *p = static_cast<const char *>(buf);
    size_t left = n;
    while (left > 0) {
        ssize_t written = write(fd, p, left);
        if (written <= 0) return written;
        p += written;
        left -= (size_t)written;
    }
    return (ssize_t)n;
}

#if !defined(MODULE_ID) || !defined(MODULE_LOG_TAG)
#error "MODULE_ID and MODULE_LOG_TAG must be defined by the build from module.gradle.kts"
#endif
#define LOG_TAG    MODULE_LOG_TAG
#define DATA_DIR    "/data/adb/" MODULE_ID
#define CONFIG_PATH DATA_DIR "/config.json"
#define LOG_DIR     DATA_DIR "/logs"
#define LOG_LOCK_PATH DATA_DIR "/log.lock"

// IPC opcodes
static constexpr uint8_t OP_READ_CONFIG = 0;
static constexpr uint8_t OP_WRITE_LOG   = 1;

static constexpr mode_t LOG_DIR_MODE = 0700;
static constexpr mode_t LOG_FILE_MODE = 0600;
static constexpr int LOG_RETENTION_DAYS = 3;
static constexpr off_t LOG_MAX_BYTES = 10LL * 1024 * 1024;

struct LogDate {
    int year;
    int month;
    int day;
};

static bool isLeapYear(int year) {
    return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
}

static bool isValidDate(const LogDate &date) {
    if (date.year < 1970 || date.year > 9999 || date.month < 1 || date.month > 12) {
        return false;
    }
    static constexpr int days[] = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    int maxDay = days[date.month - 1];
    if (date.month == 2 && isLeapYear(date.year)) maxDay = 29;
    return date.day >= 1 && date.day <= maxDay;
}

static bool dateLess(const LogDate &left, const LogDate &right) {
    if (left.year != right.year) return left.year < right.year;
    if (left.month != right.month) return left.month < right.month;
    return left.day < right.day;
}

static bool parseFixedDigits(const char *text, int count, int &value) {
    int result = 0;
    for (int i = 0; i < count; ++i) {
        char c = text[i];
        if (c < '0' || c > '9') return false;
        result = result * 10 + (c - '0');
    }
    value = result;
    return true;
}

static bool parseDatePrefix(const char *text, size_t size, LogDate &date) {
    if (size < 10 || text[4] != '-' || text[7] != '-') return false;
    LogDate parsed{};
    return parseFixedDigits(text, 4, parsed.year) &&
        parseFixedDigits(text + 5, 2, parsed.month) &&
        parseFixedDigits(text + 8, 2, parsed.day) &&
        isValidDate(parsed) &&
        (date = parsed, true);
}

static bool parseLogFileName(const char *name, LogDate &date, unsigned int &index) {
    size_t size = strlen(name);
    if (size < 14 || !parseDatePrefix(name, size, date)) return false;

    if (name[10] == '.') {
        if (strcmp(name + 11, "log") != 0) return false;
        index = 0;
        return true;
    }
    if (name[10] != '-') return false;

    unsigned int rotation = 0;
    size_t pos = 11;
    bool hasDigit = false;
    while (pos < size && name[pos] != '.') {
        char c = name[pos];
        if (c < '0' || c > '9' || rotation > 100000000U) return false;
        rotation = rotation * 10U + (unsigned int)(c - '0');
        hasDigit = true;
        ++pos;
    }
    if (!hasDigit || pos >= size || strcmp(name + pos, ".log") != 0) return false;
    index = rotation;
    return true;
}

static LogDate currentLocalDate() {
    time_t now = time(nullptr);
    struct tm local{};
    if (now == (time_t)-1 || localtime_r(&now, &local) == nullptr) {
        return LogDate{1970, 1, 1};
    }
    return LogDate{local.tm_year + 1900, local.tm_mon + 1, local.tm_mday};
}

static bool extractLogDate(const std::string &line, LogDate &date) {
    return parseDatePrefix(line.data(), line.size(), date);
}

static std::string logPathFor(const LogDate &date, unsigned int index) {
    char name[64];
    if (index == 0) {
        snprintf(name, sizeof(name), "%04d-%02d-%02d.log", date.year, date.month, date.day);
    } else {
        snprintf(name, sizeof(name), "%04d-%02d-%02d-%u.log",
            date.year, date.month, date.day, index);
    }
    return std::string(LOG_DIR) + "/" + name;
}

static bool ensureLogDirectory() {
    if (mkdir(LOG_DIR, LOG_DIR_MODE) < 0 && errno != EEXIST) return false;
    return chmod(LOG_DIR, LOG_DIR_MODE) == 0;
}

static bool lockLogWriter(int &lockFd) {
    lockFd = open(LOG_LOCK_PATH, O_RDWR | O_CREAT | O_CLOEXEC, LOG_FILE_MODE);
    if (lockFd < 0) return false;
    fchmod(lockFd, LOG_FILE_MODE);
    while (flock(lockFd, LOCK_EX) < 0) {
        if (errno == EINTR) continue;
        close(lockFd);
        lockFd = -1;
        return false;
    }
    return true;
}

static void cleanupExpiredLogs(const LogDate &today) {
    struct tm cutoffTm{};
    cutoffTm.tm_year = today.year - 1900;
    cutoffTm.tm_mon = today.month - 1;
    cutoffTm.tm_mday = today.day - (LOG_RETENTION_DAYS - 1);
    cutoffTm.tm_hour = 12;
    cutoffTm.tm_isdst = -1;
    if (mktime(&cutoffTm) == (time_t)-1) return;
    LogDate cutoff{cutoffTm.tm_year + 1900, cutoffTm.tm_mon + 1, cutoffTm.tm_mday};

    DIR *dir = opendir(LOG_DIR);
    if (!dir) return;
    while (struct dirent *entry = readdir(dir)) {
        if (entry->d_name[0] == '.') continue;
        LogDate date{};
        unsigned int index = 0;
        if (!parseLogFileName(entry->d_name, date, index)) continue;
        (void)index;
        if (!dateLess(date, cutoff)) continue;
        std::string path = std::string(LOG_DIR) + "/" + entry->d_name;
        unlink(path.c_str());
    }
    closedir(dir);
}

static unsigned int findHighestLogIndex(const LogDate &date) {
    unsigned int highest = 0;
    DIR *dir = opendir(LOG_DIR);
    if (!dir) return 0;
    while (struct dirent *entry = readdir(dir)) {
        if (entry->d_name[0] == '.') continue;
        LogDate entryDate{};
        unsigned int index = 0;
        if (!parseLogFileName(entry->d_name, entryDate, index)) continue;
        if (entryDate.year != date.year || entryDate.month != date.month ||
            entryDate.day != date.day) {
            continue;
        }
        if (index > highest) highest = index;
    }
    closedir(dir);
    return highest;
}

static int openLogFileForWrite(const LogDate &date, size_t lineSize) {
    unsigned int index = findHighestLogIndex(date);
    for (unsigned int attempts = 0; attempts < 1000000; ++attempts) {
        std::string path = logPathFor(date, index);
        struct stat st{};
        if (stat(path.c_str(), &st) == 0) {
            if (st.st_size > 0 && st.st_size >= LOG_MAX_BYTES) {
                ++index;
                continue;
            }
            if (st.st_size > 0 && st.st_size + (off_t)lineSize > LOG_MAX_BYTES) {
                ++index;
                continue;
            }
        }
        int fd = open(path.c_str(), O_WRONLY | O_CREAT | O_APPEND | O_CLOEXEC, LOG_FILE_MODE);
        if (fd >= 0) fchmod(fd, LOG_FILE_MODE);
        return fd;
    }
    return -1;
}

static void companion_appendLog(const std::string &line) {
    static std::mutex logMutex;
    std::lock_guard<std::mutex> guard(logMutex);

    int lockFd = -1;
    if (!lockLogWriter(lockFd)) return;
    if (!ensureLogDirectory()) {
        close(lockFd);
        return;
    }

    LogDate today = currentLocalDate();
    static int lastCleanupDate = -1;
    int todayKey = today.year * 10000 + today.month * 100 + today.day;
    if (lastCleanupDate != todayKey) {
        cleanupExpiredLogs(today);
        lastCleanupDate = todayKey;
    }

    LogDate targetDate = today;
    extractLogDate(line, targetDate);
    int fd = openLogFileForWrite(targetDate, line.size());
    if (fd >= 0) {
        write_all(fd, line.data(), line.size());
        close(fd);
    }
    close(lockFd);
}

static void companion_handler(int sock) {
    uint8_t op = OP_READ_CONFIG;
    if (read(sock, &op, 1) != 1) return;

    if (op == OP_READ_CONFIG) {
        std::string config;
        int cfd = open(CONFIG_PATH, O_RDONLY);
        if (cfd >= 0) {
            char buf[4096];
            ssize_t n;
            while ((n = read(cfd, buf, sizeof(buf))) > 0)
                config.append(buf, n);
            close(cfd);
        }
        uint32_t len = (uint32_t)config.size();
        write_all(sock, &len, sizeof(len));
        if (len > 0) write_all(sock, config.data(), len);

    } else if (op == OP_WRITE_LOG) {
        uint32_t len = 0;
        if (read(sock, &len, sizeof(len)) != sizeof(len) || len == 0 || len > 65536) return;
        std::string line(len, '\0');
        ssize_t nread = 0;
        while (nread < (ssize_t)len) {
            ssize_t r = read(sock, &line[(size_t)nread], (size_t)(len - (uint32_t)nread));
            if (r <= 0) return;
            nread += r;
        }
        companion_appendLog(line);
    }
}

static char levelChar(int prio) {
    switch (prio) {
        case ANDROID_LOG_VERBOSE: return 'V';
        case ANDROID_LOG_DEBUG:   return 'D';
        case ANDROID_LOG_WARN:    return 'W';
        case ANDROID_LOG_ERROR:   return 'E';
        default:                  return 'I';
    }
}

/**
 * Build a dated logcat-time-format line and send it to the companion for writing.
 * Also calls __android_log_print so logcat still works normally.
 */
static void remoteLog(Api *api, int prio, const char *tag, const char *msg) {
    // Always log to logcat (works fine from app context)
    __android_log_print(prio, tag, "%s", msg);

    // Build formatted line: "YYYY-MM-DD HH:MM:SS.mmm  PID  TID  L TAG: msg\n"
    struct timespec ts{};
    clock_gettime(CLOCK_REALTIME, &ts);
    struct tm tm{};
    localtime_r(&ts.tv_sec, &tm);
    int ms = (int)(ts.tv_nsec / 1000000);

    char line[4096];
    int len = snprintf(line, sizeof(line),
        "%04d-%02d-%02d %02d:%02d:%02d.%03d %5d %5d %c %-16s: %s\n",
        tm.tm_year + 1900, tm.tm_mon + 1, tm.tm_mday,
        tm.tm_hour, tm.tm_min, tm.tm_sec, ms,
        (int)getpid(), (int)gettid(),
        levelChar(prio), tag, msg);
    if (len <= 0 || len >= (int)sizeof(line)) return;

    // Send to companion (root) via IPC
    int sock = api->connectCompanion();
    if (sock < 0) return;

    uint8_t op = OP_WRITE_LOG;
    uint32_t msgLen = (uint32_t)len;
    write_all(sock, &op, 1);
    write_all(sock, &msgLen, sizeof(msgLen));
    write_all(sock, line, (size_t)len);
    close(sock);
}

class MyModule : public zygisk::ModuleBase {
public:
    void onLoad(Api *api, JNIEnv *env) override {
        this->api = api;
        this->env = env;
    }

    void preAppSpecialize(AppSpecializeArgs *args) override {
        const char *process = env->GetStringUTFChars(args->nice_name, nullptr);
        preSpecialize(process);
        env->ReleaseStringUTFChars(args->nice_name, process);
    }

    void preServerSpecialize(ServerSpecializeArgs *args) override {
        preSpecialize("system_server");
    }

private:
    Api *api = nullptr;
    JNIEnv *env = nullptr;

    void preSpecialize(const char *process) {
        // Read config from companion (OP_READ_CONFIG)
        std::string configJson;
        int sock = api->connectCompanion();
        if (sock >= 0) {
            uint8_t op = OP_READ_CONFIG;
            write_all(sock, &op, 1);
            uint32_t len = 0;
            if (read(sock, &len, sizeof(len)) == sizeof(len) && len > 0) {
                configJson.resize(len);
                read(sock, &configJson[0], len);
            }
            close(sock);
        }

        if (configJson.empty()) {
            api->setOption(zygisk::Option::DLCLOSE_MODULE_LIBRARY);
            return;
        }

        yyjson_doc *doc = yyjson_read(configJson.data(), configJson.size(), 0);
        if (!doc) {
            api->setOption(zygisk::Option::DLCLOSE_MODULE_LIBRARY);
            return;
        }
        yyjson_val *root = yyjson_doc_get_root(doc);

        // Check enabled flag
        yyjson_val *enabledVal = yyjson_obj_get(root, "enabled");
        if (enabledVal && yyjson_is_bool(enabledVal) && !yyjson_get_bool(enabledVal)) {
            yyjson_doc_free(doc);
            api->setOption(zygisk::Option::DLCLOSE_MODULE_LIBRARY);
            return;
        }

        // Check targetPackages
        bool targeted = false;
        yyjson_val *targets = yyjson_obj_get(root, "targetPackages");
        if (yyjson_is_arr(targets)) {
            size_t idx, max;
            yyjson_val *pkg;
            yyjson_arr_foreach(targets, idx, max, pkg) {
                if (yyjson_is_str(pkg) &&
                    strcmp(yyjson_get_str(pkg), process) == 0) {
                    targeted = true;
                    break;
                }
            }
        }
        if (!targeted) {
            yyjson_doc_free(doc);
            api->setOption(zygisk::Option::DLCLOSE_MODULE_LIBRARY);
            return;
        }

        // Per-package settings
        const char *logLevel = "INFO";
        const char *logTag   = process;
        bool dumpStack       = false;

        yyjson_val *pkgSettings = yyjson_obj_get(root, "packageSettings");
        if (yyjson_is_obj(pkgSettings)) {
            yyjson_val *thisPkg = yyjson_obj_get(pkgSettings, process);
            if (yyjson_is_obj(thisPkg)) {
                yyjson_val *v;
                v = yyjson_obj_get(thisPkg, "logLevel");
                if (yyjson_is_str(v)) logLevel = yyjson_get_str(v);
                v = yyjson_obj_get(thisPkg, "logTag");
                if (yyjson_is_str(v) && yyjson_get_len(v) > 0) logTag = yyjson_get_str(v);
                v = yyjson_obj_get(thisPkg, "dumpStackTrace");
                if (yyjson_is_bool(v)) dumpStack = yyjson_get_bool(v);
            }
        }

        int prio = (strcmp(logLevel, "DEBUG") == 0) ? ANDROID_LOG_DEBUG
                 : (strcmp(logLevel, "WARN")  == 0) ? ANDROID_LOG_WARN
                 :                                     ANDROID_LOG_INFO;

        char msgBuf[2048];
        snprintf(msgBuf, sizeof(msgBuf),
            "[" LOG_TAG "] process=%s logLevel=%s dumpStackTrace=%s",
            process, logLevel, dumpStack ? "true" : "false");
        remoteLog(api, prio, logTag, msgBuf);

        if (dumpStack) {
            snprintf(msgBuf, sizeof(msgBuf),
                "[" LOG_TAG "] stack trace requested for %s (implement hook here)", process);
            remoteLog(api, prio, logTag, msgBuf);
        }

        yyjson_doc_free(doc);
    }
};

REGISTER_ZYGISK_MODULE(MyModule)
REGISTER_ZYGISK_COMPANION(companion_handler)
