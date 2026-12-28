package io.github.abecedapo.tabiji.session

import com.sun.net.httpserver.HttpServer
import io.github.abecedapo.tabiji.rules.Choice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress

/** The answers are copied from the real database functions, see backend/supabase/tests. */
class SupabaseTransportTest {
    private lateinit var server: HttpServer
    private val requests = mutableListOf<Triple<String, String?, String>>()
    private var status = 200
    private var answer = ""
    private val me = Identity("11111111-2222-3333-4444-555555555555", "abc")

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().decodeToString()
            requests += Triple(exchange.requestURI.path, exchange.requestHeaders.getFirst("apikey"), body)
            val bytes = answer.toByteArray()
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun transport() = SupabaseTransport("http://127.0.0.1:${server.address.port}", "sb_publishable_test")

    @Test
    fun `reads a snapshot exactly as the database writes it`() {
        answer = """{"playing" : true, "members" : [{"seat" : 0, "name" : "Ana", "idle_seconds" : 0}, {"seat" : 1, "name" : "Traveller", "idle_seconds" : 0}], "actions" : [{"seq" : 4, "round" : 2, "seat" : 1, "choice" : "GUARD", "automatic" : true}], "checks" : [{"round" : 1, "seat" : 0, "checksum" : "ffffffffffffffff"}], "open_round" : 2, "open_round_seconds" : 31}"""
        val snapshot = transport().poll(me, "s1", 3)
        assertEquals(listOf(ActionRow(4, 2, 1, Choice.GUARD, true)), snapshot.actions)
        assertEquals(31, snapshot.openRoundSeconds)
        val (path, key, body) = requests.single()
        assertEquals("/rest/v1/rpc/coop_poll", path)
        assertEquals("sb_publishable_test", key)
        assertEquals("""{"p_player":"${me.playerId}","p_secret":"abc","p_session":"s1","p_after":3}""", body)
    }

    @Test
    fun `keeps every digit of the seed`() {
        answer = """{"session_id" : "s1", "code" : "K7RWQ2", "seed" : "-9223372036854775807", "size" : 2, "seat" : 0}"""
        assertEquals(-9223372036854775807L, transport().create(me, 1, 2).seed)
    }

    @Test
    fun `an empty answer to a choice is fine`() {
        status = 204
        transport().act(me, "s1", 1, Choice.ATTACK)
        assertTrue(requests.single().third.contains(""""p_choice":"ATTACK""""))
    }

    @Test
    fun `a refusal is final, a server fault is worth another try`() {
        status = 400
        answer = """{"code":"P0001","details":null,"hint":null,"message":"code_not_found"}"""
        val refusal = assertThrows(SessionException::class.java) { transport().join(me, "NOPE22", 1) }
        assertEquals(SessionException.Reason.CODE_NOT_FOUND, refusal.reason)
        status = 503
        answer = "busy"
        assertThrows(IOException::class.java) { transport().join(me, "NOPE22", 1) }
        status = 200
        answer = "<html>a hotel login page</html>"
        assertThrows(IOException::class.java) { transport().poll(me, "s1", 0) }
    }
}
