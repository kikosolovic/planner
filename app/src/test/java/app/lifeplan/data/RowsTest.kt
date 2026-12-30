package app.lifeplan.data

import app.lifeplan.rules.Backup
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RowsTest {
    @Test fun restoreThroughTheTablesAndSaveGivesTheSameItems() {
        val today = LocalDate.of(2026, 12, 30)
        val text = javaClass.classLoader!!.getResource("sample-backup.json")!!.readText()
        val plan = (Backup.read(text, today) as Backup.Result.Found).plan
        val stored = Rows.plan(plan.areas.map(Rows::of), plan.goals.map(Rows::of), plan.subs.map(Rows::of), plan.tasks.map(Rows::of))
        assertEquals(plan, stored)
        assertEquals(Backup.write(plan, today), Backup.write(stored, today))
    }
}
