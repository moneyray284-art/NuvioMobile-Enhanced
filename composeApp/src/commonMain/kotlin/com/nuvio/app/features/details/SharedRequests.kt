package com.nuvio.app.features.details

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * Runs a request once for everybody who asks for the same key while it is on its way. It goes on when
 * one of them stops waiting, so the others still get their answer.
 */
internal class SharedRequests<V>(private val scope: CoroutineScope) {
    private val lock = SynchronizedObject()
    private val running = HashMap<String, Deferred<V>>()

    suspend fun run(key: String, request: suspend () -> V): V {
        val shared = synchronized(lock) {
            running.getOrPut(key) { scope.async(start = CoroutineStart.LAZY) { request() } }
        }
        shared.invokeOnCompletion {
            synchronized(lock) { if (running[key] === shared) running.remove(key) }
        }
        return shared.await()
    }

    /** Whoever asks from now on gets a new request. Those who wait already still get theirs. */
    fun forget() {
        synchronized(lock) { running.clear() }
    }
}
