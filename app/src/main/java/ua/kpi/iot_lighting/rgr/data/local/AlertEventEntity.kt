package ua.kpi.iot_lighting.rgr.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

/**
 * Подія журналу сповіщень у Room.
 *
 * Enum-значення зберігаються рядками: схема лишається читабельною
 * у SQLite й не ламається при зміні порядку констант.
 */
@Entity(tableName = "alert_events")
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sensorType: String?,
    val title: String,
    val message: String,
    val value: Float?,
    val level: String,
    val status: String,
    val source: String,
    val createdAt: Long,
)

fun AlertEventEntity.toDomain(): AlertEvent = AlertEvent(
    id = id,
    sensorType = SensorType.fromName(sensorType),
    title = title,
    message = message,
    value = value,
    level = AlertLevel.valueOf(level),
    status = AlertStatus.valueOf(status),
    source = AlertSource.valueOf(source),
    createdAt = createdAt,
)

fun AlertEvent.toEntity(): AlertEventEntity = AlertEventEntity(
    id = id,
    sensorType = sensorType?.name,
    title = title,
    message = message,
    value = value,
    level = level.name,
    status = status.name,
    source = source.name,
    createdAt = createdAt,
)
