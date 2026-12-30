package app.lifeplan.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.lifeplan.data.Reminders

/** Reads 9:05, 9.05, 905 or 0905 as a time of day. */
fun parseTime(text: String): Pair<Int, Int>? {
    val t = text.trim()
    val digits = t.all { it.isDigit() }
    val parts = t.split(':', '.', ' ').filter { it.isNotEmpty() }
    val (h, m) = when {
        parts.size == 2 -> parts[0].toIntOrNull() to parts[1].toIntOrNull()
        digits && t.length in 3..4 -> t.dropLast(2).toIntOrNull() to t.takeLast(2).toIntOrNull()
        digits && t.length in 1..2 -> t.toIntOrNull() to 0
        else -> null to null
    }
    if (h == null || m == null || h !in 0..23 || m !in 0..59) return null
    return h to m
}

fun timeWords(hour: Int, minute: Int) = "%d:%02d".format(hour, minute)

@Composable
fun RemindersSection(model: AppModel) {
    val context = LocalContext.current
    val s by model.settingsValues.collectAsState()
    var editing by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        blocked = !granted
        if (granted) model.setReminders(true)
    }
    val time = timeWords(s.hour, s.minute)

    Section("Reminders") {
        BasicText(
            "One notice at $time on days when something is due, due tomorrow or overdue.",
            style = Type.Body.copy(color = Palette.Ash),
        )
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Word(
                if (s.remindersOn) "On" else "Off",
                color = if (s.remindersOn) Palette.Yellow else Palette.Ash,
                label = if (s.remindersOn) "Switch reminders off" else "Switch reminders on",
            ) {
                // Android's permission is asked for only now, when they are switched on.
                if (s.remindersOn) model.setReminders(false)
                else if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else { blocked = false; model.setReminders(true) }
            }
            Word(time, label = "Change the time") { editing = !editing; text = time; error = null }
        }
        if (editing) {
            fun save() {
                val t = parseTime(text)
                if (t == null) error = "Enter a time such as 9:00"
                else { model.setReminderTime(t.first, t.second); editing = false }
            }
            TextInput(
                "Time", text, { text = it; error = null }, Modifier.padding(top = 8.dp),
                error = error, imeAction = ImeAction.Done, onDone = { save() }, capitalize = false,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Word("Set the time") { save() }
                Word("Keep $time", style = Type.Body, color = Palette.Ash) { editing = false }
            }
        }
        if (blocked && !s.remindersOn) BasicText(
            "Android is not letting the app show notices. You can allow them in the phone’s settings.",
            Modifier.padding(top = 8.dp), style = Type.SmallBold.copy(color = Palette.Light),
        )
    }
    Divider()
}
