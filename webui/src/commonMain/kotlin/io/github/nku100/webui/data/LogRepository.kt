package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.platform.tailLinesText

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

data class LogPage(
    val date: String,
    val rotation: Int,
    val fileName: String,
    val path: String,
) {
    val displayName: String
        get() = if (rotation == 0) date else "$date-$rotation"
}

private val LOG_FILE_NAME_REGEX = Regex("""^(\d{4}-\d{2}-\d{2})(?:-(\d+))?\.log$""")

private fun isValidLogDate(year: Int, month: Int, day: Int): Boolean {
    if (year !in 1970..9999 || month !in 1..12) return false
    val maxDay = when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
    return day in 1..maxDay
}

internal fun parseLogPageFileName(
    fileName: String,
    directory: String = LogRepository.DEFAULT_LOG_DIR,
): LogPage? {
    val match = LOG_FILE_NAME_REGEX.matchEntire(fileName) ?: return null
    val date = match.groupValues[1]
    val dateParts = date.split('-')
    val year = dateParts[0].toIntOrNull() ?: return null
    val month = dateParts[1].toIntOrNull() ?: return null
    val day = dateParts[2].toIntOrNull() ?: return null
    if (!isValidLogDate(year, month, day)) return null

    val rotationText = match.groupValues[2]
    val rotation = if (rotationText.isEmpty()) 0 else rotationText.toIntOrNull() ?: return null
    val path = if (directory.endsWith("/")) "$directory$fileName" else "$directory/$fileName"
    return LogPage(
        date = date,
        rotation = rotation,
        fileName = fileName,
        path = path,
    )
}

class LogRepository(
    private val files: LogFileStore,
    private val logsDir: String = DEFAULT_LOG_DIR,
) {
    suspend fun listPages(): List<LogPage> =
        files.list(logsDir)
            .mapNotNull { parseLogPageFileName(it, logsDir) }
            .sortedWith(
                compareByDescending<LogPage> { it.date }
                    .thenByDescending { it.rotation },
            )

    suspend fun readPage(page: LogPage, maxLines: Int = PAGE_LINE_LIMIT): String =
        tailLinesText(files.readTail(page.path, maxLines), maxLines)

    suspend fun clearPage(page: LogPage) = files.clear(page.path)

    suspend fun deletePage(page: LogPage) = files.delete(page.path)

    companion object {
        const val PAGE_LINE_LIMIT = 1000
        val DEFAULT_LOG_DIR: String = ModuleInfo.CONFIG_PATH.replace("config.json", "logs")
    }
}
