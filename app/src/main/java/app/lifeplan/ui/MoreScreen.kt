package app.lifeplan.ui

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lifeplan.rules.Backup

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoreScreen(
    model: AppModel,
    lastChange: String?,
    planEmpty: Boolean,
    reminders: @Composable () -> Unit,
    onRestoreAsk: () -> Unit,
    onLicence: () -> Unit,
) {
    val context = LocalContext.current
    var restoring by rememberSaveable { mutableStateOf(false) }
    var askStartOver by rememberSaveable { mutableStateOf(false) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(model.backupText().toByteArray(Charsets.UTF_8)) }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            if (model.prepareRestore(text)) { restoring = false; onRestoreAsk() }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("More")
        Column(Modifier.padding(horizontal = Edge)) {
            if (lastChange != null) {
                Section("Take back a change") {
                    BasicText("Last change: $lastChange.", style = Type.Body.copy(color = Palette.Ash))
                    Word("Undo it", Modifier.padding(top = 4.dp)) { model.undo() }
                }
                Divider()
            }
            reminders()
            Section("Back up and restore") {
                BasicText("The file also works in the web version.", style = Type.Body.copy(color = Palette.Ash))
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    Word("Save backup file") { save.launch(Backup.fileName(model.today)) }
                    Word("Restore") { restoring = !restoring; model.restoreMessage = null }
                }
                if (restoring) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        Word("Choose a file", style = Type.Body, color = Palette.Ash) {
                            open.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                        }
                        Word("Paste from the clipboard", style = Type.Body, color = Palette.Ash) {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = clip.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (model.prepareRestore(text)) { restoring = false; onRestoreAsk() }
                        }
                    }
                }
                model.restoreMessage?.let { BasicText(it, Modifier.padding(top = 8.dp), style = Type.SmallBold.copy(color = Palette.Light)) }
            }
            Divider()
            Section("Start over") {
                if (!askStartOver) {
                    Word("Delete the whole plan") { askStartOver = true }
                } else {
                    BasicText(
                        if (planEmpty) "The plan is already empty." else "This deletes ${model.planSize()}.",
                        style = Type.Body.copy(color = Palette.Ash),
                    )
                    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                        if (!planEmpty) Word("Delete it all") { model.startOver(); askStartOver = false }
                        Word("Keep it", style = Type.Body, color = Palette.Ash) { askStartOver = false }
                    }
                }
            }
            Divider()
            Spacer(Modifier.height(16.dp))
            Word("Font licence", style = Type.Body, color = Palette.Ash) { onLicence() }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 24.dp, bottom = 16.dp)) {
        BasicText(title, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Type.Heading)
        content()
    }
}
