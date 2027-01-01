package com.example.data.media

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DebouncedActionTriggerTest {

    @Test
    fun rapidTriggersCoalesceIntoSingleExecution() = runBlocking {
        var count = 0
        val trigger = DebouncedActionTrigger(this, debounceMs = 80L) {
            count++
        }

        repeat(5) {
            trigger.trigger()
            delay(15L)
        }
        assertEquals(0, count)

        delay(140L)
        assertEquals(1, count)
    }

    @Test
    fun cancelPreventsPendingExecution() = runBlocking {
        var count = 0
        val trigger = DebouncedActionTrigger(this, debounceMs = 80L) {
            count++
        }

        trigger.trigger()
        delay(20L)
        trigger.cancel()
        delay(140L)
        assertEquals(0, count)
    }
}
