package io.github.abecedapo.tabiji.session

import com.sun.net.httpserver.HttpServer
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.FriendVote
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Report
import io.github.abecedapo.tabiji.world.SharedStep
import io.github.abecedapo.tabiji.world.Slot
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

    @Test
    fun `reads what a friend did, exactly as the database writes it`() {
        answer = """{"duo" : {"id" : "c1b9", "name" : "Ana", "card" : {"name": "Ana", "level": 3, "place": "forge", "loadout": {"health": 68}, "appearance": {"look": {"hair": "long"}, "worn": {"WEAPON": "sword.worn"}}}, "idle_seconds" : 4, "steps" : [{"seq" : 1, "step" : "boar.elder", "mine" : false}], "votes" : [{"step" : "boar.choice", "option" : "clasp"}], "calls_to" : "boar"}, "gifts" : [{"id" : "0b1f", "item" : "remedy", "count" : 2, "note" : "for the boar", "mine" : false, "taken" : false}]}"""
        val post = transport().sync(me, Report(Card("Žan"), listOf("start.boar"), mapOf("boar.choice" to "promise"), 7))
        val letter = post.letter!!
        assertEquals("forge", letter.friend.place)
        assertEquals(68, letter.friend.loadout.health)
        assertEquals("sword.worn", letter.friend.appearance.worn[Slot.WEAPON])
        assertEquals(listOf(SharedStep(1, "boar.elder", false)), letter.steps)
        assertEquals(listOf(FriendVote("boar.choice", "clasp")), letter.votes)
        assertEquals("boar", letter.callsTo)
        assertEquals(Gift("0b1f", "remedy", 2, "for the boar", mine = false, taken = false), post.gifts.single())
        val body = requests.single().third
        assertTrue(body, """"p_steps":["start.boar"],"p_votes":{"boar.choice":"promise"},"p_after":7""" in body && """"name":"Žan"""" in body)
        answer = """{"duo" : null, "gifts" : []}"""
        assertEquals(Post(null, emptyList()), transport().sync(me, Report(Card("Žan"), emptyList(), emptyMap(), 0)))
    }

    @Test
    fun `reads saves, and that there is none`() {
        answer = """{"ok" : false, "revision" : 4, "label" : "Ana, level 3"}"""
        assertEquals(PutAnswer(false, 4, "Ana, level 3"), transport().putSave(me, 2, "Ana, level 2", "{}"))
        answer = """{"revision" : 4, "label" : "Ana, level 3", "data" : null}"""
        assertEquals(CloudSave(4, "Ana, level 3", null), transport().getSave(me, 4))
        answer = "null"
        assertEquals(null, transport().getSave(me, 0))
    }

    @Test
    fun `sees what the others bring into a fight`() {
        answer = """{"playing" : false, "members" : [{"seat" : 0, "name" : "Ana", "fighter" : {"name": "Ana", "loadout": {"health": 68}}, "idle_seconds" : 0}, {"seat" : 1, "name" : "Old game", "fighter" : null, "idle_seconds" : 0}], "actions" : [], "checks" : [], "open_round" : 0, "open_round_seconds" : 0}"""
        assertEquals(listOf(68, null), transport().poll(me, "s", 0).members.map { it.fighter?.loadout?.health })
    }
}
