package org.serviteur.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.FilterInputStream

class WakeConfigInputTest {
    @Test
    fun readsTheFullConfigurationThroughShortProviderReads() {
        val config = "é".repeat(16_000)
        val input = object : FilterInputStream(ByteArrayInputStream(config.toByteArray(Charsets.UTF_8))) {
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
                super.read(bytes, offset, minOf(length, 733))
        }
        assertEquals(config, WakeConfig.readClientConfig(input))
    }

    @Test
    fun rejectsAConfigurationLargerThanTheByteLimit() {
        val input = ByteArrayInputStream(ByteArray(32_002))
        assertThrows(IllegalArgumentException::class.java) { WakeConfig.readClientConfig(input) }
        assertEquals(1, input.available())
    }
}
