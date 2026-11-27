package io.github.slhjhhhh.stashpulse.ui

import com.mojang.blaze3d.platform.InputConstants
import io.github.slhjhhhh.stashpulse.PlatformCompat
import io.github.slhjhhhh.stashpulse.config.StashPulseConfig
import io.github.slhjhhhh.stashpulse.render.PulseRenderer
import io.github.slhjhhhh.stashpulse.storage.AggregatedItemSummary
import io.github.slhjhhhh.stashpulse.storage.StashIndex
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt
import kotlin.math.sqrt

class StashSearchScreen : Screen(Component.translatable("stashpulse.screen.search.title")) {
    private lateinit var searchBox: EditBox
    private var results: List<AggregatedItemSummary> = emptyList()
    private var scrollOffset: Int = 0
    private var selectedIndex: Int = 0

    private var contentX = 0
    private var contentW = 280
    private var listTop = 0
    private var listBottom = 0
    private val rowHeight = 22

    override fun init() {
        contentW = (width - 48).coerceIn(220, 300)
        contentX = (width - contentW) / 2
        val searchY = 36
        val settingsW = 68

        searchBox = EditBox(font, contentX, searchY, contentW - settingsW - 4, 20, Component.translatable("stashpulse.screen.search.placeholder"))
        searchBox.setHint(Component.translatable("stashpulse.screen.search.placeholder"))
        searchBox.setResponder(::refreshResults)
        addRenderableWidget(searchBox)
        setInitialFocus(searchBox)

        addRenderableWidget(
            Button.builder(Component.translatable("stashpulse.screen.search.settings")) {
                PlatformCompat.setScreen(Minecraft.getInstance(), StashConfigScreen(this))
            }.bounds(contentX + contentW - settingsW, searchY, settingsW, 20).build()
        )

        listTop = searchY + 28
        listBottom = (height - 44).coerceAtLeast(listTop + rowHeight * 2)

        val btnY = listBottom + 10
        val halfW = (contentW - 6) / 2
        addRenderableWidget(
            Button.builder(Component.translatable("stashpulse.screen.search.clear_pulse")) {
                PulseRenderer.clear()
                onClose()
            }.bounds(contentX, btnY, halfW, 20).build()
        )
        addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE) { onClose() }
                .bounds(contentX + halfW + 6, btnY, contentW - halfW - 6, 20)
                .build()
        )

        refreshResults("")
    }

    private fun refreshResults(query: String) {
        val client = Minecraft.getInstance()
        val player = client.player ?: return
        val level = client.level ?: return
        val dim = level.dimension().identifier().toString()
        results = StashIndex.aggregateItems(query, dim, player.position(), StashPulseConfig.current.searchRadiusBlocks)
        scrollOffset = 0
        selectedIndex = 0
    }

    private fun visibleRowCount(): Int = ((listBottom - listTop - 4) / rowHeight).coerceAtLeast(1)

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick)

        val dim = Minecraft.getInstance().level?.dimension()?.identifier()?.toString().orEmpty()
        val containerCount = StashIndex.containerCountInDimension(dim)
        val header = Component.literal("${title.string}  •  ")
            .append(Component.translatable("stashpulse.screen.search.indexed", containerCount))
        graphics.centeredText(font, header, width / 2, 16, 0xFFFFFFFF.toInt())

        graphics.fill(contentX, listTop, contentX + contentW, listBottom, 0x80000000.toInt())
        graphics.outline(contentX, listTop, contentW, listBottom - listTop, 0xFF808080.toInt())

        if (results.isEmpty()) {
            val emptyMsg = if (containerCount == 0) {
                Component.translatable("stashpulse.screen.search.empty_index")
            } else {
                Component.translatable("stashpulse.screen.search.no_matches")
            }
            graphics.centeredText(
                font,
                emptyMsg,
                contentX + contentW / 2,
                (listTop + listBottom) / 2 - 4,
                0xFFA0A0A0.toInt()
            )
            return
        }

        val visible = visibleRowCount()
        val maxOffset = (results.size - visible).coerceAtLeast(0)
        scrollOffset = scrollOffset.coerceIn(0, maxOffset)

        val rowLeft = contentX + 2
        val rowRight = contentX + contentW - 2

        for (i in 0 until visible) {
            val idx = scrollOffset + i
            if (idx >= results.size) break
            val item = results[idx]
            val rowY = listTop + 2 + i * rowHeight
            val hovered = mouseX in rowLeft..rowRight && mouseY in rowY until (rowY + rowHeight)
            val selected = idx == selectedIndex

            if (hovered) {
                graphics.fill(rowLeft, rowY, rowRight, rowY + rowHeight, 0x55FFFFFF)
            } else if (selected) {
                graphics.fill(rowLeft, rowY, rowRight, rowY + rowHeight, 0x33FFFFFF)
            }

            graphics.item(PulseRenderer.resolveIconStack(item.itemId), rowLeft + 4, rowY + 3)

            val dist = sqrt(item.nearestDistanceSq).roundToInt()
            val meta = "×${item.totalCount} • ${item.containerCount}c • ${dist}m"
            val metaW = font.width(meta)

            val maxNameW = ((rowRight - rowLeft) - metaW - 38).coerceAtLeast(40)
            val displayName = font.plainSubstrByWidth(item.displayName, maxNameW)
            graphics.text(font, displayName, rowLeft + 24, rowY + 7, 0xFFFFFFFF.toInt(), true)
            graphics.text(font, meta, rowRight - 6 - metaW, rowY + 7, 0xFFC0C0C0.toInt(), false)
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, isDoubleClick: Boolean): Boolean {
        val mx = event.x().toInt()
        val my = event.y().toInt()
        val rowLeft = contentX + 2
        val rowRight = contentX + contentW - 2

        if (mx in rowLeft..rowRight && my in (listTop + 2) until listBottom && results.isNotEmpty()) {
            val rowIdx = scrollOffset + (my - (listTop + 2)) / rowHeight
            if (rowIdx in results.indices) {
                selectAndPulse(results[rowIdx])
                return true
            }
        }
        return super.mouseClicked(event, isDoubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (results.isNotEmpty()) {
            val maxOffset = (results.size - visibleRowCount()).coerceAtLeast(0)
            scrollOffset = (scrollOffset - scrollY.roundToInt()).coerceIn(0, maxOffset)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            if (results.isNotEmpty() && selectedIndex in results.indices) {
                selectAndPulse(results[selectedIndex])
            } else if (searchBox.value.isNotBlank()) {
                PulseRenderer.triggerSearchByQuery(Minecraft.getInstance(), searchBox.value)
                onClose()
            }
            return true
        }
        if (key == InputConstants.KEY_DOWN && results.isNotEmpty()) {
            selectedIndex = (selectedIndex + 1).coerceAtMost(results.lastIndex)
            ensureSelectedVisible()
            return true
        }
        if (key == InputConstants.KEY_UP && results.isNotEmpty()) {
            selectedIndex = (selectedIndex - 1).coerceAtLeast(0)
            ensureSelectedVisible()
            return true
        }
        return super.keyPressed(event)
    }

    private fun ensureSelectedVisible() {
        val visible = visibleRowCount()
        if (selectedIndex < scrollOffset) {
            scrollOffset = selectedIndex
        } else if (selectedIndex >= scrollOffset + visible) {
            scrollOffset = selectedIndex - visible + 1
        }
    }

    private fun selectAndPulse(summary: AggregatedItemSummary) {
        PulseRenderer.triggerSearchByItem(Minecraft.getInstance(), summary.itemId, summary.displayName)
        onClose()
    }

    override fun isPauseScreen(): Boolean = false
}
