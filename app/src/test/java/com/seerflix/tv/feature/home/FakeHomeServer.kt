package com.seerflix.tv.feature.home

import com.seerflix.tv.core.network.JellyfinItemsResponse
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Proxy
import java.lang.reflect.WildcardType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * One faked HTTP API for the Home tests. Stubbed calls answer with the given block; any other call
 * answers like an empty server when that is possible and fails otherwise, which the repository
 * treats as that request failing.
 */
internal class FakeHomeServer(private val name: String) {
    private val answers = ConcurrentHashMap<String, (List<Any?>) -> Any?>()
    private val calls = CopyOnWriteArrayList<Pair<String, List<Any?>>>()

    @Volatile
    private var paused: CountDownLatch? = null

    @Volatile
    private var unreachable = false

    /** Every request made from now on fails the way an unreachable server does. */
    fun failEverything() {
        unreachable = true
    }

    operator fun set(method: String, answer: (List<Any?>) -> Any?) {
        answers[method] = answer
    }

    /** Requests made from now on wait until [resume], so nothing that needs the server can finish. */
    fun pause() {
        paused = CountDownLatch(1)
    }

    fun resume() {
        paused?.countDown()
        paused = null
    }

    /** The arguments of every call made to [method], in order. */
    fun callsTo(method: String): List<List<Any?>> = calls.filter { it.first == method }.map { it.second }

    inline fun <reified T : Any> api(): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, args ->
        // The last argument of a suspend function is its continuation.
        val arguments = args.orEmpty().dropLast(1)
        paused?.await(WAIT_SECONDS, TimeUnit.SECONDS)
        calls += method.name to arguments
        if (unreachable) throw java.io.IOException("unreachable")
        val answer = answers[method.name]
        if (answer != null) answer(arguments) else emptyAnswer(method)
    } as T

    fun emptyAnswer(method: Method): Any {
        val continuation = method.genericParameterTypes.last() as ParameterizedType
        val declared = continuation.actualTypeArguments.first()
        val result = (declared as? WildcardType)?.lowerBounds?.firstOrNull() ?: declared
        return when ((result as? ParameterizedType)?.rawType ?: result) {
            Unit::class.java -> Unit
            List::class.java -> emptyList<Any>()
            JellyfinItemsResponse::class.java -> JellyfinItemsResponse()
            else -> error("Unexpected $name.${method.name} call")
        }
    }
}

/**
 * Holds a faked response back until the test lets it through, the way a slow server would. The
 * request thread waits on a latch (bounded, so a failing test cannot hang the build).
 */
internal class ResponseGate {
    private val arrived = CountDownLatch(1)
    private val released = CountDownLatch(1)

    /** Called by the fake server from the request's thread. */
    fun hold() {
        arrived.countDown()
        check(released.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The held response was never released" }
    }

    /** Blocks until the request has reached the server. */
    fun awaitRequest() {
        check(arrived.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The request never reached the server" }
    }

    fun release() = released.countDown()
}

private const val WAIT_SECONDS = 15L
