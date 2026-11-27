package io.github.slhjhhhh.stashpulse.compat

import com.terraformersmc.modmenu.api.ConfigScreenFactory
import com.terraformersmc.modmenu.api.ModMenuApi
import io.github.slhjhhhh.stashpulse.ui.StashConfigScreen

object StashPulseModMenu : ModMenuApi {
    override fun getModConfigScreenFactory(): ConfigScreenFactory<*> =
        ConfigScreenFactory { parent -> StashConfigScreen(parent) }
}
