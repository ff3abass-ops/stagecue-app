package com.example.data.advisor

import com.example.model.AdvisorRecommendation
import com.example.model.CueBehavior
import com.example.model.MoodCategory
import com.example.model.SynthPreset
import kotlinx.coroutines.delay

sealed interface AdvisorResult {
    data class Success(
        val replyText: String,
        val recommendation: AdvisorRecommendation,
        val isSamplePlaceholder: Boolean = true
    ) : AdvisorResult

    data class Error(val message: String) : AdvisorResult
}

/**
 * Unified AI advisor interface. Backed by a local sample keyword-and-tone analyzer when
 * Firebase AI Logic is not enabled, and ready to swap cleanly to Gemini via Firebase AI Logic.
 */
interface MusicAdvisorRepository {
    suspend fun analyzeScene(scenePrompt: String): AdvisorResult
}

class LocalPlaceholderMusicAdvisorRepository : MusicAdvisorRepository {
    override suspend fun analyzeScene(scenePrompt: String): AdvisorResult {
        val cleaned = scenePrompt.trim()
        if (cleaned.isEmpty()) {
            return AdvisorResult.Error("Please enter a scene description or mood.")
        }

        // Brief realistic pause for smooth conversational pacing
        delay(280)

        val lower = cleaned.lowercase()

        val recommendation = when {
            containsAny(
                lower,
                "shock", "sudden", "twist", "jump", "explosion", "blackout", "horror",
                "scream", "crash", "thunder", "صدمة", "مفاجأة", "فزع", "رعب", "انفجار"
            ) -> {
                val isRumble = containsAny(lower, "thunder", "rumble", "quake", "رعد", "زلزال")
                AdvisorRecommendation(
                    detectedMood = "Sudden Shock / Climax",
                    musicalStyle = "Sub-Bass Impact & Dissonant Brass Sting",
                    bpmRange = "One-Shot Impact (Immediate Hit)",
                    dramaticReasoning = "A sharp low-frequency transient cuts cleanly across spoken dialogue, forcing the audience's attention onto the stage twist without muddying the next line.",
                    cueTitle = if (isRumble) "Climax Thunder Drop" else "Sudden Plot Sting",
                    cueDescription = "High-impact shock sting tailored for: \"${cleaned.take(48)}\"",
                    preset = if (isRumble) SynthPreset.LOW_RUMBLE else SynthPreset.SUDDEN_STING,
                    behavior = CueBehavior.SFX,
                    category = MoodCategory.SHOCK
                )
            }

            containsAny(
                lower,
                "knock", "door", "enter", "bell", "chime", "alert", "signal", "cue",
                "طرق", "باب", "جرس", "تنبيه", "إشارة"
            ) -> {
                val isBell = containsAny(lower, "bell", "chime", "alert", "signal", "جرس", "تنبيه")
                AdvisorRecommendation(
                    detectedMood = "Cue Transition / Entrance",
                    musicalStyle = if (isBell) "Theatrical Chime & Shimmer" else "Resonant Acoustic Foley",
                    bpmRange = "One-Shot Cue (Sync to Action)",
                    dramaticReasoning = if (isBell) {
                        "A bright harmonic chime marks scene transitions or magical realizations cleanly without requiring a blackout."
                    } else {
                        "A natural, woody triple-knock anchors realism in the room and creates an immediate pause in stage dialogue."
                    },
                    cueTitle = if (isBell) "Transition Cue Chime" else "Urgent Door Knock",
                    cueDescription = "Stage action cue for: \"${cleaned.take(48)}\"",
                    preset = if (isBell) SynthPreset.STAGE_ALERT else SynthPreset.WOOD_KNOCK,
                    behavior = CueBehavior.SFX,
                    category = if (isBell) MoodCategory.HOPEFUL else MoodCategory.SUSPENSE
                )
            }

            containsAny(
                lower,
                "suspense", "tension", "thriller", "stalk", "dark", "mystery", "secret",
                "chase", "creep", "shadow", "توتر", "غموض", "ترقب", "ظلام", "مطاردة"
            ) -> {
                val isWind = containsAny(lower, "wind", "desert", "alley", "cold", "ghost", "رياح", "صحراء")
                AdvisorRecommendation(
                    detectedMood = "Suspense & Rising Tension",
                    musicalStyle = if (isWind) "Hollow Nocturnal Wind & Drone" else "Minimalist Dark Sub-Pulse",
                    bpmRange = "78–92 BPM",
                    dramaticReasoning = "A restrained rhythmic sub-pulse mimics an accelerating heartbeat beneath actors' voices, creating dread while leaving mid-range frequencies clear for speech.",
                    cueTitle = if (isWind) "Shadowed Wind Bed" else "Rising Tension Pulse",
                    cueDescription = "Suspense underscore for: \"${cleaned.take(48)}\"",
                    preset = if (isWind) SynthPreset.NIGHT_WIND else SynthPreset.SUSPENSE_PULSE,
                    behavior = CueBehavior.LOOP,
                    category = MoodCategory.SUSPENSE
                )
            }

            containsAny(
                lower,
                "sorrow", "sad", "grief", "cry", "loss", "lonely", "farewell", "rain",
                "melancholy", "heartbreak", "حزن", "وداع", "بكاء", "ألم", "مطر", "فراق"
            ) -> {
                val isRain = containsAny(lower, "rain", "storm", "tears", "window", "مطر", "نافذة")
                AdvisorRecommendation(
                    detectedMood = "Sorrow & Reflective Grief",
                    musicalStyle = if (isRain) "Ambient Rainfall & Soft Air" else "Chamber Minor-Add9 String Swell",
                    bpmRange = "52–64 BPM",
                    dramaticReasoning = "Slow, breathing harmonic intervals in a minor-add9 voicing leave emotional space between words, supporting vulnerable monologues without melodrama.",
                    cueTitle = if (isRain) "Melancholy Rain Bed" else "Sorrow String Swell",
                    cueDescription = "Emotional underscore for: \"${cleaned.take(48)}\"",
                    preset = if (isRain) SynthPreset.STEADY_RAIN else SynthPreset.SORROW_STRINGS,
                    behavior = CueBehavior.LOOP,
                    category = MoodCategory.SORROW
                )
            }

            containsAny(
                lower,
                "hope", "hopeful", "ending", "dawn", "sunrise", "triumph", "victory",
                "warm", "love", "reunion", "أمل", "نهاية", "فجر", "فرح", "انتصار", "لقاء"
            ) -> {
                AdvisorRecommendation(
                    detectedMood = "Hopeful Ending / Resolution",
                    musicalStyle = "Lush Major-9th Theatrical Pad",
                    bpmRange = "76–88 BPM",
                    dramaticReasoning = "Open fifths and a warm major-9th suspension lift the emotional arc toward resolution, giving curtain calls or final reveals an uplifting glow.",
                    cueTitle = "Hopeful Curtain Swell",
                    cueDescription = "Uplifting finale bed for: \"${cleaned.take(48)}\"",
                    preset = SynthPreset.HOPEFUL_PAD,
                    behavior = CueBehavior.LOOP,
                    category = MoodCategory.HOPEFUL
                )
            }

            else -> {
                AdvisorRecommendation(
                    detectedMood = "Calm Opening / Atmospheric Setup",
                    musicalStyle = "Warm Minimalist Ambient Drone",
                    bpmRange = "60–72 BPM",
                    dramaticReasoning = "A grounded harmonic drone establishes spatial presence as lights rise, gently pulling the audience into the world of the story without distracting from opening lines.",
                    cueTitle = "Scene Opening Bed",
                    cueDescription = "Calm atmospheric underscore for: \"${cleaned.take(48)}\"",
                    preset = SynthPreset.AMBIENT_DRONE,
                    behavior = CueBehavior.LOOP,
                    category = MoodCategory.CALM
                )
            }
        }

        val replyText =
            "[Sample Advisor] Based on your scene description, I recommend a ${recommendation.musicalStyle.lowercase()} approach at ${recommendation.bpmRange}. Tap \"Add to Soundboard\" below to stage this cue immediately."

        return AdvisorResult.Success(
            replyText = replyText,
            recommendation = recommendation,
            isSamplePlaceholder = true
        )
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { text.contains(it) }
    }
}
