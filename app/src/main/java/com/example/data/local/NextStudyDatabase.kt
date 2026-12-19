package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DownloadedPdfEntity::class,
        OfflineNoteEntity::class,
        OfflineBookmarkEntity::class,
        OfflineAnnotationEntity::class,
        CachedResourceEntity::class,
        CachedQuestionEntity::class,
        OfflineAttemptEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class NextStudyDatabase : RoomDatabase() {
    abstract fun offlineDao(): OfflineDao

    companion object {
        @Volatile
        private var instance: NextStudyDatabase? = null

        fun getInstance(context: Context): NextStudyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NextStudyDatabase::class.java,
                    "next_study_offline.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
