package io.github.abecedapo.tabiji

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.Memory
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.SessionTransport
import io.github.abecedapo.tabiji.session.SupabaseTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.security.SecureRandom

class TabijiApp : Application() {
    val controller: Controller by lazy {
        Controller(
            memory = PhoneMemory(this),
            transport = transport(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            // One call at a time keeps the order of choices and polls simple.
            network = Dispatchers.IO.limitedParallelism(1),
            newSeed = { SecureRandom().nextLong() },
        )
    }

    private fun transport(): SessionTransport? {
        if (BuildConfig.SUPABASE_URL.isEmpty() || BuildConfig.SUPABASE_KEY.isEmpty()) return null
        return SupabaseTransport(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY)
    }
}

private class PhoneMemory(context: Context) : Memory {
    private val store = context.getSharedPreferences("tabiji", Context.MODE_PRIVATE)

    override var name: String
        get() = store.getString("name", "").orEmpty()
        set(value) = store.edit { putString("name", value) }

    override var taught: Boolean
        get() = store.getBoolean("taught", false)
        set(value) = store.edit { putBoolean("taught", value) }

    override var identity: Identity?
        get() {
            val id = store.getString("player_id", null) ?: return null
            return Identity(id, store.getString("player_secret", null) ?: return null)
        }
        set(value) = store.edit {
            putString("player_id", value?.playerId)
            putString("player_secret", value?.secret)
        }

    override var session: SessionInfo?
        get() {
            val id = store.getString("session_id", null) ?: return null
            return SessionInfo(
                sessionId = id,
                code = store.getString("session_code", "").orEmpty(),
                seed = store.getLong("session_seed", 0),
                size = store.getInt("session_size", 2),
                seat = store.getInt("session_seat", 0),
            )
        }
        set(value) = store.edit {
            putString("session_id", value?.sessionId)
            putString("session_code", value?.code)
            putLong("session_seed", value?.seed ?: 0)
            putInt("session_size", value?.size ?: 0)
            putInt("session_seat", value?.seat ?: 0)
        }
}
