package dev.encopod

import android.media.audiofx.AudioEffect
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

/** Android supplies the actual caller when a player launches the effect panel for a result. */
class PlayerPanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val caller=callingPackage
        val id=runCatching {
            if (intent.action!=AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL) return@runCatching null
            val claimed=intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            if (claimed!=null && claimed!=caller) return@runCatching null
            intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION,0).takeIf { it>0 }
        }.getOrNull()
        setEncoContent {
            val status by controlStatus()
            var notice by remember(status.audio) { mutableStateOf("") }
            Surface(color=Ice) {
                Column(Modifier.fillMaxSize().backdrop().safeDrawingPadding().wrapContentWidth().widthIn(max=650.dp)
                    .fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Player equalizer",style=MaterialTheme.typography.headlineLarge)
                    Panel {
                        when {
                            !status.audio -> Note("Connect your selected earbuds in Enco Pod, then reopen the player’s equalizer.")
                            caller==null || id==null -> Note("The player didn’t share a usable session. You can still adjust the phone EQ.")
                            else -> {
                                Label("Player session")
                                Note("Apply your saved phone curve to $caller. The link ends when the app reports closing this session or your earbuds disconnect.")
                                Action("Use with this player",true) {
                                    val context=this@PlayerPanelActivity
                                    if (ListeningSession.registerPlayer(caller,id)) {
                                        listeningPrefs.edit { putBoolean("playerEq",true); putBoolean("eq",true) }
                                        ListeningSession.manualEq(context)
                                        notice="Check the playback status below."
                                    } else notice="Couldn’t link this player. Reopen it and try again."
                                }
                                if (notice.isNotEmpty()) Note(notice)
                            }
                        }
                    }
                    Panel { PhoneEqualizer() }
                    Action("Done") { setResult(RESULT_OK);finish() }
                }
            }
        }
    }
}
