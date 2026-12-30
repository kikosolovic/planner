package app.lifeplan.data

import android.content.Context
import androidx.room.withTransaction
import app.lifeplan.rules.Backup
import app.lifeplan.rules.Change
import app.lifeplan.rules.Plan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Keeps the plan in memory for the screens and writes every change to Room,
 * together with the plan as it was, so that the last 50 changes can be taken back.
 */
class PlanStore private constructor(context: Context) {
    private val db = PlanDatabase.get(context)
    private val dao = db.dao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    private val _plan = MutableStateFlow(Plan())
    val plan: StateFlow<Plan> = _plan

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    private val _lastChange = MutableStateFlow<String?>(null)
    val lastChange: StateFlow<String?> = _lastChange

    init {
        scope.launch {
            lock.withLock {
                _plan.value = readPlan()
                _lastChange.value = dao.lastChange()?.label
                _loaded.value = true
            }
        }
    }

    suspend fun readPlan(): Plan = Rows.plan(dao.areas(), dao.goals(), dao.subs(), dao.tasks())

    /** Applies a change now and stores it, with what it replaced. */
    fun apply(change: Change?) {
        change ?: return
        val before = _plan.value
        _plan.value = change.plan
        _lastChange.value = change.label
        scope.launch {
            lock.withLock {
                db.withTransaction {
                    writeDiff(before, change.plan)
                    dao.addChange(ChangeRow(label = change.label, before = Backup.write(before, LocalDate.now())))
                    dao.trimChanges(KeepChanges)
                }
            }
        }
    }

    /** Takes back the latest change. */
    fun undo() {
        scope.launch {
            lock.withLock {
                val row = dao.lastChange() ?: return@withLock
                val before = when (val r = Backup.read(row.before, LocalDate.now())) {
                    is Backup.Result.Found -> r.plan
                    Backup.Result.NotABackup -> Plan()
                }
                val now = _plan.value
                db.withTransaction {
                    writeDiff(now, before)
                    dao.dropChange(row.seq)
                }
                _plan.value = before
                _lastChange.value = dao.lastChange()?.label
            }
        }
    }

    private suspend fun writeDiff(old: Plan, new: Plan) {
        fun <T> changed(a: List<T>, b: List<T>, id: (T) -> String): Pair<List<T>, List<String>> {
            val oldById = a.associateBy(id)
            val newIds = b.map(id).toSet()
            return b.filter { oldById[id(it)] != it } to a.map(id).filter { it !in newIds }
        }
        changed(old.areas, new.areas) { it.id }.let { (put, del) ->
            if (put.isNotEmpty()) dao.putAreas(put.map(Rows::of)); if (del.isNotEmpty()) dao.deleteAreas(del)
        }
        changed(old.goals, new.goals) { it.id }.let { (put, del) ->
            if (put.isNotEmpty()) dao.putGoals(put.map(Rows::of)); if (del.isNotEmpty()) dao.deleteGoals(del)
        }
        changed(old.subs, new.subs) { it.id }.let { (put, del) ->
            if (put.isNotEmpty()) dao.putSubs(put.map(Rows::of)); if (del.isNotEmpty()) dao.deleteSubs(del)
        }
        changed(old.tasks, new.tasks) { it.id }.let { (put, del) ->
            if (put.isNotEmpty()) dao.putTasks(put.map(Rows::of)); if (del.isNotEmpty()) dao.deleteTasks(del)
        }
    }

    companion object {
        const val KeepChanges = 50

        @Volatile private var instance: PlanStore? = null

        fun get(context: Context): PlanStore = instance ?: synchronized(this) {
            instance ?: PlanStore(context.applicationContext).also { instance = it }
        }
    }
}
