package dev.encopod

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal fun durationText(ms:Long):String {
    val min=ms/60_000
    return when {
        ms in 1..59_999 -> "<1 min"
        min>=60 -> "${min/60} h ${min%60} min"
        else -> "$min min"
    }
}

@Composable internal fun WeekSummary() {
    val prefs=LocalContext.current.listeningPrefs
    var enabled by remember { mutableStateOf(prefs.getBoolean(WEEK_ENABLED,false)) }
    var encoded by remember { mutableStateOf(prefs.getString(WEEK_DATA,null)) }
    var clear by remember { mutableStateOf(false) }
    DisposableEffect(prefs) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if (key==WEEK_DATA || key==null) encoded=prefs.getString(WEEK_DATA,null)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Panel {
        Toggle("Weekly listening time",enabled) { on ->
            prefs.edit {
                putBoolean(WEEK_ENABLED,on)
                if (!on) remove(WEEK_DATA)
            }
            enabled=on
            PlaybackSession.current?.updateOptions()
        }
        if (!enabled) {
            Note("Count active earbud media playback on this phone. Only daily totals for seven days are kept. Turning this off clears them.")
        } else {
            val today=LocalDate.now()
            val day=today.toEpochDay()
            val week=remember(encoded,day) { PlaybackWeek(encoded,day).week(day) }
            val top=week.max().coerceAtLeast(60_000L)
            Text(durationText(week.sum()),style=MaterialTheme.typography.headlineMedium)
            Note("Last 7 days  ·  Today ${durationText(week.last())}")
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                week.forEachIndexed { i,ms ->
                    val dow=today.minusDays(6L-i).dayOfWeek
                    val date=dow.getDisplayName(TextStyle.FULL,Locale.getDefault())
                    Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription="$date, ${durationText(ms)}" },
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.height(82.dp).width(16.dp).background(AccentSurface,RoundedCornerShape(16.dp)),contentAlignment=Alignment.BottomCenter) {
                            if (ms>0) Box(Modifier.fillMaxWidth().fillMaxHeight((ms.toFloat()/top).coerceIn(.035f,1f))
                                .background(if (i==6) Accent else Muted,RoundedCornerShape(16.dp)))
                        }
                        Text(dow.getDisplayName(TextStyle.NARROW,Locale.getDefault()),style=MaterialTheme.typography.labelMedium,
                            modifier=Modifier.padding(top=4.dp))
                    }
                }
            }
            Note("Estimated time updates about every 30 seconds. Calls and background sounds are excluded.")
            TextButton(onClick={clear=true},enabled=week.sum()>0) { Text("Clear listening time") }
        }
    }
    if (clear) AlertDialog(onDismissRequest={clear=false},title={Text("Clear listening time?")},
        text={Note("This deletes all seven daily totals from this phone.")},
        confirmButton={TextButton({
            PlaybackSession.current?.clearWeek()
            prefs.edit { remove(WEEK_DATA) }
            clear=false
        }) { Text("Clear") }},
        dismissButton={TextButton({clear=false}) { Text("Cancel") }})
}
