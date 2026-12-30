package app.lifeplan.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "areas")
data class AreaRow(@PrimaryKey val id: String, val title: String, val hue: Int, val made: Long)

@Entity(tableName = "goals")
data class GoalRow(
    @PrimaryKey val id: String,
    val title: String,
    val area: String,
    val why: String,
    val start: String,
    val end: String,
    val made: Long,
)

@Entity(tableName = "subs")
data class SubRow(
    @PrimaryKey val id: String,
    val goal: String,
    val title: String,
    val start: String,
    val end: String,
    val weight: Int,
    val made: Long,
)

@Entity(tableName = "tasks")
data class TaskRow(
    @PrimaryKey val id: String,
    val sub: String,
    val title: String,
    val type: String,
    val done: Boolean,
    val target: Double,
    val value: Double,
    val unit: String,
    val due: String,
    val doneOn: String,
    val made: Long,
)

/** One change that can be taken back: its words and the plan as it was before, as backup JSON. */
@Entity(tableName = "changes")
data class ChangeRow(@PrimaryKey(autoGenerate = true) val seq: Long = 0, val label: String, val before: String)

@Dao
interface PlanDao {
    @Query("SELECT * FROM areas") suspend fun areas(): List<AreaRow>
    @Query("SELECT * FROM goals") suspend fun goals(): List<GoalRow>
    @Query("SELECT * FROM subs") suspend fun subs(): List<SubRow>
    @Query("SELECT * FROM tasks") suspend fun tasks(): List<TaskRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAreas(rows: List<AreaRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGoals(rows: List<GoalRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSubs(rows: List<SubRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTasks(rows: List<TaskRow>)

    @Query("DELETE FROM areas WHERE id IN (:ids)") suspend fun deleteAreas(ids: List<String>)
    @Query("DELETE FROM goals WHERE id IN (:ids)") suspend fun deleteGoals(ids: List<String>)
    @Query("DELETE FROM subs WHERE id IN (:ids)") suspend fun deleteSubs(ids: List<String>)
    @Query("DELETE FROM tasks WHERE id IN (:ids)") suspend fun deleteTasks(ids: List<String>)

    @Insert suspend fun addChange(row: ChangeRow)
    @Query("SELECT * FROM changes ORDER BY seq DESC LIMIT 1") suspend fun lastChange(): ChangeRow?
    @Query("DELETE FROM changes WHERE seq = :seq") suspend fun dropChange(seq: Long)
    @Query("DELETE FROM changes WHERE seq NOT IN (SELECT seq FROM changes ORDER BY seq DESC LIMIT :keep)")
    suspend fun trimChanges(keep: Int)
}

@Database(entities = [AreaRow::class, GoalRow::class, SubRow::class, TaskRow::class, ChangeRow::class], version = 1, exportSchema = false)
abstract class PlanDatabase : RoomDatabase() {
    abstract fun dao(): PlanDao

    companion object {
        @Volatile private var instance: PlanDatabase? = null

        fun get(context: Context): PlanDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PlanDatabase::class.java, "lifeplan.db")
                .build().also { instance = it }
        }
    }
}
