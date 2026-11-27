package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AdvisorMessage
import com.example.model.CueBehavior
import com.example.model.MoodCategory
import com.example.model.SceneCue
import com.example.model.SynthPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ImportedAudioFile(
    val localPath: String,
    val displayName: String
)

class StageCueRepository(
    private val context: Context,
    private val dao: StageCueDao
) {
    val cues: Flow<List<SceneCue>> = dao.observeCues().map { list ->
        list.map { it.toDomain() }
    }

    val advisorMessages: Flow<List<AdvisorMessage>> = dao.observeMessages().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun seedDefaultsIfEmpty() {
        if (dao.getCueCount() == 0) {
            val now = System.currentTimeMillis()
            val starters = listOf(
                SceneCue(
                    id = "starter_calm_opening",
                    title = "Calm Opening",
                    description = "Warm theatrical drone pad to settle the audience before lights up.",
                    behavior = CueBehavior.LOOP,
                    preset = SynthPreset.AMBIENT_DRONE,
                    bpmHint = "62 BPM",
                    category = MoodCategory.CALM,
                    isDefault = true,
                    createdAt = now - 6000L
                ),
                SceneCue(
                    id = "starter_night_wind",
                    title = "Midnight Wind",
                    description = "Lonely nocturnal gusts across an empty stage or courtyard.",
                    behavior = CueBehavior.LOOP,
                    preset = SynthPreset.NIGHT_WIND,
                    bpmHint = "Rubato",
                    category = MoodCategory.SUSPENSE,
                    isDefault = true,
                    createdAt = now - 5000L
                ),
                SceneCue(
                    id = "starter_rain",
                    title = "Steady Rain",
                    description = "Soft atmospheric rainfall for reflective monologues or sorrow.",
                    behavior = CueBehavior.LOOP,
                    preset = SynthPreset.STEADY_RAIN,
                    bpmHint = "64 BPM",
                    category = MoodCategory.SORROW,
                    isDefault = true,
                    createdAt = now - 4000L
                ),
                SceneCue(
                    id = "starter_suspense",
                    title = "Suspense Pulse",
                    description = "Sub-bass heartbeat pulse building dramatic tension before a reveal.",
                    behavior = CueBehavior.LOOP,
                    preset = SynthPreset.SUSPENSE_PULSE,
                    bpmHint = "84 BPM",
                    category = MoodCategory.SUSPENSE,
                    isDefault = true,
                    createdAt = now - 3000L
                ),
                SceneCue(
                    id = "starter_knock",
                    title = "Stage Door Knock",
                    description = "Three crisp wooden knocks to interrupt dialogue on cue.",
                    behavior = CueBehavior.SFX,
                    preset = SynthPreset.WOOD_KNOCK,
                    bpmHint = "SFX",
                    category = MoodCategory.SUSPENSE,
                    isDefault = true,
                    createdAt = now - 2000L
                ),
                SceneCue(
                    id = "starter_rumble",
                    title = "Sudden Shock Rumble",
                    description = "Deep thunderous impact for dramatic turns or blackouts.",
                    behavior = CueBehavior.SFX,
                    preset = SynthPreset.LOW_RUMBLE,
                    bpmHint = "SFX",
                    category = MoodCategory.SHOCK,
                    isDefault = true,
                    createdAt = now - 1000L
                )
            )
            dao.insertCues(starters.map { SceneCueEntity.fromDomain(it) })
        }

        if (dao.getMessageCount() == 0) {
            dao.insertMessage(
                AdvisorMessageEntity.fromDomain(
                    AdvisorMessage(
                        id = "welcome_msg",
                        isFromUser = false,
                        text = "Welcome to the StageCue Music Advisor. Describe any scene, mood, or turning point — in English or Arabic — and I will recommend musical styles, BPM ranges, dramatic reasoning, and a ready-to-play cue for your Soundboard.",
                        isSampleMode = true,
                        createdAt = System.currentTimeMillis()
                    )
                )
            )
        }
    }

    suspend fun saveCue(cue: SceneCue) {
        dao.insertCue(SceneCueEntity.fromDomain(cue))
    }

    suspend fun deleteCue(cueId: String) {
        val existing = dao.getCueById(cueId)
        if (!existing?.customAudioPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching { File(existing!!.customAudioPath!!).delete() }
            }
        }
        dao.deleteCueById(cueId)
    }

    suspend fun addAdvisorMessage(message: AdvisorMessage) {
        dao.insertMessage(AdvisorMessageEntity.fromDomain(message))
    }

    suspend fun markRecommendationAdded(messageId: String) {
        dao.markMessageAdded(messageId)
    }

    suspend fun clearAdvisorHistory() {
        dao.clearMessages()
        dao.insertMessage(
            AdvisorMessageEntity.fromDomain(
                AdvisorMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = false,
                    text = "Chat cleared. Describe your next scene or tap a mood preset below to get a cue recommendation.",
                    isSampleMode = true,
                    createdAt = System.currentTimeMillis()
                )
            )
        )
    }

    suspend fun importLocalAudioFile(uri: Uri): Result<ImportedAudioFile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = resolveDisplayName(uri) ?: "custom_cue_audio"
            val ext = displayName.substringAfterLast('.', "mp3")
                .lowercase()
                .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
                ?: "mp3"

            val dir = File(context.filesDir, "custom_audio").apply { mkdirs() }
            val destFile = File(dir, "cue_${UUID.randomUUID()}.$ext")

            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Could not read selected audio file.")

            ImportedAudioFile(
                localPath = destFile.absolutePath,
                displayName = displayName
            )
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }
}
