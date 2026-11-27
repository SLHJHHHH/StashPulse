package io.github.slhjhhhh.stashpulse.config

import com.google.gson.GsonBuilder
import io.github.slhjhhhh.stashpulse.StashPulseClient
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files
import java.nio.file.Path

data class StashPulseConfig(
    var highlightDurationSeconds: Int = 20,
    var searchRadiusBlocks: Int = 0, // 0 = unlimited (entire dimension)
    var highlightThroughWalls: Boolean = true,
    var showFloatingLabels: Boolean = true,
    var showHudBanner: Boolean = true,
    var spawnParticles: Boolean = true,
    var playSounds: Boolean = true,
    var clearHighlightOnOpen: Boolean = true,
    var highlightColorIndex: Int = 0
) {
    val highlightColorRgb: Int
        get() = COLOR_PRESETS[highlightColorIndex.coerceIn(0, COLOR_PRESETS.lastIndex)].rgb

    val highlightColorNameKey: String
        get() = COLOR_PRESETS[highlightColorIndex.coerceIn(0, COLOR_PRESETS.lastIndex)].translationKey

    data class ColorPreset(val translationKey: String, val rgb: Int)

    companion object {
        val COLOR_PRESETS = listOf(
            ColorPreset("stashpulse.color.cyan", 0x38BDF8),
            ColorPreset("stashpulse.color.emerald", 0x34D399),
            ColorPreset("stashpulse.color.amber", 0xFBBF24),
            ColorPreset("stashpulse.color.rose", 0xFB7185),
            ColorPreset("stashpulse.color.violet", 0xA78BFA)
        )

        private val gson = GsonBuilder().setPrettyPrinting().create()
        private val configDir: Path
            get() = FabricLoader.getInstance().configDir.resolve(StashPulseClient.MOD_ID)
        private val configFile: Path
            get() = configDir.resolve("config.json")

        var current: StashPulseConfig = StashPulseConfig()
            private set

        fun load() {
            try {
                if (Files.exists(configFile)) {
                    val loaded = gson.fromJson(Files.readString(configFile), StashPulseConfig::class.java)
                    if (loaded != null) {
                        current = loaded.sanitized()
                        return
                    }
                }
            } catch (e: Exception) {
                StashPulseClient.LOGGER.warn("Failed to load StashPulse config, using defaults", e)
            }
            current = StashPulseConfig()
            save()
        }

        fun save() {
            try {
                Files.createDirectories(configDir)
                Files.writeString(configFile, gson.toJson(current.sanitized()))
            } catch (e: Exception) {
                StashPulseClient.LOGGER.warn("Failed to save StashPulse config", e)
            }
        }
    }

    fun sanitized(): StashPulseConfig = copy(
        highlightDurationSeconds = highlightDurationSeconds.coerceIn(5, 120),
        searchRadiusBlocks = if (searchRadiusBlocks <= 0) 0 else searchRadiusBlocks.coerceIn(32, 512),
        highlightColorIndex = highlightColorIndex.coerceIn(0, COLOR_PRESETS.lastIndex)
    )
}
