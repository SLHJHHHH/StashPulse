package io.github.slhjhhhh.stashpulse

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.BundleContents

object PlatformCompat {
    fun currentScreen(client: Minecraft): Screen? {
        //? if >=26.2 {
        return client.gui.screen()
        //?} else {
        /*return client.screen*/
        //?}
    }

    fun setScreen(client: Minecraft, screen: Screen?) {
        //? if >=26.2 {
        client.gui.setScreen(screen)
        //?} else {
        /*client.setScreen(screen)*/
        //?}
    }

    fun sendActionBar(client: Minecraft, message: Component) {
        client.player?.sendOverlayMessage(message)
    }

    fun bundleItemCopies(contents: BundleContents): List<ItemStack> {
        //? if >=26.3 {
        return contents.itemCopies().toList()
        //?} else {
        /*return contents.itemCopyStream().toList()*/
        //?}
    }
}
