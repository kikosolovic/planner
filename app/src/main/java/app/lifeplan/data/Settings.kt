package app.lifeplan.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class SettingsValues(
    /** `All`, `Year`, `Quarter`, `Month`, or empty after pinching. */
    val zoom: String = "All",
    /** The width of one month in dp after pinching. */
    val monthWidth: Float = 0f,
    val remindersOn: Boolean = false,
    val hour: Int = 9,
    val minute: Int = 0,
    /** False until the values have been read from storage. */
    val loaded: Boolean = false,
)

class Settings(private val context: Context) {
    private val zoomKey = stringPreferencesKey("zoom")
    private val widthKey = floatPreferencesKey("month_width")
    private val onKey = booleanPreferencesKey("reminders_on")
    private val hourKey = intPreferencesKey("reminder_hour")
    private val minuteKey = intPreferencesKey("reminder_minute")

    val values: Flow<SettingsValues> = context.dataStore.data.map {
        SettingsValues(
            zoom = it[zoomKey] ?: "All",
            monthWidth = it[widthKey] ?: 0f,
            remindersOn = it[onKey] ?: false,
            hour = it[hourKey] ?: 9,
            minute = it[minuteKey] ?: 0,
            loaded = true,
        )
    }

    suspend fun current(): SettingsValues = values.first()

    suspend fun setZoom(zoom: String, monthWidth: Float) = context.dataStore.edit {
        it[zoomKey] = zoom
        it[widthKey] = monthWidth
    }

    suspend fun setReminders(on: Boolean) = context.dataStore.edit { it[onKey] = on }

    suspend fun setTime(hour: Int, minute: Int) = context.dataStore.edit {
        it[hourKey] = hour
        it[minuteKey] = minute
    }
}
