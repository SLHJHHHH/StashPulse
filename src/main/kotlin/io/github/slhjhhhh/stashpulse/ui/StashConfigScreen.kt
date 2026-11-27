package io.github.slhjhhhh.stashpulse.ui

import io.github.slhjhhhh.stashpulse.PlatformCompat
import io.github.slhjhhhh.stashpulse.config.StashPulseConfig
import io.github.slhjhhhh.stashpulse.render.PulseRenderer
import io.github.slhjhhhh.stashpulse.storage.StashIndex
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractSliderButton
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

class StashConfigScreen(private val parent: Screen?) : Screen(Component.translatable("stashpulse.screen.config.title")) {
    override fun init() {
        val cfg = StashPulseConfig.current
        val colW = 220
        val halfW = 108
        val leftX = (width - colW) / 2
        val rightHalfX = leftX + halfW + 4
        val step = 24
        val totalHeight = step * 7 + 28
        var y = ((height - totalHeight) / 2).coerceAtLeast(36)

        addRenderableWidget(
            Button.builder(colorLabel(cfg)) { btn ->
                cfg.highlightColorIndex = (cfg.highlightColorIndex + 1) % StashPulseConfig.COLOR_PRESETS.size
                btn.message = colorLabel(cfg)
                StashPulseConfig.save()
            }.bounds(leftX, y, colW, 20).build()
        )
        y += step

        addRenderableWidget(
            IntSlider(
                x = leftX,
                y = y,
                width = colW,
                min = 5,
                max = 120,
                initial = cfg.highlightDurationSeconds,
                labelProvider = { Component.translatable("stashpulse.config.duration", it) },
                onChanged = {
                    cfg.highlightDurationSeconds = it
                    StashPulseConfig.save()
                }
            )
        )
        y += step

        // Slider max (520) maps to 0 (Unlimited across entire dimension)
        val radiusSliderMax = 520
        val initialRadiusSlider = if (cfg.searchRadiusBlocks <= 0) radiusSliderMax else cfg.searchRadiusBlocks.coerceIn(32, 512)
        addRenderableWidget(
            IntSlider(
                x = leftX,
                y = y,
                width = colW,
                min = 32,
                max = radiusSliderMax,
                initial = initialRadiusSlider,
                labelProvider = { raw ->
                    if (raw >= radiusSliderMax) {
                        Component.translatable("stashpulse.config.radius_unlimited")
                    } else {
                        Component.translatable("stashpulse.config.radius", raw)
                    }
                },
                onChanged = { raw ->
                    cfg.searchRadiusBlocks = if (raw >= radiusSliderMax) 0 else raw
                    StashPulseConfig.save()
                }
            )
        )
        y += step

        addToggleButton(leftX, y, halfW, "stashpulse.config.through_walls", { cfg.highlightThroughWalls }) { cfg.highlightThroughWalls = it }
        addToggleButton(rightHalfX, y, halfW, "stashpulse.config.floating_labels", { cfg.showFloatingLabels }) { cfg.showFloatingLabels = it }
        y += step

        addToggleButton(leftX, y, halfW, "stashpulse.config.hud_banner", { cfg.showHudBanner }) { cfg.showHudBanner = it }
        addToggleButton(rightHalfX, y, halfW, "stashpulse.config.particles", { cfg.spawnParticles }) { cfg.spawnParticles = it }
        y += step

        addToggleButton(leftX, y, halfW, "stashpulse.config.sounds", { cfg.playSounds }) { cfg.playSounds = it }
        addToggleButton(rightHalfX, y, halfW, "stashpulse.config.clear_on_open", { cfg.clearHighlightOnOpen }) { cfg.clearHighlightOnOpen = it }
        y += step

        addRenderableWidget(
            Button.builder(Component.translatable("stashpulse.config.clear_world_index")) {
                StashIndex.clearCurrentWorld()
                PulseRenderer.clear()
                PlatformCompat.sendActionBar(
                    Minecraft.getInstance(),
                    Component.translatable("stashpulse.message.index_cleared")
                )
            }.bounds(leftX, y, colW, 20).build()
        )
        y += step + 8

        addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE) { onClose() }
                .bounds(leftX, y, colW, 20)
                .build()
        )
    }

    private fun colorLabel(cfg: StashPulseConfig): Component =
        Component.translatable("stashpulse.config.color", Component.translatable(cfg.highlightColorNameKey))

    private fun addToggleButton(
        x: Int,
        y: Int,
        w: Int,
        key: String,
        getter: () -> Boolean,
        setter: (Boolean) -> Unit
    ) {
        fun label() = Component.translatable(key, if (getter()) CommonComponents.OPTION_ON else CommonComponents.OPTION_OFF)
        addRenderableWidget(
            Button.builder(label()) { btn ->
                setter(!getter())
                btn.message = label()
                StashPulseConfig.save()
            }.bounds(x, y, w, 20).build()
        )
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick)
        graphics.centeredText(font, title, width / 2, 18, 0xFFFFFFFF.toInt())
    }

    override fun onClose() {
        StashPulseConfig.save()
        PlatformCompat.setScreen(Minecraft.getInstance(), parent)
    }

    private class IntSlider(
        x: Int,
        y: Int,
        width: Int,
        private val min: Int,
        private val max: Int,
        initial: Int,
        private val labelProvider: (Int) -> Component,
        private val onChanged: (Int) -> Unit
    ) : AbstractSliderButton(
        x,
        y,
        width,
        20,
        labelProvider(initial.coerceIn(min, max)),
        ((initial.coerceIn(min, max) - min).toDouble() / (max - min).coerceAtLeast(1))
    ) {
        private fun currentValue(): Int =
            (min + (value * (max - min)).roundToInt()).coerceIn(min, max)

        override fun updateMessage() {
            message = labelProvider(currentValue())
        }

        override fun applyValue() {
            onChanged(currentValue())
        }
    }
}
