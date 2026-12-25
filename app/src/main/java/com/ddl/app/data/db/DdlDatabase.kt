package com.ddl.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.CompletionLog
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.ScheduledAlert
import com.ddl.app.data.model.SubtaskItem

@Database(
    entities = [
        DdlCategory::class,
        DdlItem::class,
        SubtaskItem::class,
        HabitCheckIn::class,
        AiAnalysisSnapshot::class,
        ScheduledAlert::class,
        CompletionLog::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DdlDatabase : RoomDatabase() {
    abstract fun ddlDao(): DdlDao

    companion object {
        @Volatile
        private var INSTANCE: DdlDatabase? = null

        fun getInstance(context: Context): DdlDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DdlDatabase::class.java,
                    "ddl_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
