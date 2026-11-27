package com.example.model

enum class CueBehavior {
    LOOP,
    SFX
}

enum class MoodCategory {
    CALM,
    SUSPENSE,
    SORROW,
    SHOCK,
    HOPEFUL,
    CUSTOM
}

enum class SynthPreset(
    val displayName: String,
    val defaultBehavior: CueBehavior,
    val defaultBpm: String,
    val defaultCategory: MoodCategory,
    val summary: String
) {
    AMBIENT_DRONE(
        displayName = "Ambient Stage Drone",
        defaultBehavior = CueBehavior.LOOP,
        defaultBpm = "60–72 BPM",
        defaultCategory = MoodCategory.CALM,
        summary = "Warm harmonic fifths & gentle breath modulation"
    ),
    NIGHT_WIND(
        displayName = "Nocturnal Wind",
        defaultBehavior = CueBehavior.LOOP,
        defaultBpm = "Free / Rubato",
        defaultCategory = MoodCategory.SUSPENSE,
        summary = "Filtered desert & stage gusts with eerie air"
    ),
    STEADY_RAIN(
        displayName = "Cobblestone Rain",
        defaultBehavior = CueBehavior.LOOP,
        defaultBpm = "64 BPM",
        defaultCategory = MoodCategory.SORROW,
        summary = "Soft continuous rain bed with delicate droplets"
    ),
    SUSPENSE_PULSE(
        displayName = "Suspense Sub-Pulse",
        defaultBehavior = CueBehavior.LOOP,
        defaultBpm = "78–92 BPM",
        defaultCategory = MoodCategory.SUSPENSE,
        summary = "Throbbing low heartbeat pulse & tense shimmer"
    ),
    HOPEFUL_PAD(
        displayName = "Hopeful Curtain Pad",
        defaultBehavior = CueBehavior.LOOP,
        defaultBpm = "76–88 BPM",
        defaultCategory = MoodCategory.HOPEFUL,
        summary = "Lush major-9th warm swell for uplifting finales"
    ),
    SORROW_STRINGS(
        displayName = "Sorrow Harmonic Swell",
        defaultBehavior = CueBehavior.LOOP,
        defaultBpm = "52–62 BPM",
        defaultCategory = MoodCategory.SORROW,
        summary = "Melancholic minor-add9 cello-like drone swell"
    ),
    WOOD_KNOCK(
        displayName = "Stage Door Knock",
        defaultBehavior = CueBehavior.SFX,
        defaultBpm = "One-Shot",
        defaultCategory = MoodCategory.SUSPENSE,
        summary = "Crisp resonant three-tap wooden door knock"
    ),
    STAGE_ALERT(
        displayName = "Cue Bell Alert",
        defaultBehavior = CueBehavior.SFX,
        defaultBpm = "One-Shot",
        defaultCategory = MoodCategory.HOPEFUL,
        summary = "Clear theatrical chime for transitions & reveals"
    ),
    LOW_RUMBLE(
        displayName = "Thunder & Low Rumble",
        defaultBehavior = CueBehavior.SFX,
        defaultBpm = "One-Shot",
        defaultCategory = MoodCategory.SHOCK,
        summary = "Deep sub-bass shock wave & rolling rumble"
    ),
    SUDDEN_STING(
        displayName = "Sudden Shock Sting",
        defaultBehavior = CueBehavior.SFX,
        defaultBpm = "One-Shot",
        defaultCategory = MoodCategory.SHOCK,
        summary = "Sharp dramatic dissonant stinger for plot twists"
    );

    companion object {
        fun fromKey(key: String?): SynthPreset? = entries.firstOrNull { it.name == key }
    }
}

data class SceneCue(
    val id: String,
    val title: String,
    val description: String,
    val behavior: CueBehavior,
    val preset: SynthPreset?,
    val customAudioPath: String? = null,
    val customAudioName: String? = null,
    val bpmHint: String = "",
    val category: MoodCategory = MoodCategory.CUSTOM,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isCustomFile: Boolean
        get() = !customAudioPath.isNullOrBlank()
}

data class AdvisorRecommendation(
    val detectedMood: String,
    val musicalStyle: String,
    val bpmRange: String,
    val dramaticReasoning: String,
    val cueTitle: String,
    val cueDescription: String,
    val preset: SynthPreset,
    val behavior: CueBehavior,
    val category: MoodCategory
)

data class AdvisorMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val recommendation: AdvisorRecommendation? = null,
    val isAddedToBoard: Boolean = false,
    val isSampleMode: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

enum class SoundboardFilter {
    ALL,
    LOOPS,
    SFX
}

enum class StageTab {
    ADVISOR,
    SOUNDBOARD
}
