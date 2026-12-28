package io.github.abecedapo.tabiji

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.abecedapo.tabiji.anki.AnkiDroid
import io.github.abecedapo.tabiji.art.ArtLibrary
import io.github.abecedapo.tabiji.ui.TabijiScreens
import io.github.abecedapo.tabiji.ui.TabijiTheme

class MainActivity : ComponentActivity() {
    private val controller get() = (application as TabijiApp).controller

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val art = ArtLibrary.load(this)
        val anki = AnkiDroid(this)
        setContent {
            val state by controller.state.collectAsState()
            TabijiTheme { TabijiScreens(state, controller, art, anki, BuildConfig.VERSION_NAME, ::share) }
        }
    }

    override fun onStart() {
        super.onStart()
        controller.setVisible(true)
    }

    override fun onStop() {
        controller.setVisible(false)
        super.onStop()
    }

    private fun share(code: String) {
        val text = "Join my fight in Tabiji. Open the game, tap Join with a code and enter $code"
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
    }
}
