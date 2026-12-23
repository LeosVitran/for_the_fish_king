# Changelog

All notable changes to **For the Fish King! (《为了鱼王！》)** are documented here.

## [1.0.0-forge-1.20.1] - 2026-12-23

### Ported to Minecraft 1.20.1 Forge
- Full feature-parity port to **Minecraft 1.20.1 (Forge 47.3.0 / Java 17)**, including:
  - `GuiGraphics`-based Top-Center Catch Decision Banner, Specimen Inspect HUD, Fishing Journal Screen, Specimen Case Screen, and Specimen Item Decorator.
  - Block atlas stitching via `assets/minecraft/atlases/blocks.json` and native `minecraft:cherry_planks` Cherry Specimen Mount recipe.
  - Forge `SimpleChannel` networking, ItemStack NBT `SpecimenData` & `SpecimenCaseMenu` storage, and death-persistent `JournalStorage` (`PlayerEvent.Clone`).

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
