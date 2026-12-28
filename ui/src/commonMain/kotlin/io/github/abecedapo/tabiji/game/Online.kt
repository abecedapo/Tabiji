package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.Post
import io.github.abecedapo.tabiji.session.SessionException
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Report
import io.github.abecedapo.tabiji.world.Saves
import io.github.abecedapo.tabiji.world.World
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Talks to the server about the friend, gifts and the save. Runs on the network thread, never
 * changes the hero itself, and may be interrupted anywhere: every request can be repeated.
 */
internal class Online(
    private val memory: Memory,
    private val server: GameServer,
    private val world: World,
    private val clock: () -> Long,
) {
    sealed interface Talk {
        data object Offline : Talk
        data class Heard(val report: Report, val post: Post, val delivered: List<String>) : Talk

        /** Another device played on, and this one did not. */
        data class Newer(val hero: Hero) : Talk

        /** Both played on. */
        data class Diverged(val conflict: Conflict) : Talk
    }

    private var uploadedAt = 0L
    private var looked = false

    /** Another device may have played on in the meantime, so the next talk looks again. */
    fun lookAgain() { looked = false }

    fun talk(hero: Hero, known: List<Gift>): Talk = try {
        val identity = memory.identity ?: server.register(hero.name).also { memory.identity = it }
        val news = if (looked) null else look(identity, hero)
        looked = true
        news ?: run {
            val delivered = hero.outbox.mapNotNull { parcel -> parcel.id.takeIf { deliver(identity, hero, it) } }
            known.filter { !it.mine && !it.taken && "gift.${it.id}" in hero.claimed }.forEach { server.takeGift(identity, it.id) }
            val report = world.report(hero)
            val post = server.sync(identity, report)
            if (clock() - uploadedAt > UPLOAD_PAUSE_MS) store(identity, hero)?.let { return it }
            Talk.Heard(report, post, delivered)
        }
    } catch (_: IOException) {
        Talk.Offline
    } catch (_: SessionException) {
        Talk.Offline
    }

    /** A gift that the server refuses stays in the outbox and returns to the bag with the end of the friendship. */
    private fun deliver(identity: Identity, hero: Hero, id: String): Boolean = try {
        server.sendGift(identity, hero.outbox.first { it.id == id })
        true
    } catch (e: SessionException) {
        false
    }

    private var mark: CloudMark
        get() = memory.read(Memory.CLOUD)?.let { runCatching { Json.decodeFromString(CloudMark.serializer(), it) }.getOrNull() } ?: CloudMark()
        set(value) = memory.write(Memory.CLOUD, Json.encodeToString(CloudMark.serializer(), value))

    /** The first look after a start: has another device played on? */
    private fun look(identity: Identity, hero: Hero): Talk? {
        val here = mark
        val cloud = server.getSave(identity, here.revision) ?: return null
        val data = cloud.data ?: return null
        if (data.hashCode() == Saves.write(hero).hashCode() || data.hashCode() in here.pending) {
            mark = CloudMark(cloud.revision, data.hashCode())
            return null
        }
        val changed = Saves.write(hero).hashCode() != here.hash
        val other = Saves.read(data)
        if (changed || other == null) return Talk.Diverged(Conflict(label(hero), cloud.label, cloud.revision))
        mark = CloudMark(cloud.revision, data.hashCode())
        return Talk.Newer(other)
    }

    private fun store(identity: Identity, hero: Hero): Talk? {
        val data = Saves.write(hero)
        if (data.hashCode() == mark.hash) return null
        // Twice, because the first answer may only show that an earlier one of ours got lost.
        repeat(2) {
            val here = mark
            mark = here.copy(pending = (here.pending + data.hashCode()).distinct().takeLast(KEPT))
            val answer = server.putSave(identity, here.revision, label(hero), data)
            uploadedAt = clock()
            if (answer.stored) {
                mark = CloudMark(answer.revision, data.hashCode())
                return null
            }
            val there = server.getSave(identity, 0)
            val hash = there?.data.hashCode()
            if (there == null || hash !in here.pending) {
                mark = here
                return Talk.Diverged(Conflict(label(hero), answer.label, answer.revision))
            }
            mark = CloudMark(there.revision, hash)
        }
        return null
    }

    /** Stores the save now, for example because the app goes to the background. */
    fun upload(hero: Hero?) {
        val identity = memory.identity ?: return
        if (hero != null) store(identity, hero)
    }

    private fun label(hero: Hero) = "${hero.name}, level ${hero.level}, ${hero.doneSteps.count { it in world.content.steps }} quest steps, ${world.content.place(hero.place).name}"

    private companion object {
        const val UPLOAD_PAUSE_MS = 20_000L
        const val KEPT = 12
    }
}
