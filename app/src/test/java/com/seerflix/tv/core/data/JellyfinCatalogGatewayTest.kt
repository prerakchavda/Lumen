package com.seerflix.tv.core.data

import com.seerflix.tv.core.network.CrossServerLinks
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Proxy

class JellyfinCatalogGatewayTest {
    private fun api(handler: (String, Array<out Any?>) -> Any?): JellyfinApi =
        Proxy.newProxyInstance(
            JellyfinApi::class.java.classLoader,
            arrayOf(JellyfinApi::class.java)
        ) { _, method, args -> handler(method.name, args ?: emptyArray()) } as JellyfinApi

    @Test
    fun `single server resume keeps its order and requested limit`() = runTest {
        val items = listOf(
            JellyfinItemDto(id = "b", name = "B", type = "Movie"),
            JellyfinItemDto(id = "a", name = "A", type = "Movie")
        )
        val gateway = JellyfinCatalogGateway(
            api { name, args ->
                assertEquals("getResumeItems", name)
                assertEquals("profile-user", args[0])
                JellyfinItemsResponse(items = items)
            },
            null
        ) { CrossServerLinks.EMPTY }
        assertEquals(listOf("b"), gateway.resumeDtos("profile-user", 1).map { it.id })
        assertNull(gateway.sessionFor("friend~item", "profile-user"))
    }

    @Test
    fun `transport failures are optional but cancellation always propagates`() = runTest {
        val gateway = JellyfinCatalogGateway(api { _, _ -> error("unexpected API call") }, null) {
            CrossServerLinks.EMPTY
        }
        val home = gateway.homeSession("profile-user")
        assertNull(gateway.onServer<String>(home) { error("offline") })
        try {
            gateway.onServer<String>(home) { throw CancellationException("superseded") }
            fail("Cancellation must propagate")
        } catch (expected: CancellationException) {
            assertEquals("superseded", expected.message)
        }
    }
}
