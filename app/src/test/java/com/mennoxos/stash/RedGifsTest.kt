package com.mennoxos.stash

import com.mennoxos.stash.redgifs.RedGifsClient
import com.mennoxos.stash.redgifs.RedGifsException
import com.mennoxos.stash.redgifs.RgOrder
import com.mennoxos.stash.shorts.RedGifsShort
import com.mennoxos.stash.shorts.ShortsSources
import com.mennoxos.stash.ui.screens.RedGifsLists
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RedGifsTest {
    private val server = MockWebServer()
    private var tokens = 0
    private var validToken = "t1"
    private val seen = mutableListOf<RecordedRequest>()

    private fun gif(id: String, user: String, date: Long, type: Int = 1) =
        """{"id":"$id","createDate":$date,"width":1080,"height":1920,"userName":"$user","type":$type,"tags":["A","B"],"urls":{"sd":"https://x/$id-sd.mp4","hd":"https://x/$id-hd.mp4","poster":"https://x/$id.jpg"},"unknownField":1}"""

    @Before fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                val path = request.path.orEmpty()
                if (path == "/v2/auth/temporary") { tokens++; return MockResponse().setBody("""{"token":"t$tokens","addr":"1.2.3.4"}""") }
                if (request.getHeader("Authorization") != "Bearer $validToken") return MockResponse().setResponseCode(401).setBody("""{"error":{"code":"Unauthorized","message":"bad token"}}""")
                return when {
                    path.startsWith("/v2/gifs/search") -> MockResponse().setBody("""{"page":1,"pages":2,"total":3,"gifs":[${gif("a", "u1", 3)},${gif("img", "u1", 2, type = 2)},${gif("b", "u2", 1)}]}""")
                    path.startsWith("/v2/users/alice/search") -> MockResponse().setBody("""{"page":1,"pages":1,"gifs":[${gif("a1", "alice", 10)},${gif("a2", "alice", 5)}]}""")
                    path.startsWith("/v2/users/bob/search") -> MockResponse().setBody("""{"page":1,"pages":3,"gifs":[${gif("b1", "bob", 7)}]}""")
                    path.startsWith("/v2/users/") -> MockResponse().setResponseCode(404).setBody("""{"error":{"message":"user not found"}}""")
                    path.startsWith("/v2/gifs/fresh") -> MockResponse().setBody("""{"gif":${gif("fresh", "u", 1)}}""")
                    path.startsWith("/v2/gifs?ids=") -> MockResponse().setBody("""{"gifs":[${gif("y", "u", 1)},${gif("x", "u", 2)}]}""")
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        server.start()
    }

    @After fun down() = server.shutdown()

    private fun client() = RedGifsClient(OkHttpClient(), server.url("/").toString().trimEnd('/'))

    @Test fun searchSendsTokenAndFiltersImages() = runBlocking {
        val p = client().search("dance pov", RgOrder.TOP7, page = 1)
        assertEquals(listOf("a", "b"), p.gifs.map { it.id })
        assertTrue(p.hasMore)
        val req = seen.last { it.path!!.startsWith("/v2/gifs/search") }
        assertEquals("top7", req.requestUrl!!.queryParameter("order"))
        assertEquals("dance pov", req.requestUrl!!.queryParameter("search_text"))
        assertEquals("g", req.requestUrl!!.queryParameter("type"))
        assertEquals(1, tokens)
    }

    @Test fun reusesTokenAndRenewsItOnceWhenRejected() = runBlocking {
        val c = client()
        c.search(null)
        c.search(null)
        assertEquals(1, tokens)
        validToken = "t2" // server forgets t1
        c.search(null)
        assertEquals(2, tokens)
    }

    @Test fun errorsCarryTheServerMessage() = runBlocking {
        val e = runCatching { client().creator("nobody") }.exceptionOrNull()
        assertTrue(e is RedGifsException)
        assertEquals("user not found", e!!.message)
    }

    @Test fun gifsKeepsRequestedOrder() = runBlocking {
        val c = client()
        assertEquals(listOf("x", "y"), c.gifs(listOf("X", "y")).map { it.id })
        assertEquals("fresh", c.gif("Fresh")!!.id)
    }

    @Test fun followingMergesNewestFirstAndSkipsBrokenCreators() = runBlocking {
        val page = ShortsSources.following(client(), listOf("alice", "ghost", "bob")).load(1)
        assertEquals(listOf("a1", "b1", "a2"), page.items.map { (it as RedGifsShort).gif.id })
        assertTrue(page.hasMore)
        val req = seen.first { it.path!!.startsWith("/v2/users/alice") }
        assertEquals("recent", req.requestUrl!!.queryParameter("order"))
    }

    @Test fun streamsPreferHdOnlyWhenAsked() = runBlocking {
        val g = client().search(null).gifs.first()
        assertEquals(listOf("HD", "SD"), RedGifsShort(g).streams(hd = true).map { it.label })
        assertEquals(listOf("SD", "HD"), RedGifsShort(g).streams(hd = false).map { it.label })
    }

    @Test fun userAgentGoesOnRedGifsHostsOnly() {
        val sent = mutableListOf<Request>()
        val http = OkHttpClient.Builder().addInterceptor(RedGifsClient.userAgentInterceptor).addInterceptor { ch ->
            sent += ch.request(); throw java.io.IOException("stop")
        }.build()
        runCatching { http.newCall(Request.Builder().url("https://media.redgifs.com/x.mp4").header("User-Agent", "other").build()).execute() }
        runCatching { http.newCall(Request.Builder().url("https://stash.local/x").header("User-Agent", "other").build()).execute() }
        assertEquals(RedGifsClient.USER_AGENT, sent[0].header("User-Agent"))
        assertEquals("other", sent[1].header("User-Agent"))
    }

    @Test fun listsToggleCaseInsensitively() {
        assertEquals("b,a", RedGifsLists.toggle("a", "b"))
        assertEquals("a,b", RedGifsLists.toggle("a", "b", front = false))
        assertEquals("b", RedGifsLists.toggle("A,b", "a"))
        assertTrue(RedGifsLists.contains("Alice,bob", "alice"))
        assertFalse(RedGifsLists.contains("", "x"))
    }
}
