package com.ddl.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.CompletionLog
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.ScheduledAlert
import com.ddl.app.data.model.SubtaskItem
import kotlinx.coroutines.flow.Flow

@Dao
interface DdlDao {

    // Categories
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<DdlCategory>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getCategoriesOnce(): List<DdlCategory>

    @Upsert
    suspend fun upsertCategories(categories: List<DdlCategory>)

    @Upsert
    suspend fun upsertCategory(category: DdlCategory)

    @Delete
    suspend fun deleteCategory(category: DdlCategory)

    // DDL Items — IMPORTANT: ALWAYS use @Upsert / @Update on parent table, NEVER @Insert(REPLACE)
    // because subtasks & habit_checkins have ON DELETE CASCADE.
    @Query("SELECT * FROM ddl_items WHERE isDeleted = 0 AND isArchived = 0 ORDER BY isPinned DESC, dueAtMillis ASC")
    fun observeActiveItems(): Flow<List<DdlItem>>

    @Query("SELECT * FROM ddl_items WHERE isDeleted = 0 AND isArchived = 1 ORDER BY updatedAtMillis DESC")
    fun observeArchivedItems(): Flow<List<DdlItem>>

    @Query("SELECT * FROM ddl_items WHERE isDeleted = 1 ORDER BY deletedAtMillis DESC")
    fun observeTrashItems(): Flow<List<DdlItem>>

    @Query("SELECT * FROM ddl_items ORDER BY createdAtMillis DESC")
    suspend fun getAllItemsOnce(): List<DdlItem>

    @Query("SELECT * FROM ddl_items WHERE isDeleted = 0 AND isArchived = 0 ORDER BY isPinned DESC, dueAtMillis ASC")
    suspend fun getActiveItemsOnce(): List<DdlItem>

