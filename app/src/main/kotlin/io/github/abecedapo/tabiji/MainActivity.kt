package io.github.abecedapo.tabiji

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.abecedapo.tabiji.anki.AnkiDroid
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.ui.Invitation
import io.github.abecedapo.tabiji.ui.Platform
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme

val GameFont = FontFamily(
    Font(R.font.mplus_rounded_medium, FontWeight.Medium),
    Font(R.font.mplus_rounded_extrabold, FontWeight.ExtraBold),
)

class MainActivity : ComponentActivity() {
    private val controller get() = (application as TabijiApp).controller

    private var ankiAnswered: () -> Unit = {}
    private val askAnki = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ankiAnswered() }

    private val phone = object : Platform {
        override val version = BuildConfig.VERSION_NAME
        override val anki by lazy { AnkiDroid(this@MainActivity) }
        override val voice get() = (application as TabijiApp).voice
        override val sounds get() = (application as TabijiApp).sounds
        override val shareLabel = "Send the code"

        override fun requestAnki(onAnswer: () -> Unit) {
            ankiAnswered = onAnswer
            askAnki.launch(AnkiDroid.PERMISSION)
        }

        override fun share(code: String, what: Invitation) {
            val text = when (what) {
                Invitation.FIGHT -> "Fight with me in Tabiji. Open Hero, Settings, Practise with a code, and enter $code"
                Invitation.TRAVEL -> "Travel with me in Tabiji. Create your character, open Hero, Settings, Friends, Travel together, and enter $code"
                Invitation.ID -> "My ID in Tabiji is $code. Open Hero, Settings, Friends, Find somebody, and enter it."
            }
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            startActivity(Intent.createChooser(send, null))
        }

        @Composable
        override fun Back(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val art = ArtLibrary.parse(assets.open("art.json").use { it.readBytes().decodeToString() })
        setContent {
            val state by controller.state.collectAsState()
            TabijiTheme(GameFont) { TabijiScreens(state, controller, art, phone) }
        }
    }

    override fun onStart() {
        super.onStart()
        controller.setVisible(true)
        // Somebody may come back from the settings with a new voice.
        (application as TabijiApp).voice.look()
    }

    override fun onStop() {
        controller.setVisible(false)
        super.onStop()
    }
}
