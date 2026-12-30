package app.lifeplan

import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs gestures that adb can't make, for checking the timeline and the map by eye.
 * Steps come in the `steps` argument, separated by commas:
 * `pinchOut:<percent>`, `pinchIn:<percent>`, `drag:<dx>:<dy>`, `tap:<x>:<y>`, `wait:<ms>`, `shot:<name>`, `tab:<word>`.
 * Screenshots go to the app's external files folder.
 */
@RunWith(AndroidJUnit4::class)
class GestureCheck {
    @Test
    fun run() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val device = UiDevice.getInstance(inst)
        val context = inst.targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        device.wait(Until.hasObject(By.desc("Timeline")), 10_000)
        Thread.sleep(1500)
        val dir = context.getExternalFilesDir(null)!!
        val w = device.displayWidth
        val h = device.displayHeight
        val area = args.getString("area", "timeline")
        for (step in (args.getString("steps") ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }) {
            val p = step.split(":")
            val target = (if (area == "map") device.findObject(By.descStartsWith("Map of the plan")) else device.findObject(By.descStartsWith("Timeline.")))
            when (p[0]) {
                "tab" -> device.findObject(By.desc(p[1]))?.click()
                "pinchOut" -> target?.pinchOpen(p[1].toFloat() / 100f, 600)
                "pinchIn" -> target?.pinchClose(p[1].toFloat() / 100f, 600)
                "drag" -> {
                    val cx = w / 2; val cy = h / 2
                    device.swipe(arrayOf(Point(cx, cy), Point(cx + p[1].toInt() / 2, cy + p[2].toInt() / 2), Point(cx + p[1].toInt(), cy + p[2].toInt())), 30)
                }
                "tap" -> device.click(p[1].toInt(), p[2].toInt())
                "wait" -> Thread.sleep(p[1].toLong())
                "shot" -> { Thread.sleep(700); device.takeScreenshot(File(dir, p[1] + ".png")) }
            }
            Thread.sleep(400)
        }
    }
}
