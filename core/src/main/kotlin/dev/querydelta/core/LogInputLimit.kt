package dev.querydelta.core

/** Applies independently to each UTF-8 input, before SQL extraction. */
object LogInputLimit {
    val maxMiB: Int = 10
    val maxBytes: Long = maxMiB * 1024L * 1024L

    fun accepts(byteCount: Long): Boolean = byteCount in 0L..maxBytes
}
