package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class SalviaConverters {
    @TypeConverter
    fun fromTrackType(type: TrackType): String = type.name

    @TypeConverter
    fun toTrackType(value: String): TrackType = runCatching { TrackType.valueOf(value) }.getOrDefault(TrackType.MICROPHONE)
}

@Database(
    entities = [
        DubProjectEntity::class,
        AudioTrackEntity::class,
        CrashRecoveryManifestEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(SalviaConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SalviaDubDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "salviadub_studio.db",
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
        }
    }
}
