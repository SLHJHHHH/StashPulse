package io.github.slhjhhhh.stashpulse.render

import io.github.slhjhhhh.stashpulse.PlatformCompat
import io.github.slhjhhhh.stashpulse.config.StashPulseConfig
import io.github.slhjhhhh.stashpulse.storage.SearchMatch
import io.github.slhjhhhh.stashpulse.storage.StashIndex
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.gizmos.Gizmos
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object PulseRenderer {
    var activeLabel: String = ""
        private set
    var activeIconStack: ItemStack = ItemStack.EMPTY
        private set
    var activeDimension: String = ""
        private set
    var matches: List<SearchMatch> = emptyList()
        private set
    var startedAtMs: Long = 0L
        private set
    var expiresAtMs: Long = 0L
        private set

    private var tickCounter = 0

    fun isActive(): Boolean = matches.isNotEmpty() && System.currentTimeMillis() < expiresAtMs

    fun remainingFraction(): Float {
        if (!isActive()) return 0f
        val total = (expiresAtMs - startedAtMs).coerceAtLeast(1L).toFloat()
        val remaining = (expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L).toFloat()
        return (remaining / total).coerceIn(0f, 1f)
    }

    fun triggerSearchByQuery(client: Minecraft, query: String): Int {
        val player = client.player ?: return 0
        val level = client.level ?: return 0
        val cfg = StashPulseConfig.current
        val dim = level.dimension().identifier().toString()
        val found = StashIndex.searchByQuery(query, dim, player.position(), cfg.searchRadiusBlocks)
        val firstItemId = found.firstOrNull()?.matchedItems?.firstOrNull()?.itemId
        applySearchResult(client, query.trim(), firstItemId, dim, found)
        return found.size
    }

    fun triggerSearchByItem(client: Minecraft, itemId: String, displayName: String): Int {
        val player = client.player ?: return 0
        val level = client.level ?: return 0
        val cfg = StashPulseConfig.current
        val dim = level.dimension().identifier().toString()
        val found = StashIndex.searchByExactItemId(itemId, dim, player.position(), cfg.searchRadiusBlocks)
        applySearchResult(client, displayName, itemId, dim, found)
        return found.size
    }

    private fun applySearchResult(
        client: Minecraft,
        label: String,
        iconItemId: String?,
        dimension: String,
        found: List<SearchMatch>
    ) {
        val cfg = StashPulseConfig.current
        val player = client.player
        if (found.isEmpty()) {
            clear()
            PlatformCompat.sendActionBar(
                client,
                Component.translatable("stashpulse.message.not_found", label)
            )
            return
        }

        val now = System.currentTimeMillis()
        activeLabel = label
        activeDimension = dimension
        matches = found
        startedAtMs = now
        expiresAtMs = now + cfg.highlightDurationSeconds * 1000L
        activeIconStack = resolveIconStack(iconItemId)

        val totalItems = found.sumOf { it.matchedCount }
        PlatformCompat.sendActionBar(
            client,
            Component.translatable("stashpulse.message.found", totalItems, label, found.size)
        )
        if (cfg.playSounds && player != null) {
            player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.25f)
        }
    }

    fun onContainerOpened(pos1: BlockPos, pos2: BlockPos?) {
        if (!isActive()) return
        val remaining = matches.filterNot { match ->
            match.record.matchesPos(pos1) || (pos2 != null && match.record.matchesPos(pos2))
        }
        if (remaining.size != matches.size) {
            matches = remaining
            if (matches.isEmpty()) {
                clear()
            }
        }
    }

    fun clear() {
        matches = emptyList()
        activeLabel = ""
        activeIconStack = ItemStack.EMPTY
        activeDimension = ""
        startedAtMs = 0L
        expiresAtMs = 0L
    }

    fun onClientTick(client: Minecraft) {
        if (!isActive()) {
            if (matches.isNotEmpty()) clear()
            return
        }

        val level = client.level
        val player = client.player
        if (level == null || player == null) {
            clear()
            return
        }

        val currentDim = level.dimension().identifier().toString()
        if (currentDim != activeDimension) {
            clear()
            return
        }

        val cfg = StashPulseConfig.current
        tickCounter++

        // Prune containers that were broken if their chunk is loaded
        if (tickCounter % 20 == 0) {
            val valid = matches.filter { match ->
                val p = match.record.primaryPos()
                if (level.isLoaded(p) && level.getBlockState(p).isAir) {
                    StashIndex.removeAt(currentDim, p)
                    false
                } else {
                    true
                }
            }
            if (valid.size != matches.size) {
                matches = valid
                if (matches.isEmpty()) {
                    clear()
                    return
                }
            }
        }

        val now = System.currentTimeMillis()
        val pulsePhase = (sin(((now - startedAtMs) / 260.0) * PI) * 0.5 + 0.5).toFloat()
        val fade = (remainingFraction() * 4f).coerceIn(0f, 1f)
        val rgb = cfg.highlightColorRgb and 0x00FFFFFF

        val strokeAlpha = ((0.55f + 0.45f * pulsePhase) * fade * 255f).roundToInt().coerceIn(0, 255)
        val fillAlpha = ((0.12f + 0.14f * pulsePhase) * fade * 255f).roundToInt().coerceIn(0, 255)
        val strokeArgb = (strokeAlpha shl 24) or rgb
        val fillArgb = (fillAlpha shl 24) or rgb
        val style = GizmoStyle.strokeAndFill(strokeArgb, 2.5f, fillArgb)

        val playerPos = player.position()

        client.collectPerTickGizmos().use {
            for (match in matches) {
                val box = match.record.boundingBox().inflate(0.015)
                val cuboidProps = Gizmos.cuboid(box, style).persistForMillis(110)
                if (cfg.highlightThroughWalls) {
                    cuboidProps.setAlwaysOnTop()
                }

                if (cfg.showFloatingLabels) {
                    val dist = sqrt(box.center.distanceToSqr(playerPos)).roundToInt()
                    val labelText = "×${match.matchedCount} (${dist}m)"
                    val textAlpha = (fade * 255f).roundToInt().coerceIn(0, 255)
                    val textColor = (textAlpha shl 24) or 0xFFFFFF
                    val textProps = Gizmos.billboardTextOverBlock(
                        labelText,
                        match.record.centerPos(),
                        1,
                        textColor,
                        0.45f
                    ).persistForMillis(110)
                    if (cfg.highlightThroughWalls) {
                        textProps.setAlwaysOnTop()
                    }
                }
            }
        }

        if (cfg.spawnParticles && tickCounter % 6 == 0) {
            for (match in matches) {
                val center = match.record.boundingBox().center
                val topY = match.record.boundingBox().maxY + 0.12
                level.addParticle(
                    ParticleTypes.END_ROD,
                    center.x + (level.random.nextDouble() - 0.5) * 0.5,
                    topY,
                    center.z + (level.random.nextDouble() - 0.5) * 0.5,
                    0.0,
                    0.025,
                    0.0
                )
            }
        }
    }

    fun resolveIconStack(itemId: String?): ItemStack {
        if (itemId == null) return ItemStack(Items.CHEST)
        val id = Identifier.tryParse(itemId) ?: return ItemStack(Items.CHEST)
        val item = BuiltInRegistries.ITEM.getValue(id)
        return if (item == Items.AIR) ItemStack(Items.CHEST) else ItemStack(item)
    }
}
