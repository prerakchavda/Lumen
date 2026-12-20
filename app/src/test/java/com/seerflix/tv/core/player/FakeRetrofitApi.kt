package com.seerflix.tv.core.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Proxy
import java.lang.reflect.WildcardType
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/**
 * One faked HTTP API (a Retrofit interface of suspend functions). A stubbed call answers with its
 * block, which may suspend (to hold a request open) or throw (a failed request). Any other call
 * answers like an empty server when the declared result allows it, and fails otherwise.
 */
internal class FakeRetrofitApi(private val name: String) {
    data class Call(val method: String, val args: List<Any?>)

    private val answers = ConcurrentHashMap<String, suspend (List<Any?>) -> Any?>()
    private val recorded = MutableStateFlow<List<Call>>(emptyList())

    fun on(method: String, answer: suspend (args: List<Any?>) -> Any?) {
        answers[method] = answer
    }

    /** The arguments of every call made to [method] so far, in order. */
    fun callsTo(method: String): List<List<Any?>> = recorded.value.filter { it.method == method }.map { it.args }

    /** Suspends until [method] was called with arguments that satisfy [matches]; returns them. */
    suspend fun awaitCall(method: String, matches: (args: List<Any?>) -> Boolean = { true }): List<Any?> {
        fun find(calls: List<Call>) = calls.firstOrNull { it.method == method && matches(it.args) }
        return checkNotNull(find(recorded.first { find(it) != null })).args
    }

    inline fun <reified T : Any> create(): T = create(T::class.java)

    fun <T : Any> create(type: Class<T>): T = type.cast(
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            val arguments: List<Any?> = args?.toList().orEmpty()
            if (method.declaringClass == Any::class.java) {
                objectMethod(proxy, method, arguments)
            } else {
                answer(method, arguments)
            }
        }
    )!!

    private fun answer(method: Method, args: List<Any?>): Any? {
        // The last argument of a suspend function is its continuation.
        @Suppress("UNCHECKED_CAST")
        val continuation = args.last() as Continuation<Any?>
        val arguments = args.dropLast(1)
        recorded.update { it + Call(method.name, arguments) }
        val stubbed = answers[method.name]
        val block: suspend () -> Any? = { if (stubbed != null) stubbed(arguments) else emptyAnswer(method) }
        return block.startCoroutineUninterceptedOrReturn(continuation)
    }

    private fun objectMethod(proxy: Any, method: Method, args: List<Any?>): Any = when (method.name) {
        "equals" -> proxy === args.firstOrNull()
        "hashCode" -> System.identityHashCode(proxy)
        else -> "Fake$name"
    }

    private fun emptyAnswer(method: Method): Any {
        val continuation = method.genericParameterTypes.last() as ParameterizedType
        val declared = continuation.actualTypeArguments.first()
        val result = (declared as? WildcardType)?.lowerBounds?.firstOrNull() ?: declared
        return when ((result as? ParameterizedType)?.rawType ?: result) {
            Unit::class.java -> Unit
            List::class.java -> emptyList<Any>()
            else -> error("$name.${method.name} is not available on this fake server")
        }
    }
}