    @Query("SELECT * FROM ddl_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: String): DdlItem?

    @Upsert
    suspend fun upsertItem(item: DdlItem)

    @Upsert
    suspend fun upsertItems(items: List<DdlItem>)

    @Update
    suspend fun updateItem(item: DdlItem)

    @Query("UPDATE ddl_items SET progress = :progress, completedAtMillis = :completedAtMillis, updatedAtMillis = :now WHERE id = :id")
    suspend fun updateItemProgress(id: String, progress: Int, completedAtMillis: Long?, now: Long)

    @Query("UPDATE ddl_items SET aiRiskLevel = :riskLevel, aiRiskNote = :riskNote WHERE id = :id")
    suspend fun updateAiRisk(id: String, riskLevel: String, riskNote: String)

    @Query("UPDATE ddl_items SET isDeleted = 1, deletedAtMillis = :now, updatedAtMillis = :now WHERE id = :id")
    suspend fun softDeleteItem(id: String, now: Long)

    @Query("UPDATE ddl_items SET isDeleted = 0, deletedAtMillis = NULL, updatedAtMillis = :now WHERE id = :id")
    suspend fun restoreItem(id: String, now: Long)

    @Query("UPDATE ddl_items SET isArchived = :archived, updatedAtMillis = :now WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, now: Long)

    @Query("DELETE FROM ddl_items WHERE id = :id")
    suspend fun hardDeleteItem(id: String)

    @Query("DELETE FROM ddl_items WHERE isDeleted = 1")
    suspend fun emptyTrash()

    // Subtasks
    @Query("SELECT * FROM subtasks ORDER BY sortOrder ASC, createdAtMillis ASC")
    fun observeAllSubtasks(): Flow<List<SubtaskItem>>

    @Query("SELECT * FROM subtasks WHERE ddlId = :ddlId ORDER BY sortOrder ASC, createdAtMillis ASC")
    suspend fun getSubtasksForDdl(ddlId: String): List<SubtaskItem>

    @Query("SELECT * FROM subtasks")
    suspend fun getAllSubtasksOnce(): List<SubtaskItem>

    @Upsert
    suspend fun upsertSubtask(subtask: SubtaskItem)

    @Upsert
    suspend fun upsertSubtasks(subtasks: List<SubtaskItem>)

    @Query("DELETE FROM subtasks WHERE id = :id")
    suspend fun deleteSubtaskById(id: String)

    @Query("DELETE FROM subtasks WHERE ddlId = :ddlId")
    suspend fun deleteSubtasksForDdl(ddlId: String)

    // Habit Check-ins
    @Query("SELECT * FROM habit_checkins ORDER BY dateEpochDay DESC")
    fun observeAllHabitCheckIns(): Flow<List<HabitCheckIn>>

    @Query("SELECT * FROM habit_checkins WHERE ddlId = :ddlId ORDER BY dateEpochDay DESC")
    suspend fun getHabitCheckInsForDdl(ddlId: String): List<HabitCheckIn>

    @Query("SELECT * FROM habit_checkins")
    suspend fun getAllHabitCheckInsOnce(): List<HabitCheckIn>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertHabitCheckIn(checkIn: HabitCheckIn)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertHabitCheckIns(checkIns: List<HabitCheckIn>)

    @Query("DELETE FROM habit_checkins WHERE ddlId = :ddlId AND dateEpochDay = :epochDay")
    suspend fun deleteHabitCheckIn(ddlId: String, epochDay: Long)

    // AI Snapshots
    @Query("SELECT * FROM ai_snapshots ORDER BY createdAtMillis DESC LIMIT 30")
    fun observeAiSnapshots(): Flow<List<AiAnalysisSnapshot>>

    @Query("SELECT * FROM ai_snapshots ORDER BY createdAtMillis DESC LIMIT 1")
    suspend fun getLatestAiSnapshot(): AiAnalysisSnapshot?

    @Query("SELECT * FROM ai_snapshots ORDER BY createdAtMillis DESC LIMIT 60")
    suspend fun getAllAiSnapshotsOnce(): List<AiAnalysisSnapshot>

    @Upsert
    suspend fun upsertAiSnapshot(snapshot: AiAnalysisSnapshot)

    @Upsert
    suspend fun upsertAiSnapshots(snapshots: List<AiAnalysisSnapshot>)

    @Query("DELETE FROM ai_snapshots WHERE triggerReason = :reason")
    suspend fun deleteAiSnapshotsByReason(reason: String)

    // Scheduled Alerts
    @Query("SELECT * FROM scheduled_alerts ORDER BY triggerAtMillis ASC")
    fun observeScheduledAlerts(): Flow<List<ScheduledAlert>>

    @Query("SELECT * FROM scheduled_alerts WHERE status = 'SCHEDULED' ORDER BY triggerAtMillis ASC")
    suspend fun getPendingScheduledAlertsOnce(): List<ScheduledAlert>

    @Query("SELECT * FROM scheduled_alerts WHERE id = :id LIMIT 1")
    suspend fun getAlertById(id: String): ScheduledAlert?

    @Upsert
    suspend fun upsertAlerts(alerts: List<ScheduledAlert>)

    @Upsert
    suspend fun upsertAlert(alert: ScheduledAlert)

    @Query("UPDATE scheduled_alerts SET status = :status WHERE id = :id")
    suspend fun updateAlertStatus(id: String, status: String)

    @Query("DELETE FROM scheduled_alerts WHERE source = :source AND status = 'SCHEDULED'")
    suspend fun clearPendingAlertsBySource(source: String)

    @Query("DELETE FROM scheduled_alerts WHERE id = :id")
    suspend fun deleteAlertById(id: String)

    // Completion Logs
    @Query("SELECT * FROM completion_logs ORDER BY completedAtMillis DESC")
    fun observeCompletionLogs(): Flow<List<CompletionLog>>

    @Query("SELECT * FROM completion_logs ORDER BY completedAtMillis DESC")
    suspend fun getAllCompletionLogsOnce(): List<CompletionLog>

    @Upsert
    suspend fun upsertCompletionLog(log: CompletionLog)

    @Upsert
    suspend fun upsertCompletionLogs(logs: List<CompletionLog>)

    @Query("DELETE FROM completion_logs WHERE id = :id")
    suspend fun deleteCompletionLogById(id: String)
}
