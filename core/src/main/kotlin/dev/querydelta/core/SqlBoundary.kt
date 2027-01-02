package dev.querydelta.core

/** Only checks the event boundary. This is not a SQL grammar or a normalizer. */
internal fun boundaryError(sql: String): ExclusionReason? {
    var depth = 0
    var ended = false
    var hasKeyword = false
    var hasBody = false
    var i = 0
    while (i < sql.length) {
        val c = sql[i]
        when {
            c.isWhitespace() -> i++
            c == '#' || (sql.startsWith("--", i) && sql.getOrNull(i + 2)?.isWhitespace() == true) -> {
                val newline = sql.indexOf('\n', i)
                i = if (newline < 0) sql.length else newline + 1
            }
            sql.startsWith("/*", i) -> {
                if (sql.getOrNull(i + 2) in listOf('!', '+')) return ExclusionReason.UNSUPPORTED
                val end = sql.indexOf("*/", i + 2)
                if (end < 0) return ExclusionReason.INCOMPLETE
                i = end + 2
            }
            ended -> return ExclusionReason.MULTIPLE_STATEMENTS
            !hasKeyword -> {
                val start = i
                while (i < sql.length && (sql[i].isLetterOrDigit() || sql[i] == '_')) i++
                when (sql.substring(start, i).uppercase()) {
                    "SELECT", "INSERT", "UPDATE", "DELETE" -> hasKeyword = true
                    else -> return ExclusionReason.UNSUPPORTED
                }
            }
            c == ';' -> {
                ended = true
                i++
            }
            else -> {
                hasBody = true
                when (c) {
                    '(', ')' -> {
                        depth += if (c == '(') 1 else -1
                        if (depth < 0) return ExclusionReason.INCOMPLETE
                        i++
                    }
                    '\'', '"', '`' -> {
                        i++
                        while (true) {
                            if (i == sql.length) return ExclusionReason.INCOMPLETE
                            val next = sql[i++]
                            if (next == '\\') return ExclusionReason.UNSUPPORTED
                            if (next != c) continue
                            if (sql.getOrNull(i) != c) break
                            i++ // doubled quote
                        }
                    }
                    else -> i++
                }
            }
        }
    }
    return if (depth == 0 && hasBody) null else ExclusionReason.INCOMPLETE
}
