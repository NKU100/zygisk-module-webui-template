package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo

data class LogLine(
    val level: LogLevel,
    val tag: String,
    val message: String,
    val raw: String,
    val timestamp: String? = null,
    val pid: String? = null,
    val tid: String? = null,
)

enum class LogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR, FATAL, UNKNOWN }

class LogRepository(
    private val files: FileStore,
    private val logPath: String = DEFAULT_LOG_PATH,
) {
    suspend fun read(): String = files.read(logPath)

    suspend fun clear() {
        files.write(logPath, "")
    }

    companion object {
        val DEFAULT_LOG_PATH: String = ModuleInfo.CONFIG_PATH.replace("config.json", "module.log")
    }
}
