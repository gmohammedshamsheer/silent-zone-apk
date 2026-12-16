package com.example.data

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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class EventType(val label: String) {
    MONITORING_STARTED("Monitoring Started"),
    MONITORING_STOPPED("Monitoring Stopped"),
    ENTRY_CONFIRMED("Room Entry Confirmed"),
    EXIT_CONFIRMED("Room Exit Confirmed"),
    SILENT_ACTIVATED("Silent/DND Activated"),
    PROFILE_RESTORED("Profile Restored"),
    SIGNAL_LOST("Signal Lost"),
    SIGNAL_TIMEOUT("Signal Loss Timeout"),
    SIGNAL_RECOVERED("Signal Recovered"),
    MANUAL_OVERRIDE("Manual Override"),
    AUTOMATION_TOGGLED("Automation Toggled"),
    SYSTEM_ALERT("System / Permission Alert")
}

@Entity(tableName = "zone_events")
data class ZoneEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val eventType: String,
    val title: String,
    val details: String,
    val filteredRssi: Int? = null
)

data class ZoneEvent(
    val id: Long,
    val timestampMs: Long,
    val type: EventType,
    val title: String,
    val details: String,
    val filteredRssi: Int?
)

@Dao
interface ZoneEventDao {
    @Query("SELECT * FROM zone_events ORDER BY timestampMs DESC LIMIT 200")
    fun observeRecentEvents(): Flow<List<ZoneEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: ZoneEventEntity)

    @Query("DELETE FROM zone_events")
    suspend fun clearAll()
}

@Database(entities = [ZoneEventEntity::class], version = 1, exportSchema = false)
abstract class SilentZoneDatabase : RoomDatabase() {
    abstract fun zoneEventDao(): ZoneEventDao

    companion object {
        @Volatile
        private var INSTANCE: SilentZoneDatabase? = null

        fun getInstance(context: Context): SilentZoneDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SilentZoneDatabase::class.java,
                    "silentzone_history.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class EventHistoryManager(private val dao: ZoneEventDao) {

    val eventsFlow: Flow<List<ZoneEvent>> = dao.observeRecentEvents().map { rows ->
        rows.map { row ->
            val parsedType = EventType.entries.firstOrNull { it.name == row.eventType }
                ?: EventType.SYSTEM_ALERT
            ZoneEvent(
                id = row.id,
                timestampMs = row.timestampMs,
                type = parsedType,
                title = row.title,
                details = row.details,
                filteredRssi = row.filteredRssi
            )
        }
    }

    suspend fun logEvent(
        type: EventType,
        title: String,
        details: String,
        filteredRssi: Int? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        dao.insertEvent(
            ZoneEventEntity(
                timestampMs = timestampMs,
                eventType = type.name,
                title = title,
                details = details,
                filteredRssi = filteredRssi
            )
        )
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }
}
