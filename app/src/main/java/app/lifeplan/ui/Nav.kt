package app.lifeplan.ui

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Screens that open over the four tabs. */
@Serializable
sealed interface Route {
    @Serializable @SerialName("goal")
    data class GoalPage(val id: String, val open: String? = null) : Route

    @Serializable @SerialName("form")
    data class Form(val f: FormState) : Route

    @Serializable @SerialName("log")
    data class Log(val task: String, val amount: String = "", val tried: Boolean = false) : Route

    @Serializable @SerialName("restore")
    data object RestoreAsk : Route

    @Serializable @SerialName("licence")
    data object Licence : Route
}

@Serializable
data class NavState(val tab: Tab = Tab.Timeline, val stack: List<Route> = emptyList()) {
    val top: Route? get() = stack.lastOrNull()
    fun push(r: Route) = copy(stack = stack + r)
    fun pop() = copy(stack = stack.dropLast(1))
    fun replaceTop(r: Route) = copy(stack = stack.dropLast(1) + r)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        val saver = Saver<NavState, String>(save = { json.encodeToString(serializer(), it) }, restore = {
            runCatching { json.decodeFromString(serializer(), it) }.getOrDefault(NavState())
        })
    }
}
