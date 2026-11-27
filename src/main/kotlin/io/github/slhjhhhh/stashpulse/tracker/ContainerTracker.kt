package io.github.slhjhhhh.stashpulse.tracker

import io.github.slhjhhhh.stashpulse.PlatformCompat
import io.github.slhjhhhh.stashpulse.config.StashPulseConfig
import io.github.slhjhhhh.stashpulse.render.PulseRenderer
import io.github.slhjhhhh.stashpulse.storage.StashIndex
import io.github.slhjhhhh.stashpulse.storage.StoredItemEntry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.AbstractFurnaceMenu
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.CrafterMenu
import net.minecraft.world.inventory.DispenserMenu
import net.minecraft.world.inventory.HopperMenu
import net.minecraft.world.inventory.ShulkerBoxMenu
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.AbstractFurnaceBlock
import net.minecraft.world.level.block.BarrelBlock
import net.minecraft.world.level.block.ChestBlock
import net.minecraft.world.level.block.CrafterBlock
import net.minecraft.world.level.block.DispenserBlock
import net.minecraft.world.level.block.EnderChestBlock
import net.minecraft.world.level.block.HopperBlock
import net.minecraft.world.level.block.ShulkerBoxBlock
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.ChestType
import net.minecraft.world.phys.BlockHitResult

object ContainerTracker {
    private data class TrackedTarget(
        val pos1: BlockPos,
        val pos2: BlockPos?,
        val dimension: String,
        val containerType: String,
        val interactedAtMs: Long
    )

    private var pendingTarget: TrackedTarget? = null
    private var activeTarget: TrackedTarget? = null
    private var activeScreen: AbstractContainerScreen<*>? = null
    private var tickCounter = 0

    fun onUseBlock(player: Player, level: Level, hand: InteractionHand, hitResult: BlockHitResult): InteractionResult {
        if (!level.isClientSide || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS
        }

        val pos = hitResult.blockPos
        val state = level.getBlockState(pos)
        if (!isTrackableContainer(level, pos, state)) {
            return InteractionResult.PASS
        }

        val secondPos = resolveDoubleChestOtherHalf(pos, state)
        pendingTarget = TrackedTarget(
            pos1 = pos.immutable(),
            pos2 = secondPos?.immutable(),
            dimension = level.dimension().identifier().toString(),
            containerType = BuiltInRegistries.BLOCK.getKey(state.block).toString(),
            interactedAtMs = System.currentTimeMillis()
        )

        if (StashPulseConfig.current.clearHighlightOnOpen) {
            PulseRenderer.onContainerOpened(pos, secondPos)
        }

        return InteractionResult.PASS
    }

    fun onClientTick(client: Minecraft) {
        val level = client.level
        val player = client.player
        if (level == null || player == null) {
            activeScreen = null
            activeTarget = null
            pendingTarget = null
            return
        }

        StashIndex.ensureLoaded(client)

        val containerScreen = (PlatformCompat.currentScreen(client) as? AbstractContainerScreen<*>)
            ?.takeIf { isTrackableMenu(it.menu) }

        if (containerScreen != null) {
            if (activeScreen !== containerScreen) {
                val pending = pendingTarget
                if (pending != null && System.currentTimeMillis() - pending.interactedAtMs <= 2500L) {
                    activeScreen = containerScreen
                    activeTarget = pending
                    pendingTarget = null
                } else {
                    activeScreen = null
                    activeTarget = null
                }
            }

            tickCounter++
            if (activeScreen === containerScreen && activeTarget != null && tickCounter % 5 == 0) {
                snapshotContainer(containerScreen, activeTarget!!, player)
            }
        } else {
            val closedScreen = activeScreen
            val target = activeTarget
            if (closedScreen != null && target != null) {
                snapshotContainer(closedScreen, target, player)
            }
            activeScreen = null
            activeTarget = null
        }
    }

    private fun snapshotContainer(
        screen: AbstractContainerScreen<*>,
        target: TrackedTarget,
        player: Player
    ) {
        val playerInventory = player.inventory

        data class Key(val itemId: String, val nested: Boolean)
        val counts = LinkedHashMap<Key, Pair<String, Int>>()

        fun addStack(stack: ItemStack, nested: Boolean) {
            if (stack.isEmpty) return
            val id = BuiltInRegistries.ITEM.getKey(stack.item).toString()
            val name = stack.hoverName.string
            val key = Key(id, nested)
            val prev = counts[key]
            counts[key] = (prev?.first ?: name) to ((prev?.second ?: 0) + stack.count)

            stack.get(DataComponents.CONTAINER)?.nonEmptyItemCopyStream()?.forEach { addStack(it, true) }
            stack.get(DataComponents.BUNDLE_CONTENTS)?.let { bundle ->
                for (inner in PlatformCompat.bundleItemCopies(bundle)) {
                    addStack(inner, true)
                }
            }
        }

        for (slot in screen.menu.slots) {
            if (slot.container === playerInventory) continue
            addStack(slot.item, false)
        }

        val entries = counts.map { (key, value) ->
            StoredItemEntry(
                itemId = key.itemId,
                displayName = value.first,
                count = value.second,
                inNestedContainer = key.nested
            )
        }

        StashIndex.upsertContainer(target.dimension, target.pos1, target.pos2, target.containerType, entries)
    }

    private fun isTrackableMenu(menu: AbstractContainerMenu): Boolean =
        menu is ChestMenu ||
            menu is ShulkerBoxMenu ||
            menu is HopperMenu ||
            menu is DispenserMenu ||
            menu is AbstractFurnaceMenu ||
            menu is CrafterMenu

    private fun isTrackableContainer(level: Level, pos: BlockPos, state: BlockState): Boolean {
        val block = state.block
        // Ender chests are player-bound rather than world-location-bound
        if (block is EnderChestBlock) return false
        if (block is ChestBlock ||
            block is BarrelBlock ||
            block is ShulkerBoxBlock ||
            block is AbstractFurnaceBlock ||
            block is HopperBlock ||
            block is DispenserBlock ||
            block is CrafterBlock
        ) {
            return true
        }
        return level.getBlockEntity(pos) is BaseContainerBlockEntity
    }

    private fun resolveDoubleChestOtherHalf(pos: BlockPos, state: BlockState): BlockPos? {
        if (state.block !is ChestBlock || !state.hasProperty(ChestBlock.TYPE)) return null
        if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null
        return pos.relative(ChestBlock.getConnectedDirection(state))
    }
}
