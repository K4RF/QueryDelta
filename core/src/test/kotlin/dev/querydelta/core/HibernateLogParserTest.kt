package dev.querydelta.core

import java.util.concurrent.CancellationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class HibernateLogParserTest {
    private val parser = HibernateLogParser

    @Test
    fun `counts the booking fixtures without deduplication`() {
        for ((file, count) in mapOf("before.log" to 101, "after.log" to 2)) {
            val input = requireNotNull(javaClass.getResource("/booking-list/$file")).readText()
            val result = parser.parse(input)
            assertEquals(ParseStatus.COMPLETE, result.status)
            assertEquals(count, result.validCount)
        }
    }

    @Test
    fun `collects formatted SQL and ignores bind and application messages`() {
        val input = listOf(
            "INFO demo : Hibernate: select 99",
            "2025-03-10T10:00:00.000+09:00 DEBUG 123 --- [demo] [main] \u001b[36morg.hibernate.SQL\u001b[0m :",
            "    select 'a;--', 'it''s /* fine */', r.name",
            "    from room r where r.id = ?",
            "    TRACE org.hibernate.orm.jdbc.bind : binding parameter (1) <- [private]",
            "INFO demo : done",
        ).joinToString("\r\n")
        val actual = mutableListOf<Pair<Int, String>>()
        val result = parser.parse(input) { line, statement -> actual += line to statement }
        assertEquals(ParseStatus.COMPLETE, result.status)
        assertEquals(listOf(2 to input.lines().slice(2..3).joinToString("\n")), actual)
        assertFalse(result.toString().contains("private"))
    }

    @Test
    fun `keeps duplicates and recognizes all four supported verbs`() {
        val repeated = "Hibernate: select 1\n".repeat(10)
        assertEquals(10, parser.parse(repeated).validCount)
        val input = repeated + "Hibernate: insert into t values (1)\n" +
            "Hibernate: update t set a = 1\nHibernate: delete from t;"
        assertEquals(13, parser.parse(input).validCount)
    }

    @Test
    fun `blocks ambiguous inputs before exposing any statements`() {
        val mixed = "Hibernate: select 1\nDEBUG org.hibernate.SQL : select 1"
        val result = parser.parse(mixed) { _, _ -> error("Unexpected callback") }
        assertEquals(BlockReason.MIXED_FORMATS, result.blockedBy)
        assertEquals(ParseStatus.BLOCKED, result.status)
        listOf("", "INFO demo : unrelated", "Hibernate: select (").forEach {
            assertEquals(BlockReason.NO_VALID_SQL, parser.parse(it).blockedBy)
        }
    }

    @Test
    fun `partial analysis carries only locations and reason codes`() {
        val input = "Hibernate: select 1\nHibernate: select 'sensitive\nHibernate: select 2"
        val result = parser.parse(input)
        assertEquals(ParseStatus.PARTIAL, result.status)
        assertEquals(2, result.validCount)
        assertEquals(listOf(Exclusion(2, ExclusionReason.INCOMPLETE)), result.exclusions)
        assertFalse(result.toString().contains("sensitive"))
    }

    @Test
    fun `distinguishes terminators from quoted and commented punctuation`() {
        val result = parser.parse(
            """
            Hibernate: /* read */ select '(;)', (1); -- done
            Hibernate: select 1; delete from t
            Hibernate: alter table t drop c
            Hibernate: select (1
            Hibernate: select 2 /* unfinished
            Hibernate: select /*+ hint */ 3
            Hibernate: select 4 /* ; */; # comment
            """.trimIndent()
        )
        assertEquals(2, result.validCount)
        assertEquals(listOf(
            Exclusion(2, ExclusionReason.MULTIPLE_STATEMENTS),
            Exclusion(3, ExclusionReason.UNSUPPORTED),
            Exclusion(4, ExclusionReason.INCOMPLETE),
            Exclusion(5, ExclusionReason.INCOMPLETE),
            Exclusion(6, ExclusionReason.UNSUPPORTED),
        ), result.exclusions)
    }

    @Test
    fun `checks UTF-8 bytes including line endings at the input limit`() {
        val prefix = "Hibernate: select 1\r\nINFO 한"
        val filler = "x".repeat(10_485_760 - prefix.toByteArray().size)
        assertNull(parser.parse(prefix + filler.dropLast(1)).blockedBy)
        assertEquals(1, parser.parse(prefix + filler).validCount)
        assertEquals(BlockReason.INPUT_TOO_LARGE, parser.parse(prefix + filler + "x").blockedBy)
    }

    @Test
    fun `drops one oversized candidate and resumes at the next event`() {
        val prefix = "select '한"
        val payload = prefix + "x".repeat(65_536 - prefix.toByteArray().size - 1)
        val result = parser.parse(
            "Hibernate: ${payload.dropLast(1)}'\nHibernate: $payload'\n" +
                "Hibernate: ${payload}x'\n    overflow\nHibernate: select 1\n"
        )
        assertEquals(3, result.validCount)
        assertEquals(listOf(Exclusion(3, ExclusionReason.TOO_LONG)), result.exclusions)
    }

    @Test
    fun `propagates cancellation instead of returning partial results`() {
        var count = 0
        assertThrows(CancellationException::class.java) {
            parser.parse("Hibernate: select 1\n".repeat(10), {
                if (count == 2) throw CancellationException()
            }) { _, _ -> count++ }
        }
        assertEquals(2, count)
    }
}
