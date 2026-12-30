package app.lifeplan

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import app.lifeplan.ui.AppRoot

class MainActivity : ComponentActivity() {
    /** Set when the reminder notification opens the app, so that it shows Tasks. */
    val openTasks = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_TASKS, false) == true) openTasks.value++
        setContent { AppRoot(openTasks.value) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_TASKS, false)) openTasks.value++
    }

    companion object {
        const val EXTRA_TASKS = "open_tasks"
    }
}
