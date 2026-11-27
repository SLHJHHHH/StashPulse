package io.github.slhjhhhh.stashpulse.storage

import com.google.gson.GsonBuilder
import io.github.slhjhhhh.stashpulse.StashPulseClient
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.Vec3
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object StashIndex {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "StashPulse-IO").apply { isDaemon = true }
    }

    private val worldsDir: Path
        get() = FabricLoader.getInstance().configDir.resolve(StashPulseClient.MOD_ID).resolve("worlds")

    private val records = ConcurrentHashMap<String, ContainerRecord>()
    @Volatile
    private var currentWorldKey: String? = null

    private fun canonicalOrder(pos1: BlockPos, pos2: BlockPos?): Pair<BlockPos, BlockPos?> {
        if (pos2 == null || pos1 == pos2) return pos1 to null
        val cmp = compareValuesBy(pos1, pos2, BlockPos::getX, BlockPos::getY, BlockPos::getZ)
        return if (cmp <= 0) pos1 to pos2 else pos2 to pos1
    }

    private fun canonicalKey(dimension: String, pos1: BlockPos, pos2: BlockPos?): String {
        val (a, b) = canonicalOrder(pos1, pos2)
        return if (b != null) {
            "$dimension|${a.x},${a.y},${a.z}|${b.x},${b.y},${b.z}"
        } else {
            "$dimension|${a.x},${a.y},${a.z}"
        }
    }

    private fun resolveWorldKey(client: Minecraft): String? {
        val serverData = client.currentServer
        if (serverData != null) {
            return "mp_" + serverData.ip.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        }
        val integrated = client.singleplayerServer
        if (integrated != null) {
            return "sp_" + integrated.worldData.levelName.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        }
        return null
    }

    fun ensureLoaded(client: Minecraft) {
        val worldKey = resolveWorldKey(client) ?: return
        if (worldKey == currentWorldKey) return
        loadWorld(worldKey)
    }

    fun onDisconnect() {
        saveAsync()
        records.clear()
        currentWorldKey = null
    }

    private fun loadWorld(worldKey: String) {
        records.clear()
        currentWorldKey = worldKey
        val file = worldsDir.resolve("$worldKey.json")
        if (!Files.exists(file)) return
        try {
            val parsed = gson.fromJson(Files.readString(file), WorldStashFile::class.java) ?: return
            for (rec in parsed.containers) {
                records[canonicalKey(rec.dimension, rec.primaryPos(), rec.secondaryPos())] = rec
            }
        } catch (e: Exception) {
            StashPulseClient.LOGGER.warn("Failed to load StashPulse index for '$worldKey'", e)
        }
    }

    fun upsertContainer(
        dimension: String,
        pos1: BlockPos,
        pos2: BlockPos?,
        containerType: String,
        items: List<StoredItemEntry>
    ) {
        records.entries.removeIf { (_, existing) ->
            existing.dimension == dimension &&
                (existing.matchesPos(pos1) || (pos2 != null && existing.matchesPos(pos2)))
        }

        if (items.isNotEmpty()) {
            val (first, second) = canonicalOrder(pos1, pos2)
            records[canonicalKey(dimension, first, second)] = ContainerRecord(
                x = first.x,
                y = first.y,
                z = first.z,
                secondX = second?.x,
                secondY = second?.y,
                secondZ = second?.z,
                dimension = dimension,
                containerType = containerType,
                updatedAt = System.currentTimeMillis(),
                items = items
            )
        }
        saveAsync()
    }

    fun removeAt(dimension: String, pos: BlockPos): Boolean {
        val removed = records.entries.removeIf { (_, existing) ->
            existing.dimension == dimension && existing.matchesPos(pos)
        }
        if (removed) saveAsync()
        return removed
    }

    fun clearCurrentWorld() {
        records.clear()
        saveAsync()
    }

    fun containerCountInDimension(dimension: String): Int =
        records.values.count { it.dimension == dimension }

    fun searchByQuery(query: String, dimension: String, origin: Vec3, maxRadius: Int): List<SearchMatch> {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return emptyList()
        return searchContainers(dimension, origin, maxRadius) { matchesTokens(it, tokens) }
    }

    fun searchByExactItemId(itemId: String, dimension: String, origin: Vec3, maxRadius: Int): List<SearchMatch> =
        searchContainers(dimension, origin, maxRadius) { it.itemId == itemId }

    fun aggregateItems(
        query: String,
        dimension: String,
        origin: Vec3,
        maxRadius: Int
    ): List<AggregatedItemSummary> {
        val tokens = tokenize(query)
        val hasRadiusLimit = maxRadius > 0
        val maxDistSq = maxRadius.toDouble() * maxRadius.toDouble()

        class Acc(
            val itemId: String,
            val displayName: String,
            var totalCount: Int = 0,
            var containerCount: Int = 0,
            var nearestDistSq: Double = Double.MAX_VALUE
        )

        val map = LinkedHashMap<String, Acc>()
        for (rec in records.values) {
            if (rec.dimension != dimension) continue
            val distSq = rec.boundingBox().center.distanceToSqr(origin)
            if (hasRadiusLimit && distSq > maxDistSq) continue

            val seenInContainer = HashSet<String>()
            for (entry in rec.items) {
                if (tokens.isNotEmpty() && !matchesTokens(entry, tokens)) continue
                val acc = map.getOrPut(entry.itemId) { Acc(entry.itemId, entry.displayName) }
                acc.totalCount += entry.count
                if (seenInContainer.add(entry.itemId)) acc.containerCount++
                if (distSq < acc.nearestDistSq) acc.nearestDistSq = distSq
            }
        }

        return map.values
            .map { AggregatedItemSummary(it.itemId, it.displayName, it.totalCount, it.containerCount, it.nearestDistSq) }
            .sortedWith(compareBy<AggregatedItemSummary> { it.nearestDistanceSq }.thenByDescending { it.totalCount })
    }

    private fun searchContainers(
        dimension: String,
        origin: Vec3,
        maxRadius: Int,
        predicate: (StoredItemEntry) -> Boolean
    ): List<SearchMatch> {
        val hasRadiusLimit = maxRadius > 0
        val maxDistSq = maxRadius.toDouble() * maxRadius.toDouble()
        val matches = mutableListOf<SearchMatch>()
        for (rec in records.values) {
            if (rec.dimension != dimension) continue
            val distSq = rec.boundingBox().center.distanceToSqr(origin)
            if (hasRadiusLimit && distSq > maxDistSq) continue

            val matched = rec.items.filter(predicate)
            if (matched.isNotEmpty()) {
                matches.add(SearchMatch(rec, matched.sumOf { it.count }, matched, distSq))
            }
        }
        return matches.sortedBy { it.distanceSq }
    }

    private fun tokenize(query: String): List<String> =
        query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun matchesTokens(entry: StoredItemEntry, tokens: List<String>): Boolean {
        val nameLower = entry.displayName.lowercase()
        val idLower = entry.itemId.lowercase().substringAfter(':')
        return tokens.all { token -> nameLower.contains(token) || idLower.contains(token) }
    }

    private fun saveAsync() {
        val worldKey = currentWorldKey ?: return
        val snapshot = WorldStashFile(containers = records.values.toList())
        ioExecutor.execute {
            try {
                Files.createDirectories(worldsDir)
                Files.writeString(worldsDir.resolve("$worldKey.json"), gson.toJson(snapshot))
            } catch (e: Exception) {
                StashPulseClient.LOGGER.warn("Failed to save StashPulse index for '$worldKey'", e)
            }
        }
    }
}
