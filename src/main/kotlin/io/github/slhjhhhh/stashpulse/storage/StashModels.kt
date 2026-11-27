package io.github.slhjhhhh.stashpulse.storage

import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import kotlin.math.max
import kotlin.math.min

data class StoredItemEntry(
    val itemId: String,
    val displayName: String,
    val count: Int,
    val inNestedContainer: Boolean = false
)

data class ContainerRecord(
    val x: Int,
    val y: Int,
    val z: Int,
    val secondX: Int? = null,
    val secondY: Int? = null,
    val secondZ: Int? = null,
    val dimension: String,
    val containerType: String,
    val updatedAt: Long,
    val items: List<StoredItemEntry>
) {
    fun primaryPos(): BlockPos = BlockPos(x, y, z)

    fun secondaryPos(): BlockPos? =
        if (secondX != null && secondY != null && secondZ != null) BlockPos(secondX, secondY, secondZ) else null

    fun matchesPos(pos: BlockPos): Boolean =
        (pos.x == x && pos.y == y && pos.z == z) ||
            (secondX != null && pos.x == secondX && pos.y == secondY && pos.z == secondZ)

    fun boundingBox(): AABB {
        val minX = if (secondX != null) min(x, secondX) else x
        val minY = if (secondY != null) min(y, secondY) else y
        val minZ = if (secondZ != null) min(z, secondZ) else z
        val maxX = (if (secondX != null) max(x, secondX) else x) + 1
        val maxY = (if (secondY != null) max(y, secondY) else y) + 1
        val maxZ = (if (secondZ != null) max(z, secondZ) else z) + 1
        return AABB(
            minX.toDouble(), minY.toDouble(), minZ.toDouble(),
            maxX.toDouble(), maxY.toDouble(), maxZ.toDouble()
        )
    }

    fun centerPos(): BlockPos {
        val cx = if (secondX != null) (x + secondX) / 2 else x
        val cy = if (secondY != null) (y + secondY) / 2 else y
        val cz = if (secondZ != null) (z + secondZ) / 2 else z
        return BlockPos(cx, cy, cz)
    }
}

data class SearchMatch(
    val record: ContainerRecord,
    val matchedCount: Int,
    val matchedItems: List<StoredItemEntry>,
    val distanceSq: Double
)

data class AggregatedItemSummary(
    val itemId: String,
    val displayName: String,
    val totalCount: Int,
    val containerCount: Int,
    val nearestDistanceSq: Double
)

data class WorldStashFile(
    val formatVersion: Int = 1,
    val containers: List<ContainerRecord> = emptyList()
)
