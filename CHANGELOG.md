# Changelog

All notable changes to **For the Fish King! (《为了鱼王！》)** are documented here.

## [1.1.0 Forge fixes]

### Fixed
- Run the catch listener at `LOWEST` so other listeners can update drops first. Roll standard fishing loot once per retrieve. Share the result across instant and delayed catches, use the event's final fish and imported size, and keep the rest of a stack.
- Bind bait to the bite and apply its bonus only when that type is available at settlement.
- Wait for the server's catch result before showing a reward. Block held-use recasts, end sessions when hooks disappear, and allow short lines to survive the opening pull.
- Use a single block interaction for aquarium changes. Validate the open menu, controller, access, reach and selected fish before extraction.
- Align baked fish models with their movement, require turning space, keep unsuitable residents retrievable after tank changes, and guard irreversible bucket conversions.

### Changed
- Update both sides to network protocol 4. Continuous release now ends a fight after 30 seconds by default (`reelingIdleSeconds`).
- Stagger aquarium scans, avoid reading unloaded chunks, cache swim bounds and invalidate model caches on reload. Restore the previous shadow setting after entity rendering.
- Keep third-party rod visuals by default. Configure `dynamicRod` and `dynamicModdedRods` independently of reeling.
- Sync changed journal entries after a catch. Leaderboards explicitly cover online players.
- Accept explicit fish specs without a separate fish tag. Log conflicting definitions and resolve aliases deterministically.

## [1.1.0]

### Added
- Server-authoritative reeling with tension, stamina, fish behavior and configurable automatic compatibility.
- Live catches, fish bags, aquarium controllers, management, feeding and swimming fish.
- Dynamic first-person rod and line rendering.

## [1.0.0] - 2026-12-23

### Added
- **Core Fishing & Split-Flow System**:
  - Server-authoritative `ItemFishedEvent` interception (`EventPriority.LOW` for Stardew Fishing compatibility) with anti-duplication `PendingCatchManager` (one-time `catchId` + UUID tokens, safe timeout/disconnect/death/recast/shutdown fallback).
  - Non-skewed realistic length & weight distribution ($W = k \cdot L^3 \cdot (1+\epsilon)$) with 5 size tiers (`Tiny`, `Common`, `Large`, `Giant`, `Fish King`) and subtle big-fish bite pre-cues.
  - Prominent top-center catch decision banner supporting both instant one-tap hotkey (`K`, rebindable) and clickable chat/HUD buttons, plus 3 client decision modes (`SMART_PROMPT`, `ALWAYS_PROMPT`, `AUTO_TROPHY_ONLY`).
- **Universal 4-Level 3D Wall Trophy Renderer**:
  - Level 1 live 3D living-entity trophy rendering (Vanilla + GeckoLib compatible) with 5-stage automatic entity discovery and one-time true 3D vertex-mesh bounds probing.
  - Unified physical metric ruler (`100 cm = 1.0 block`) across every species and rendering tier.
  - 4 bespoke vanilla 3D fish models + 5 universal Blockbench 3D templates for entity-less fishing mods.
  - 155 built-in cross-mod `fish_specs` spanning 7 major 1.21.1 ecosystems (`BetterVannilaFishes`, `Nether Depths Upgrade`, `Aquamirae`, `Aquaculture 2`, `Hybrid Aquatic`, `Tide`, `Fish of Thieves`).
  - Distance-based LOD (`entityTrophyLodDistance`) and per-entity caching for smooth 50+ specimen trophy halls.
- **Universal Coloration & Morph Variant System**:
  - Everyday natural colorations (`Silver`, `Azure`, `Verdant`, `Amber`, `Coral`, `Indigo`, `Bronze`, `Original`), rare realistic morphs (`Plump`, `Slender`, `Crimson`, `Albino`, `Melanistic`, `Golden`), and ultra-rare fantasy morphs (`Starlight`, `Abyssal`, `Celestial`) working across both 3D wall mounts and inventory specimen icons.
- **Progression, Plaques & Multiplayer Tools**:
  - 8 material tiers of wall specimen mounts (5 woods, Polished Blackstone, Oxidized Copper, and Gilded Fish King Throne with dynamically elevated royal crown).
  - Persistent 2-panel **Fish King Journal** tracking Longest & Heaviest dual records, species stats, and discovered variants, plus `/fishking stats` and `/fishking leaderboard [length|weight]`.
  - **Trophy Bait** & **Fish King Royal Bait**, and an anti-dupe 18-slot **Portable Specimen Case**.
  - Full `zh_cn` and `en_us` localization.
