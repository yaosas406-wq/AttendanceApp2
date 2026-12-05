package com.attendance.app

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity
data class Employee(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val pin: String,
    val startMin: Int = 480,   // 08:00
    val endMin: Int = 960,     // 16:00
    val graceMin: Int = 10,
    val active: Boolean = true,
    /** 0 = المخزن، 1 = الفرع الأول، 2 = الفرع الثاني */
    @ColumnInfo(defaultValue = "0") val place: Int = 0,
    /** مدير مكان العمل: يستطيع تسجيل خروج موظفيه مع السبب */
    @ColumnInfo(defaultValue = "0") val isManager: Boolean = false
)

/** type: IN / OUT / ABSENT */
@Entity
data class Punch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employeeId: Long,
    val time: Long,
    val type: String,
    val lateMin: Int = 0,
    val earlyMin: Int = 0,
    val selfie: String? = null,
    val day: String,
    /** سبب الخروج (بواسطة المدير) أو عذر الغياب */
    val reason: String? = null,
    /** اسم المدير الذي سجل الخروج */
    val byManager: String? = null
)

@Dao
interface AttDao {
    @Upsert suspend fun saveEmployee(e: Employee)
    @Query("UPDATE Employee SET active = 0 WHERE id = :id") suspend fun deactivate(id: Long)
    @Query("SELECT * FROM Employee WHERE active = 1 ORDER BY name") fun employees(): Flow<List<Employee>>
    @Query("SELECT * FROM Employee WHERE active = 1") suspend fun employeesNow(): List<Employee>
    @Insert suspend fun addPunch(p: Punch)
    @Query("SELECT * FROM Punch WHERE day = :day") fun punchesOfDay(day: String): Flow<List<Punch>>
    @Query("SELECT * FROM Punch WHERE employeeId = :id AND day = :day ORDER BY time")
    suspend fun punchesFor(id: Long, day: String): List<Punch>
    @Query("SELECT * FROM Punch WHERE day = :day ORDER BY time") suspend fun punchesOfDayNow(day: String): List<Punch>
    @Query("UPDATE Punch SET reason = :r WHERE id = :id") suspend fun setReason(id: Long, r: String)
    @Query("SELECT * FROM Punch WHERE day LIKE :month || '%' ORDER BY day, time")
    suspend fun punchesOfMonth(month: String): List<Punch>
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Employee ADD COLUMN place INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Employee ADD COLUMN isManager INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Punch ADD COLUMN reason TEXT")
        db.execSQL("ALTER TABLE Punch ADD COLUMN byManager TEXT")
    }
}

@Database(entities = [Employee::class, Punch::class], version = 3, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): AttDao
    companion object {
        @Volatile private var inst: Db? = null
        fun get(c: Context): Db = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "attendance.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { inst = it }
        }
    }
}
