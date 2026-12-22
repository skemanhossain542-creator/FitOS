package com.fitos.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "workout_logs", indices = [androidx.room.Index(value = ["date"]), androidx.room.Index(value = ["exercise"])])
data class WorkoutLog(
    @androidx.room.PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val workout: String,
    val exercise: String,
    val setsCompleted: Int,
    val repsPerSet: Int,
    val durationSeconds: Int
)

@Entity(tableName = "body_logs", indices = [androidx.room.Index(value = ["date"])])
data class BodyLog(
    @androidx.room.PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val weightKg: Double,
    val waistCm: Double?
)

@Entity(tableName = "step_logs")
data class StepLog(
    @androidx.room.PrimaryKey val date: String,
    val steps: Int
)

@Dao
interface FitDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addWorkout(log: WorkoutLog)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBodyLog(log: BodyLog)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSteps(log: StepLog)

    @Transaction
    suspend fun addSteps(date: String, delta: Int) {
        val current = stepsFor(date)?.steps ?: 0
        saveSteps(StepLog(date, current + delta))
    }

    @Query("SELECT * FROM workout_logs ORDER BY id DESC LIMIT 100")
    fun workouts(): Flow<List<WorkoutLog>>

    @Query("SELECT * FROM body_logs ORDER BY id DESC LIMIT 100")
    fun bodyLogs(): Flow<List<BodyLog>>

    @Query("SELECT * FROM step_logs WHERE date = :date LIMIT 1")
    suspend fun stepsFor(date: String): StepLog?

    @Query("SELECT * FROM step_logs ORDER BY date DESC LIMIT 14")
    fun recentSteps(): Flow<List<StepLog>>

    @Query("SELECT COUNT(*) FROM workout_logs")
    fun workoutCount(): Flow<Int>
}

@Database(entities = [WorkoutLog::class, BodyLog::class, StepLog::class], version = 2, exportSchema = false)
abstract class FitDatabase : RoomDatabase() {
    abstract fun dao(): FitDao

    companion object {
        @Volatile private var INSTANCE: FitDatabase? = null
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_logs_date ON workout_logs(date)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_logs_exercise ON workout_logs(exercise)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_body_logs_date ON body_logs(date)")
            }
        }
        fun get(context: Context): FitDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, FitDatabase::class.java, "fitos.db")
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration()
                .build().also { INSTANCE = it }
        }
    }
}
