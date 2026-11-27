# StashPulse

**Client-side container memory & instant item search for Minecraft Fabric (26.1 – 26.3).**

Stop opening 20 chests on your base just to find a stack of redstone. **StashPulse** remembers the contents of chests, double chests, barrels, shulker boxes, hoppers, and furnaces that *you* open — completely client-side, fair, and server-friendly — and lets you find any item in a single keystroke.

---

## Features

- **100% Client-Side & Server-Safe:** Only indexes containers you legitimately open. Works on any singleplayer world or multiplayer SMP server without requiring server-side installation.
- **Instant Search UI (`G`):** Open a sleek search overlay, type any item name (or registry ID), and press `Enter` or click a row to pulse every matching container nearby.
- **Quick-Search Hovered Item (`K`):** Hover over any item in your inventory or a container and press `K` to immediately highlight all chests containing that item.
- **Nested Shulker & Bundle Support:** Automatically indexes items stored *inside* Shulker Boxes and Bundles inside your chests.
- **Double Chest Aware:** Properly merges both halves of double chests into a single unified highlight.
- **Glowing 3D Pulse & HUD Banner:**
  - Smooth pulsing 3D outline & fill (optional through-walls visibility)
  - Floating 3D quantity & distance labels (`×64 (12m)`)
  - Subtle rising sparkle particles & soft amethyst chime
  - Compact top-center HUD banner with live directional arrow (`↑ ↗ → ↘ ↓ ↙ ← ↖`) to the nearest matching chest
- **Self-Healing Per-World Index:** Automatically saves per world/server in `config/stashpulse/worlds/` and cleans up broken containers.
- **Built-In Settings Screen + Mod Menu Support:** Customize pulse color (Cyan, Emerald, Amber, Rose, Violet), radius (16–256m), duration (5–60s), through-walls toggle, particles, sounds, and more.

---

## Requirements

- **Minecraft:** `26.1`, `26.2`, or `26.3`
- **Loader:** Fabric Loader `0.20.1+`
- **Java:** Java `25+`
- **Required Mods:**
  - [Fabric API](https://modrinth.com/mod/fabric-api)
  - [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)
- **Optional:** [Mod Menu](https://modrinth.com/mod/modmenu) (you can also open settings directly via the `⚙` button inside the search screen)

---

## Building from Source

This project uses **Kotlin**, **Java 25**, **Fabric Loom**, and **Stonecutter** to build for `26.1`, `26.2`, and `26.3` from one codebase:

```bash
./gradlew buildAllVersions
```

Built JARs will be output to `versions/<mc_version>/build/libs/`.

---

## License

Licensed under the [GNU Lesser General Public License v3.0 (LGPL-3.0)](LICENSE).
