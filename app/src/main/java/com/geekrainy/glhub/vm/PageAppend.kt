package com.geekrainy.glhub.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.geekrainy.glhub.data.ThreadItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun mergeThreads(current: List<ThreadItem>, incoming: List<ThreadItem>): List<ThreadItem> {
    val seen = current.mapTo(HashSet()) { it.tid }
    return current + incoming.filter { seen.add(it.tid) }
}

internal class PageAppend {
    private var job: Job? = null
    private var generation = 0
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun reset() {
        generation++
        job?.cancel()
        loading = false
        error = null
    }

    fun launch(scope: CoroutineScope, fetch: suspend () -> Unit) {
        if (loading) return
        val request = generation
        loading = true
        error = null
        job = scope.launch {
            try {
                fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == request) error = e.friendly()
            } finally {
                if (generation == request) loading = false
            }
        }
    }
}
