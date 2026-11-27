package io.github.slhjhhhh.stashpulse

import com.mojang.blaze3d.platform.InputConstants
import io.github.slhjhhhh.stashpulse.config.StashPulseConfig
import io.github.slhjhhhh.stashpulse.mixin.AbstractContainerScreenAccessor
import io.github.slhjhhhh.stashpulse.render.PulseRenderer
import io.github.slhjhhhh.stashpulse.render.SearchHudOverlay
import io.github.slhjhhhh.stashpulse.storage.StashIndex
import io.github.slhjhhhh.stashpulse.tracker.ContainerTracker
import io.github.slhjhhhh.stashpulse.ui.StashSearchScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.minecraft.client.KeyMapping
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import org.slf4j.LoggerFactory

object StashPulseClient : ClientModInitializer {
    const val MOD_ID = "stashpulse"
    val LOGGER = LoggerFactory.getLogger(MOD_ID)

    private lateinit var openSearchKey: KeyMapping
    private lateinit var quickSearchKey: KeyMapping
    private lateinit var clearPulseKey: KeyMapping

    override fun onInitializeClient() {
        StashPulseConfig.load()

        val category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"))
        openSearchKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping(
                "key.stashpulse.open_search",
                InputConstants.KEY_G,
                category
            )
        )
        quickSearchKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping(
                "key.stashpulse.quick_search",
                InputConstants.KEY_K,
                category
            )
        )
        clearPulseKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping(
                "key.stashpulse.clear_pulse",
                InputConstants.UNKNOWN.value,
                category
            )
        )

        UseBlockCallback.EVENT.register { player, level, hand, hitResult ->
            ContainerTracker.onUseBlock(player, level, hand, hitResult)
        }

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            ContainerTracker.onClientTick(client)
            PulseRenderer.onClientTick(client)

            while (openSearchKey.consumeClick()) {
                if (client.level != null && PlatformCompat.currentScreen(client) == null) {
                    PlatformCompat.setScreen(client, StashSearchScreen())
                }
            }
            while (clearPulseKey.consumeClick()) {
                PulseRenderer.clear()
            }
        }

        // Quick-search hovered item inside any inventory/container screen
        ScreenEvents.AFTER_INIT.register { client, screen, _, _ ->
            if (screen is AbstractContainerScreen<*>) {
                ScreenKeyboardEvents.beforeKeyPress(screen).register { _, keyEvent ->
                    if (quickSearchKey.matches(keyEvent)) {
                        val hoveredSlot = (screen as AbstractContainerScreenAccessor).`stashpulse$getHoveredSlot`()
                        val stack = hoveredSlot?.item
                        if (stack != null && !stack.isEmpty) {
                            val itemId = BuiltInRegistries.ITEM.getKey(stack.item).toString()
                            val displayName = stack.hoverName.string
                            PlatformCompat.setScreen(client, null)
                            PulseRenderer.triggerSearchByItem(client, itemId, displayName)
                        }
                    }
                }
            }
        }

        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            PulseRenderer.clear()
            StashIndex.onDisconnect()
        }

        HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath(MOD_ID, "search_banner"),
            SearchHudOverlay
        )

    }
}
