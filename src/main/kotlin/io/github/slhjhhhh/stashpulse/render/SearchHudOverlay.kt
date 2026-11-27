package io.github.slhjhhhh.stashpulse.render

import io.github.slhjhhhh.stashpulse.config.StashPulseConfig
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

object SearchHudOverlay : HudElement {
    private const val BAR_WIDTH = 182
    private const val BAR_HEIGHT = 5

    private val DIRECTION_ARROWS = arrayOf("↑", "↗", "→", "↘", "↓", "↙", "←", "↖")
    private val BOSSBAR_COLORS = arrayOf("blue", "green", "yellow", "pink", "purple")

    private val BG_SPRITES = BOSSBAR_COLORS.map { Identifier.withDefaultNamespace("boss_bar/${it}_background") }
    private val PROGRESS_SPRITES = BOSSBAR_COLORS.map { Identifier.withDefaultNamespace("boss_bar/${it}_progress") }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
        if (!StashPulseConfig.current.showHudBanner) return
        if (!PulseRenderer.isActive()) return

        val client = Minecraft.getInstance()
        val player = client.player ?: return
        val font = client.font
        val matches = PulseRenderer.matches
        if (matches.isEmpty()) return

        val totalItems = matches.sumOf { it.matchedCount }
        val playerPos = player.position()
        val nearest = matches.minByOrNull { it.record.boundingBox().center.distanceToSqr(playerPos) } ?: return
        val nearestCenter = nearest.record.boundingBox().center
        val nearestDist = sqrt(nearestCenter.distanceToSqr(playerPos)).roundToInt()
        val arrow = computeRelativeArrow(player.yRot, playerPos.x, playerPos.z, nearestCenter.x, nearestCenter.z)

        val label = if (matches.size == 1) {
            Component.translatable("stashpulse.hud.bossbar_single", PulseRenderer.activeLabel, totalItems, nearestDist, arrow)
        } else {
            Component.translatable("stashpulse.hud.bossbar_multi", PulseRenderer.activeLabel, totalItems, matches.size, nearestDist, arrow)
        }

        val screenWidth = client.window.guiScaledWidth
        val barX = (screenWidth - BAR_WIDTH) / 2
        val barY = 18

        val colorIdx = StashPulseConfig.current.highlightColorIndex.coerceIn(0, BG_SPRITES.lastIndex)
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BG_SPRITES[colorIdx], barX, barY, BAR_WIDTH, BAR_HEIGHT)

        val filledWidth = (BAR_WIDTH * PulseRenderer.remainingFraction()).roundToInt().coerceIn(0, BAR_WIDTH)
        if (filledWidth > 0) {
            graphics.blitSprite(
                RenderPipelines.GUI_TEXTURED,
                PROGRESS_SPRITES[colorIdx],
                BAR_WIDTH,
                BAR_HEIGHT,
                0,
                0,
                barX,
                barY,
                filledWidth,
                BAR_HEIGHT
            )
        }

        graphics.centeredText(font, label, screenWidth / 2, barY - 10, 0xFFFFFFFF.toInt())
    }

    private fun computeRelativeArrow(playerYawDeg: Float, px: Double, pz: Double, tx: Double, tz: Double): String {
        val dx = tx - px
        val dz = tz - pz
        // Minecraft yaw: 0 = +Z (south), 90 = -X (west), 180 = -Z (north), 270 = +X (east)
        val targetYaw = Math.toDegrees(atan2(-dx, dz))
        var diff = (targetYaw - playerYawDeg) % 360.0
        if (diff < 0) diff += 360.0
        val sector = ((diff + 22.5) / 45.0).toInt() % 8
        return DIRECTION_ARROWS[sector]
    }
}
