package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.Post
import io.github.abecedapo.tabiji.session.SessionException
import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Help
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Parcel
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
        data class Heard(val report: Report, val post: Post, val delivered: List<String>, /** Gifts for somebody who is no friend any more. */ val refused: List<String>, /** What another device learned in the meantime. */ val study: Study?) : Talk

        /** Another device played on, and this one did not. */
        data class Newer(val hero: Hero) : Talk

        /** Both played on. */
        data class Diverged(val conflict: Conflict) : Talk
    }

    private var uploadedAt = 0L
    private var looked = false
    private var studiedAt = 0L
    private var lookedAtStudy = false

    /** Another device may have played on in the meantime, so the next talk looks again. */
    fun lookAgain() { looked = false; lookedAtStudy = false }

    /** [card] is what the friend may see of this player. */
    fun talk(hero: Hero, known: List<Gift>, helps: List<Help>, card: Card, study: Study): Talk = try {
        val identity = memory.identity ?: server.register(hero.name).also { memory.identity = it }
        val news = if (looked) null else look(identity, hero)
        looked = true
        news ?: run {
            val refused = mutableListOf<String>()
            val delivered = hero.outbox.filter { deliver(identity, it, refused) }.map { it.id }
            known.filter { !it.mine && !it.taken && "gift.${it.id}" in hero.claimed }.forEach { server.takeGift(identity, it.id) }
            helps.filter { it.mine && !it.solved && "help.${it.id}" in hero.claimed }.forEach { server.solveHelp(identity, it.id) }
            val report = world.report(hero, card)
            val post = server.sync(identity, report)
            if (clock() - uploadedAt > UPLOAD_PAUSE_MS) store(identity, hero)?.let { return it }
            Talk.Heard(report, post, delivered, refused, join(identity, study))
        }
    } catch (_: IOException) {
        Talk.Offline
    } catch (_: SessionException) {
        Talk.Offline
    }

    /** A gift for the companion that the server refuses stays in the outbox and returns to the bag with the end of travelling together. One for a friend returns at once. */
    private fun deliver(identity: Identity, parcel: Parcel, refused: MutableList<String>): Boolean = try {
        if (parcel.to == null) server.sendGift(identity, parcel) else server.giveTo(identity, parcel)
        true
    } catch (e: SessionException) {
        if (parcel.to != null && e.reason != SessionException.Reason.TOO_MANY) refused += parcel.id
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
    fun upload(hero: Hero?, study: Study) {
        val identity = memory.identity ?: return
        if (hero != null) store(identity, hero)
        keep(identity, study)
    }

    // ---- What was learned. It never needs a decision, because two devices can simply join their work.

    private var studyMark: StudyMark
        get() = memory.read(Memory.STUDY_CLOUD)?.let { runCatching { Json.decodeFromString(StudyMark.serializer(), it) }.getOrNull() } ?: StudyMark()
        set(value) = memory.write(Memory.STUDY_CLOUD, Json.encodeToString(StudyMark.serializer(), value))

    /** An interrupted lesson stays on its device. */
    private fun plain(study: Study) = Study.write(study.copy(running = null))

    /** The study joined with the cloud, or null if there was nothing new. */
    private fun join(identity: Identity, study: Study): Study? {
        val news = if (lookedAtStudy) null else fetch(identity)
        lookedAtStudy = true
        val joined = news?.let { Study.merge(study, it) }
        val again = if (clock() - studiedAt > STUDY_PAUSE_MS) keep(identity, joined ?: study) else null
        return again ?: joined
    }

    private fun fetch(identity: Identity): Study? {
        val cloud = server.getStudy(identity, studyMark.revision) ?: return null
        val other = cloud.data?.let(Study::read) ?: return null
        studyMark = StudyMark(cloud.revision, cloud.data.hashCode())
        return other
    }

    /** Stores the study. If another device was faster, the answer is the work of both. */
    private fun keep(identity: Identity, study: Study): Study? {
        var now = study
        repeat(3) {
            val data = plain(now)
            if (data.hashCode() == studyMark.hash) return now.takeIf { it != study }
            val answer = server.putStudy(identity, studyMark.revision, data)
            studiedAt = clock()
            if (answer.stored) {
                studyMark = StudyMark(answer.revision, data.hashCode())
                return now.takeIf { it != study }
            }
            studyMark = studyMark.copy(revision = 0)
            now = Study.merge(now, fetch(identity) ?: return null)
        }
        return now.takeIf { it != study }
    }

    private fun label(hero: Hero) = "${hero.name}, level ${hero.level}, ${hero.doneSteps.count { it in world.content.steps }} quest steps, ${world.content.place(hero.place).name}"

    private companion object {
        const val UPLOAD_PAUSE_MS = 20_000L
        const val STUDY_PAUSE_MS = 30_000L
        const val KEPT = 12
    }
}
