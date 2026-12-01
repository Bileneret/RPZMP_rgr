package ua.kpi.iot_lighting.rgr.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LightDeviceEntity::class, AlertEventEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun lightDeviceDao(): LightDeviceDao

    abstract fun alertEventDao(): AlertEventDao

    companion object {
        const val DB_NAME = "iot_lighting_rgr.db"

        fun build(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DB_NAME,
            )
                // Навчальний застосунок: схема кешу й журналу може змінюватись
                // між етапами, тому при несумісності база перестворюється.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
