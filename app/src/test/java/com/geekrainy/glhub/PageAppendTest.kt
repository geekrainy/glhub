package com.geekrainy.glhub

import com.geekrainy.glhub.data.ThreadItem
import com.geekrainy.glhub.vm.PageAppend
import com.geekrainy.glhub.vm.mergeThreads
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class PageAppendTest {
    @Test fun mergePreservesOrderAndFirstOccurrence() {
        val a = ThreadItem(tid = 1L, title = "A")
        val b = ThreadItem(tid = 2L, title = "B")
        assertEquals(listOf(a, b), mergeThreads(listOf(a), listOf(a.copy(title = "old"), b, b)))
    }

    @Test fun replacementIgnoresCancelledRequest() = runBlocking {
        val append = PageAppend()
        append.launch(this) { awaitCancellation() }
        yield()
        append.reset()
        append.launch(this) { awaitCancellation() }
        yield()
        assertTrue(append.loading)
        assertNull(append.error)
        append.reset()
        assertFalse(append.loading)
    }

    @Test fun failureAllowsRetryAndSuppressesConcurrentRequests() = runBlocking {
        val append = PageAppend()
        var calls = 0
        append.launch(this) { calls++; error("offline") }
        append.launch(this) { calls++ }
        yield()
        assertEquals(1, calls)
        assertEquals("offline", append.error)
        append.launch(this) { calls++ }
        yield()
        assertEquals(2, calls)
        assertNull(append.error)
        assertFalse(append.loading)
    }
}
