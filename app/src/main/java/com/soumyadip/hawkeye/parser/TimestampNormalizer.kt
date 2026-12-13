package com.soumyadip.hawkeye.parser

object TimestampNormalizer {

    fun normalize(rawTimestamp: Long, fallbackPostTime: Long): Long {
        if (rawTimestamp <= 0L) return fallbackPostTime
        return if (rawTimestamp < 10_000_000_000L) {
            rawTimestamp * 1000L
        } else {
            rawTimestamp
        }
    }
}
