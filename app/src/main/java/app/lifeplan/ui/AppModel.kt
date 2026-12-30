package app.lifeplan.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lifeplan.data.PlanStore
import app.lifeplan.data.Settings
import app.lifeplan.data.SettingsValues
import app.lifeplan.rules.Backup
import app.lifeplan.rules.Change
import app.lifeplan.rules.Edits
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Words
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.lifeplan.data.Reminders
import java.time.LocalDate

class AppModel(app: Application) : AndroidViewModel(app) {
    val store = PlanStore.get(app)
    val settings = Settings(app)

    val plan: StateFlow<Plan> = store.plan
    val loaded: StateFlow<Boolean> = store.loaded
    val lastChange: StateFlow<String?> = store.lastChange
    val settingsValues: StateFlow<SettingsValues> =
        settings.values.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsValues())

    var today by mutableStateOf(LocalDate.now())
        private set

    init {
        // Makes sure the next reminder is planned, without moving one that already is.
        viewModelScope.launch {
            val s = settings.current()
            Reminders.schedule(getApplication(), s.remindersOn, s.hour, s.minute, replace = false)
        }
    }

    fun setReminders(on: Boolean) = viewModelScope.launch {
        settings.setReminders(on)
        val s = settings.current()
        Reminders.schedule(getApplication(), on, s.hour, s.minute, replace = true)
    }

    fun setReminderTime(hour: Int, minute: Int) = viewModelScope.launch {
        settings.setTime(hour, minute)
        val s = settings.current()
        Reminders.schedule(getApplication(), s.remindersOn, hour, minute, replace = true)
    }

    fun refreshToday() {
        val now = LocalDate.now()
        if (now != today) today = now
    }

    fun now() = System.currentTimeMillis()

    fun apply(c: Change?) = store.apply(c)
    fun undo() = store.undo()

    fun tick(id: String) = apply(Edits.tick(plan.value, id, today))
    fun log(id: String, amount: Double) = apply(Edits.logProgress(plan.value, id, amount, today))

    // Restoring: the backup waits here until `Replace my plan` is pressed.
    var pendingRestore by mutableStateOf<Backup.Result.Found?>(null)
    var restoreMessage by mutableStateOf<String?>(null)

    /** Returns true when the text is a backup and the question can be asked. */
    fun prepareRestore(text: String?): Boolean {
        val r = if (text.isNullOrBlank()) Backup.Result.NotABackup else Backup.read(text, today)
        return when (r) {
            is Backup.Result.Found -> { pendingRestore = r; restoreMessage = null; true }
            Backup.Result.NotABackup -> { pendingRestore = null; restoreMessage = Backup.Result.NotABackup.Message; false }
        }
    }

    fun replacePlan() {
        val r = pendingRestore ?: return
        apply(Change(r.plan, "restored a backup"))
        pendingRestore = null
    }

    fun backupText(): String = Backup.write(plan.value, today)

    fun startOver() = apply(Change(Plan(), "deleted the whole plan"))

    /** `2 parts of life, 4 goals, 9 sub-goals and 39 tasks` */
    fun planSize(): String {
        val p = plan.value
        val parts = buildList {
            if (p.areas.isNotEmpty()) add(Words.count(p.areas.size, "part of life", "parts of life"))
            add(Words.count(p.goals.size, "goal"))
            add(Words.count(p.subs.size, "sub-goal"))
            add(Words.count(p.tasks.size, "task"))
        }
        return Words.list(parts)
    }

    fun setZoom(zoom: String, width: Float) = viewModelScope.launch { settings.setZoom(zoom, width) }
}
