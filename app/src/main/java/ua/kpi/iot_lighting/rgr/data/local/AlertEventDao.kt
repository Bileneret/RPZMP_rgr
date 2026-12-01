package ua.kpi.iot_lighting.rgr.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AlertEventDao {
    @Query("SELECT * FROM alert_events ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AlertEventEntity>>

    @Insert
    suspend fun insert(event: AlertEventEntity): Long

    @Query("UPDATE alert_events SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM alert_events")
    suspend fun deleteAll()
}
