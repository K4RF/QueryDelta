package dev.querydelta.core

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LogInputLimitTest {
    @Test
    fun `accepts inputs up to and including ten MiB`() {
        assertTrue(LogInputLimit.accepts(10_485_759L))
        assertTrue(LogInputLimit.accepts(10_485_760L))
        assertFalse(LogInputLimit.accepts(10_485_761L))
    }

    @Test
    fun `rejects unknown and overflowing sizes`() {
        assertFalse(LogInputLimit.accepts(-1L))
        assertFalse(LogInputLimit.accepts(Long.MAX_VALUE))
    }
}
