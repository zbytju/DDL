package com.ddl.app.domain

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.CompletionLog
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.SubtaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

@Serializable
data class DdlBackupBundle(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long,
    val categories: List<DdlCategory>,
    val items: List<DdlItem>,
    val subtasks: List<SubtaskItem>,
    val habitCheckIns: List<HabitCheckIn>,
    val completionLogs: List<CompletionLog>,
    val aiSnapshots: List<AiAnalysisSnapshot> = emptyList()
)

object BackupAndSyncEngine {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val icsUtcFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        .withZone(ZoneOffset.UTC)

    private val webDavClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    fun encodeBackupJson(bundle: DdlBackupBundle): String = json.encodeToString(bundle)

    fun decodeBackupJson(raw: String): DdlBackupBundle = json.decodeFromString(raw)

    fun exportToIcs(items: List<DdlItem>): String {
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//DDL//Deadline Manager//CN")
        sb.appendLine("CALSCALE:GREGORIAN")
        items.filter { !it.isDeleted }.forEach { item ->
            val dtStart = icsUtcFormatter.format(Instant.ofEpochMilli(item.dueAtMillis))
            val dtEnd = icsUtcFormatter.format(Instant.ofEpochMilli(item.dueAtMillis + 30 * 60_000L))
            val dtStamp = icsUtcFormatter.format(Instant.ofEpochMilli(item.updatedAtMillis))
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${item.id}@ddl.app")
            sb.appendLine("DTSTAMP:$dtStamp")
            sb.appendLine("DTSTART:$dtStart")
            sb.appendLine("DTEND:$dtEnd")
            sb.appendLine("SUMMARY:${escapeIcs(item.title)}")
            val desc = buildString {
                append("进度: ${item.progress}% | 重要度: ${item.importance}/5")
                if (item.notes.isNotBlank()) append("\\n${escapeIcs(item.notes)}")
            }
            sb.appendLine("DESCRIPTION:$desc")
            sb.appendLine("END:VEVENT")
        }
        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    fun importFromIcs(rawIcs: String, nowMillis: Long = System.currentTimeMillis()): List<DdlItem> {
        val unfolded = rawIcs.replace("\r\n ", "").replace("\r\n\t", "").replace("\n ", "")
        val lines = unfolded.lines()
        val result = mutableListOf<DdlItem>()
        var inEvent = false
        var summary = ""
        var description = ""
        var dtStartRaw = ""
        var uid = ""

        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    summary = ""
                    description = ""
                    dtStartRaw = ""
                    uid = ""
                }
                line.equals("END:VEVENT", ignoreCase = true) -> {
                    if (inEvent && summary.isNotBlank()) {
                        val dueMillis = parseIcsDateMillis(dtStartRaw) ?: (nowMillis + 24 * 3_600_000L)
                        result += DdlItem(
                            id = if (uid.isNotBlank()) "ics_${uid.hashCode()}" else UUID.randomUUID().toString(),
                            title = unescapeIcs(summary),
                            notes = unescapeIcs(description),
                            categoryId = "other",
                            mode = DdlMode.DEADLINE.name,
                            startAtMillis = minOf(nowMillis, dueMillis - 3_600_000L),
                            dueAtMillis = dueMillis,
                            createdAtMillis = nowMillis,
                            updatedAtMillis = nowMillis
                        )
                    }
                    inEvent = false
                }
                inEvent -> {
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val key = line.substring(0, idx).substringBefore(';').uppercase()
                        val value = line.substring(idx + 1).trim()
                        when (key) {
                            "SUMMARY" -> summary = value
                            "DESCRIPTION" -> description = value
                            "DTSTART" -> dtStartRaw = value
                            "DUE" -> if (dtStartRaw.isBlank()) dtStartRaw = value
                            "UID" -> uid = value
                        }
                    }
                }
            }
        }
        return result
    }

    private fun parseIcsDateMillis(raw: String): Long? {
        if (raw.isBlank()) return null
        val cleaned = raw.trim()
        return runCatching {
            when {
                cleaned.endsWith("Z") && cleaned.length >= 16 -> {
                    val fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                    LocalDateTime.parse(cleaned.take(16), fmt).toInstant(ZoneOffset.UTC).toEpochMilli()
                }
                cleaned.contains("T") && cleaned.length >= 15 -> {
                    val fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
                    LocalDateTime.parse(cleaned.take(15), fmt).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
                cleaned.length >= 8 -> {
                    val fmt = DateTimeFormatter.ofPattern("yyyyMMdd")
                    LocalDate.parse(cleaned.take(8), fmt).atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun escapeIcs(text: String): String = text
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\n", "\\n")

    private fun unescapeIcs(text: String): String = text
        .replace("\\n", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")

    /**
     * Writes an active DDL into the device's primary Android Calendar (requires WRITE_CALENDAR permission).
     */
    fun syncItemToAndroidCalendar(context: Context, item: DdlItem): Result<Long> = runCatching {
        val resolver = context.contentResolver
        val calId = findPrimaryCalendarId(context) ?: error("未找到可用的系统本地日历账户")
        val values = ContentValues().apply {
            put(CalendarContract.Events.DTSTART, item.dueAtMillis)
            put(CalendarContract.Events.DTEND, item.dueAtMillis + 30 * 60_000L)
            put(CalendarContract.Events.TITLE, "[DDL] ${item.title}")
            put(CalendarContract.Events.DESCRIPTION, "完成进度：${item.progress}%\n${item.notes}")
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val uri = resolver.insert(CalendarContract.Events.CONTENT_URI, values)
            ?: error("写入系统日历失败")
        uri.lastPathSegment?.toLongOrNull() ?: error("无法读取日历事件 ID")
    }

    private fun findPrimaryCalendarId(context: Context): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY
        )
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            "${CalendarContract.Calendars.IS_PRIMARY} DESC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return null
    }

    suspend fun uploadToWebDav(
        url: String,
        username: String,
        password: String,
        jsonPayload: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = if (url.endsWith(".json", ignoreCase = true)) {
                url.trim()
            } else {
                url.trim().trimEnd('/') + "/ddl_backup.json"
            }
            val body = jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val reqBuilder = Request.Builder().url(targetUrl).put(body)
            if (username.isNotBlank()) {
                reqBuilder.header("Authorization", Credentials.basic(username, password))
            }
            webDavClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("WebDAV 上传失败 (HTTP ${resp.code}): ${resp.message}")
                }
                "已同步至 $targetUrl"
            }
        }
    }

    suspend fun downloadFromWebDav(
        url: String,
        username: String,
        password: String
    ): Result<DdlBackupBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = if (url.endsWith(".json", ignoreCase = true)) {
                url.trim()
            } else {
                url.trim().trimEnd('/') + "/ddl_backup.json"
            }
            val reqBuilder = Request.Builder().url(targetUrl).get()
            if (username.isNotBlank()) {
                reqBuilder.header("Authorization", Credentials.basic(username, password))
            }
            webDavClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("WebDAV 拉取失败 (HTTP ${resp.code}): ${resp.message}")
                }
                val raw = resp.body?.string() ?: error("远端备份为空")
                decodeBackupJson(raw)
            }
        }
    }
}
