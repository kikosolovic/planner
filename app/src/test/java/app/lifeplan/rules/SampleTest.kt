package app.lifeplan.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SampleTest {
    private val sampleText = javaClass.classLoader!!.getResource("sample-backup.json")!!.readText()
    private val dec30 = LocalDate.of(2026, 12, 30)
    private val jun5 = LocalDate.of(2027, 6, 5)

    private fun sample(today: LocalDate = dec30): Plan {
        val r = Backup.read(sampleText, today)
        assertTrue(r is Backup.Result.Found)
        return (r as Backup.Result.Found).plan
    }

    private fun goalLine(plan: Plan, title: String, today: LocalDate): String {
        val g = plan.goals.first { it.title == title }
        val p = Progress(plan, today)
        return "${Progress.percent(p.goal(g.id))}, ${p.goalState(g)}"
    }

    @Test fun timelineTitle() {
        assertEquals("Nothing due this week", Summary.title(sample(), dec30))
        assertEquals("1 task overdue", Summary.title(sample(), jun5))
    }

    @Test fun lineUnderTitle() {
        assertEquals("Next: Hold position in wind, by 30 Apr", Summary.line(sample(), dec30))
        assertEquals("Start with: Hold position in wind, due 30 Apr", Summary.line(sample(), jun5))
    }

    @Test fun finishTheBachelor() {
        assertEquals("33%, Ahead: nothing is due yet", goalLine(sample(), "Finish the bachelor", dec30))
        assertEquals("33%, Behind: 56% was due by today", goalLine(sample(), "Finish the bachelor", jun5))
    }

    @Test fun saveForTheBoat() {
        assertEquals("58%, Ahead: nothing is due yet", goalLine(sample(), "Save for the boat", dec30))
        assertEquals("58%, Ahead: 50% was due by today", goalLine(sample(), "Save for the boat", jun5))
    }

    @Test fun myLife() {
        assertEquals("46%", Progress.percent(Progress(sample(), dec30).all()))
        assertEquals("46%", Progress.percent(Progress(sample(), jun5).all()))
    }

    @Test fun headingsOnTasks() {
        assertEquals(listOf("April 2027", "June 2027", "No date"), TaskList.build(sample(), dec30).open.map { it.heading })
        assertEquals(listOf("Overdue", "This week", "June", "No date"), TaskList.build(sample(), jun5).open.map { it.heading })
    }

    @Test fun missingAreaIsCreatedFromGoals() {
        val plan = sample()
        assertEquals(listOf("Study", "Money"), plan.sortedAreas().map { it.title })
        assertEquals(3L, plan.areaByTitle("Money")!!.made)
        assertEquals(1, plan.areaByTitle("Money")!!.hue)
    }

    @Test fun restoreSummary() {
        val r = Backup.read(sampleText, dec30) as Backup.Result.Found
        assertEquals(
            "This backup has 2 goals, 3 sub-goals and 8 tasks. It replaces the plan you have now.",
            r.describe(replacing = true),
        )
    }

    @Test fun savingAfterRestoreGivesTheSameItemsBack() {
        val plan = sample()
        val again = (Backup.read(Backup.write(plan, dec30), dec30) as Backup.Result.Found).plan
        assertEquals(plan.areas.sortedBy { it.id }, again.areas.sortedBy { it.id })
        assertEquals(plan.goals.sortedBy { it.id }, again.goals.sortedBy { it.id })
        assertEquals(plan.subs.sortedBy { it.id }, again.subs.sortedBy { it.id })
        assertEquals(plan.tasks.sortedBy { it.id }, again.tasks.sortedBy { it.id })
        // The items of the sample file come back with every field as written.
        val original = kotlinx.serialization.json.Json.parseToJsonElement(sampleText)
            .let { (it as kotlinx.serialization.json.JsonObject)["items"] as kotlinx.serialization.json.JsonObject }
        val written = kotlinx.serialization.json.Json.parseToJsonElement(Backup.write(plan, dec30))
            .let { (it as kotlinx.serialization.json.JsonObject)["items"] as kotlinx.serialization.json.JsonObject }
        for ((id, item) in original) assertEquals("item $id", item, written[id])
    }

    @Test fun notABackup() {
        assertEquals(Backup.Result.NotABackup, Backup.read("hello", dec30))
        assertEquals(Backup.Result.NotABackup, Backup.read("{\"items\":{\"x1\":{\"kind\":\"boat\",\"title\":\"a\"}}}", dec30))
    }

    @Test fun restoreRepairsItems() {
        val text = """{"items":{
            "g1":{"kind":"goal","title":"  A goal  ","area":"","start":"2027-05","end":"2027-01","made":1},
            "s1":{"kind":"sub","goal":"g1","title":"S","start":"bad","end":"2027-09","weight":9,"made":2},
            "s2":{"kind":"sub","goal":"gone","title":"Lost","start":"2027-01","end":"2027-02","weight":1,"made":3},
            "t1":{"kind":"task","sub":"s1","title":"T","type":"number","target":-4,"value":2,"unit":"km","due":"2027-02-30","doneOn":"","made":4},
            "t2":{"kind":"task","sub":"s2","title":"Orphan","type":"once","done":false,"due":"","doneOn":"","made":5},
            "t3":{"kind":"task","sub":"s1","title":"","type":"once","done":false,"due":"","doneOn":"","made":6}}}"""
        val plan = (Backup.read(text, dec30) as Backup.Result.Found).plan
        val g = plan.goals.single()
        assertEquals("A goal", g.title)
        assertEquals(YearMonth.of(2027, 5), g.end)
        val s = plan.subs.single()
        assertEquals(5, s.weight)
        assertEquals(YearMonth.of(2027, 5), s.start)
        val t = plan.tasks.single()
        assertEquals(1.0, t.target, 0.0)
        assertEquals(null, t.due)
    }

    @Test fun percentRounding() {
        assertEquals("1%", Progress.percent(0.001))
        assertEquals("99%", Progress.percent(0.998))
        assertEquals("100%", Progress.percent(1.0))
        assertEquals("0%", Progress.percent(0.0))
    }

    @Test fun periods() {
        assertEquals("2027", Words.period(YearMonth.of(2027, 1), YearMonth.of(2027, 12)))
        assertEquals("2027 to 2029", Words.period(YearMonth.of(2027, 1), YearMonth.of(2029, 12)))
        assertEquals("January 2027", Words.period(YearMonth.of(2027, 1), YearMonth.of(2027, 1)))
        assertEquals("January to July 2027", Words.period(YearMonth.of(2027, 1), YearMonth.of(2027, 7)))
        assertEquals("October 2029 to June 2030", Words.period(YearMonth.of(2029, 10), YearMonth.of(2030, 6)))
    }

    @Test fun datesAndNumbers() {
        assertEquals("today", Words.date(dec30, dec30))
        assertEquals("tomorrow", Words.date(dec30.plusDays(1), dec30))
        assertEquals("28 February", Words.date(LocalDate.of(2027, 2, 28), dec30))
        assertEquals("28 February 2028", Words.date(LocalDate.of(2028, 2, 28), dec30))
        assertEquals("12,000", Words.number(12000.0))
        assertEquals("€2,000", Words.amount(2000.0, "€"))
        assertEquals("12 km", Words.amount(12.0, "km"))
    }

    @Test fun newItemDates() {
        assertEquals(YearMonth.of(2027, 1), Dates.defaultStart(dec30))
        assertEquals(YearMonth.of(2027, 6), Dates.defaultStart(jun5))
        assertEquals(YearMonth.of(2027, 12), Dates.defaultGoalEnd(YearMonth.of(2027, 1)))
    }

    @Test fun goalStateLines() {
        val plan = sample()
        val later = plan.copy(goals = plan.goals + Goal("g9", "Later", "", "", YearMonth.of(2029, 1), YearMonth.of(2029, 6), 20),
            subs = plan.subs + Sub("s9", "g9", "S", YearMonth.of(2029, 1), YearMonth.of(2029, 6), 1, 21),
            tasks = plan.tasks + Task("t9", "s9", "T", TaskType.Once, made = 22))
        val p = Progress(later, dec30)
        assertEquals("Starts in January 2029", p.goalState(later.goal("g9")!!))
        val empty = plan.copy(goals = plan.goals + Goal("g8", "Empty", "", "", YearMonth.of(2027, 1), YearMonth.of(2027, 6), 30))
        assertEquals("Add tasks to start tracking", Progress(empty, dec30).goalState(empty.goal("g8")!!))
    }

    @Test fun overdueRules() {
        val t = Task("t1", "s1", "T", TaskType.Once, due = dec30, made = 1)
        assertTrue(!Dates.isOverdue(t, dec30))
        assertTrue(Dates.isOverdue(t, dec30.plusDays(1)))
    }

    @Test fun deleteAndMove() {
        val plan = sample()
        val c = Edits.deleteGoal(plan, "g1")
        assertNotNull(c)
        assertEquals(1, c!!.plan.subs.size)
        assertEquals(2, c.plan.tasks.size)
        assertTrue(!Edits.canDeleteArea(plan, plan.areaByTitle("Study")!!.id))
        val moved = Edits.moveGoalInside(plan, "g1", 1)
        assertEquals(LocalDate.of(2027, 5, 30), moved.task("t2")!!.due)
        assertEquals(LocalDate.of(2027, 2, 28), moved.task("t1")!!.due) // finished tasks stay
        val shorter = Edits.moveGoalInside(plan.copy(tasks = plan.tasks.map { if (it.id == "t2") it.copy(due = LocalDate.of(2027, 1, 31)) else it }), "g1", 1)
        assertEquals(LocalDate.of(2027, 2, 28), shorter.task("t2")!!.due)
    }

    @Test fun tickSetsDoneOn() {
        val plan = sample()
        val c = Edits.tick(plan, "t2", dec30)!!
        assertEquals(dec30, c.plan.task("t2")!!.doneOn)
        assertEquals("ticked \u201CHold position in wind\u201D", c.label)
        val back = Edits.tick(c.plan, "t2", dec30)!!
        assertEquals(null, back.plan.task("t2")!!.doneOn)
    }
}
