package dev.querydelta.core

enum class ExclusionReason { TOO_LONG, INCOMPLETE, MULTIPLE_STATEMENTS, UNSUPPORTED }
enum class BlockReason { INPUT_TOO_LARGE, MIXED_FORMATS, NO_VALID_SQL }
enum class ParseStatus { COMPLETE, PARTIAL, BLOCKED }

data class Exclusion(val line: Int, val reason: ExclusionReason)

data class ParseResult(
    val validCount: Int,
    val exclusions: List<Exclusion>,
    val blockedBy: BlockReason? = null,
) {
    val status: ParseStatus
        get() = when {
            blockedBy != null -> ParseStatus.BLOCKED
            exclusions.isNotEmpty() -> ParseStatus.PARTIAL
            else -> ParseStatus.COMPLETE
        }
}

/** Parses decoded UTF-8 text. Consume SQL synchronously and discard any work on cancellation. */
object HibernateLogParser {
    private const val MAX_SQL_BYTES = 64 * 1024
    private val ansi = Regex("\u001B\\[[0-9;]*m")
    private val level = Regex("""^(?:\d{4}-\d\d-\d\d[T ]\S+\s+|\d\d:\d\d:\S+\s+)?(?:TRACE|DEBUG|INFO|WARN|ERROR)\s+""")
    private val logger = Regex("""^(?:\d+\s+---\s+)?(?:\[[^\]]*]\s*)*org\.hibernate\.SQL\s*:\s*""")

    private enum class Format { SHOW_SQL, LOGGER }

    private fun marker(line: String): Pair<Format, String>? {
        if (line.startsWith("Hibernate:")) return Format.SHOW_SQL to line.removePrefix("Hibernate:").trimStart()
        val message = level.find(line)?.let { line.substring(it.range.last + 1) } ?: line
        val prefix = logger.find(message) ?: return null
        return Format.LOGGER to message.substring(prefix.range.last + 1)
    }

    fun parse(
        input: String,
        checkCancelled: () -> Unit = {},
        onSql: (line: Int, sql: String) -> Unit = { _, _ -> },
    ): ParseResult {
        checkCancelled()
        if (input.length > LogInputLimit.maxBytes ||
            !LogInputLimit.accepts(input.toByteArray().size.toLong())
        ) {
            return ParseResult(0, emptyList(), BlockReason.INPUT_TOO_LARGE)
        }

        // Reject mixed sources before delivering any SQL to the consumer.
        var format: Format? = null
        fun cleanLines() = input.lineSequence().map {
            checkCancelled()
            ansi.replace(it, "")
        }
        for (line in cleanLines()) {
            val source = marker(line.trimStart())?.first ?: continue
            if (format != null && format != source) {
                return ParseResult(0, emptyList(), BlockReason.MIXED_FORMATS)
            }
            format = source
        }
        if (format == null) return ParseResult(0, emptyList(), BlockReason.NO_VALID_SQL)

        var start = 0
        var bytes = 0
        var valid = 0
        val sql = StringBuilder()
        val exclusions = mutableListOf<Exclusion>()

        fun append(text: String) {
            if (bytes > MAX_SQL_BYTES) return
            bytes += if (text.length > MAX_SQL_BYTES) text.length else text.toByteArray().size
            if (sql.isNotEmpty()) bytes++
            if (bytes > MAX_SQL_BYTES) return
            if (sql.isNotEmpty()) sql.append('\n')
            sql.append(text)
        }

        fun finish() {
            if (start == 0) return
            checkCancelled()
            val statement = sql.toString()
            val error = if (bytes > MAX_SQL_BYTES) ExclusionReason.TOO_LONG else boundaryError(statement)
            if (error == null) {
                onSql(start, statement)
                valid++
            } else {
                exclusions.add(Exclusion(start, error))
            }
            start = 0
            bytes = 0
            sql.clear()
        }

        cleanLines().forEachIndexed { index, line ->
            val trimmed = line.trimStart()
            val event = marker(trimmed)
            when {
                event != null -> {
                    finish()
                    start = index + 1
                    append(event.second)
                }
                start == 0 -> Unit
                trimmed.isEmpty() -> Unit
                line.first().isWhitespace() && !level.containsMatchIn(trimmed) &&
                    !trimmed.startsWith("org.hibernate.") -> append(line)
                else -> finish()
            }
        }
        finish()
        return ParseResult(valid, exclusions, if (valid == 0) BlockReason.NO_VALID_SQL else null)
    }
}
