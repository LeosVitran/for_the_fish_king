# 《为了鱼王！》（For the Fish King!）全平台发布文案合集

> 可直接复制粘贴至 **Modrinth**、**CurseForge** 与 **MC百科（MCMOD）**，已针对各平台排版习惯与玩家关注点分别定制。

---

## 一、Modrinth 发布文案（English · Markdown）

### Short Summary（简介栏，限 100~200 字符）
> Universal 3D fish specimen & trophy hall framework! Catch true-scale fish across vanilla & modded fish packs, roll natural colorations & mythic morphs, and mount real 3D models on wall plaques.

### Full Description（正文 Markdown）

```markdown
# For the Fish King!

**For the Fish King!** is a pure, non-invasive **Universal 3D Fish Specimen & Trophy Hall Framework** for **Minecraft 1.21.1 (NeoForge)**.

Instead of polluting your modpack's fishing loot tables or forcing intrusive minigames, it elevates **every vanilla and modded fish** you catch into a rewarding trophy-hunting loop — complete with **true 1:1 physical metric lengths (`100 cm = 1.0 block`)**, **universal fish colorations & ultra-rare mythic morphs**, **zero-clutter inventory splitting**, and **stunning 3D wall trophy mounts** powered directly by each mod's native 3D models!

---

## Why For the Fish King!?

- **Solve "Fish Sizes vs. Inventory Clutter" Forever**: When you land a fish, a sleek top-center banner lets you press **`K`** (rebindable) or click to **Keep as a 3D Specimen** — or simply ignore it / cast again to automatically **Fillet** it into a normal stackable fish for cooking and recipes.
- **Universal 3D Living-Entity Trophy Renderer (GeckoLib Ready!)**: Automatically discovers and renders the real 3D living entity models of popular fish mods (**BetterVannilaFishes**, **Nether Depths Upgrade**, **Aquamirae**, **Hybrid Aquatic**, **Fish of Thieves**, **Tide**, and more) frozen cleanly in side profile on your wall plaques — plus **5 bespoke Blockbench 3D templates** for entity-less fishing mods like **Aquaculture 2**.
- **True 1:1 Metric Wall Scaling (`100 cm = 1.0 block`)**: Every fish species is automatically measured from its real 3D mesh bounds once per session. A `100 cm` fish is **always 1.0 block nose-to-tail**, whether it's a Vanilla Cod, a BetterVannilaFishes Tuna, or a Nether lava fish — and a `300 cm` Fish King stretches dramatically across 3 blocks of your trophy hall!
- **Universal Colorations & Ultra-Rare Mythic Morphs**: Every caught fish rolls a coloration/morph visible on both **inventory icons** and **3D wall mounts**:
  - **Everyday Natural Hues (~77% + Original)**: *Silver, Azure, Verdant, Amber, Coral, Indigo, Bronze* — no two catches feel like identical clones.
  - **Rare Realistic Morphs (~12.5%)**: *Plump (+20% weight & wider body), Slender, Crimson, Albino, Melanistic, Golden*.
  - **Ultra-Rare Mythic Morphs (~0.5%, ~1 in 200)**: **✦ Starlight**, **✦ Abyssal**, **✦ Celestial** — featuring animated ethereal tints, soft emissive glow, subtle outer-rim sparkles, and optional server-wide announcements.

---

## Progression, Plaques & Multiplayer

- **8 Tiers of 3D Specimen Mounts**: Oak, Spruce, Dark Oak, Cherry, Mangrove, Polished Blackstone, Oxidized Copper, and the prestige **★ Gilded Fish King Throne** (its golden ruby crown dynamically elevates above even colossal Fish Kings!).
- **Fish King Journal**: A persistent 2-panel book GUI tracking every discovered vanilla & modded species, catch counts, Fish King counts, discovered morphs, and **separate Longest (cm) & Heaviest (g/kg) personal records** (kept on death).
- **Trophy Bait & ★ Fish King Royal Bait**: Auto-consumed from inventory or offhand only when landing an actual fish (never wasted on junk or misses).
- **Portable Specimen Case (18 Slots)**: Safely carry unstackable specimens on long fishing trips with full anti-dupe slot locking.
- **Multiplayer Leaderboards**: `/fishking stats`, `/fishking leaderboard length`, `/fishking leaderboard weight`.
- **Multiplayer & Performance Hardened**: Server-authoritative one-time catch tokens prevent duplication on disconnect, death, recast, or timeout; configurable **Entity Trophy LOD distance** keeps 50+ specimen trophy halls silky smooth.

---

## Built-in Mod Compatibility (155 Pre-configured Specs)

Works out of the box with:
- **BetterVannilaFishes** *(70+ specs · GeckoLib 3D living-entity rendering)*
- **Nether Depths Upgrade** *(11 lava fish specs · 3D living-entity rendering)*
- **Aquamirae** *(Spinefish · 3D living-entity rendering)*
- **Aquaculture 2** *(26 specs · mapped to 5 Blockbench 3D fish templates)*
- **Hybrid Aquatic** *(18 specs · 3D living-entity rendering)*
- **Tide** *(15 specs + configurable length-component coexistence policy)*
- **Fish of Thieves** *(10 specs · 3D living-entity rendering)*
- **Stardew Fishing** *(runs at `EventPriority.LOW` — minigame plays first, then trophy split triggers seamlessly!)*
- **Jade / WTHIT** *(optional auto-yield for crosshair inspect HUD)*
- **Sodium / Iris** *(100% shader & vertex-buffer compatible)*

Any unlisted modded fish tagged `#minecraft:fishes` or `#c:foods/raw_fish` is automatically supported via zero-config entity discovery!

---

## For Modpack Makers (Datapack Support)

Customize length ranges, weight density, entity overrides, or render offsets for any mod via datapack:

`data/<namespace>/forthefishking/fish_specs/<mod_id>/<item_path>.json`

You can also use `#forthefishking:specimen_fish` and `#forthefishking:specimen_blacklist` item tags.

**Modpack Permission**: You are welcome to include **For the Fish King!** in any public or private modpack!
```

---

## 二、CurseForge 发布文案（English · Markdown）

### Summary（一句话简介）
> A universal 3D fish specimen & trophy hall framework for 1.21.1 NeoForge — true metric scaling, universal fish colorations & ultra-rare morphs, GeckoLib modded fish wall mounting, and zero inventory clutter.

### Description（正文 Markdown）

```markdown
# ★ For the Fish King! ★

**Turn every vanilla and modded fish into a true-to-scale 3D wall trophy — without clogging your inventory or touching your modpack's fishing loot tables!**

---

### 🎣 Core Highlights

1. **Instant Keep-or-Fillet Split Flow (Zero Inventory Clutter)**
   - Catch a fish → a prominent top-center banner appears without locking your mouse or interrupting combat.
   - Tap **`K`** (rebindable) or click to preserve it as an unstackable **3D Fish Specimen**, or keep fishing to let it auto-fillet into a normal stackable fish for cooking, Farmer's Delight recipes, and trading.
   - Three client modes: `SMART_PROMPT` (default — prompts on Large+, Personal Records, and Rare Morphs), `ALWAYS_PROMPT`, and `AUTO_TROPHY_ONLY`.

2. **True 1:1 Metric 3D Wall Mounting (`100 cm = 1.0 block`)**
   - Directly renders native 3D living entities from **BetterVannilaFishes**, **Nether Depths Upgrade**, **Aquamirae**, **Hybrid Aquatic**, **Fish of Thieves**, and **Tide** (including **GeckoLib** models!) via automatic 3D vertex bounds normalization.
   - Includes **4 bespoke vanilla 3D models** + **5 universal Blockbench 3D fish templates** for entity-less mods like **Aquaculture 2**.
   - Wall mounts expand their interaction & culling bounds along the wall plane while staying razor-thin (`0.20` blocks), so giant 3-block Fish Kings never block walkways or vanish when you turn your head.

3. **Universal Colorations + Rare Realistic & Ultra-Rare Mythic Morphs**
   - **Natural Colorations (~77%)**: *Silver, Azure, Verdant, Amber, Coral, Indigo, Bronze* — every fish feels unique on your trophy wall and in your inventory.
   - **Rare Realistic Morphs (~12.5%)**: *Plump (+20% weight!), Slender, Crimson, Albino, Melanistic, Golden*.
   - **Ultra-Rare Mythic Morphs (~0.5%)**: *✦ Starlight, ✦ Abyssal, ✦ Celestial* — rare collector jackpots with subtle glow, pulsing sheen, and server broadcasts.

4. **Built for Long-Term Survival & Multiplayer Servers**
   - **8 Specimen Mount Plaques**: Oak, Spruce, Dark Oak, Cherry, Mangrove, Polished Blackstone, Oxidized Copper, and the **★ Gilded Fish King Throne** (with a dynamically elevated ruby crown that rises above giant fish!).
   - **Fish King Journal**: Tracks every species, discovered morphs, and dual **Longest (cm)** & **Heaviest (g/kg)** records.
   - **Trophy Bait & Fish King Royal Bait** + **18-Slot Portable Specimen Case**.
   - **Leaderboard Commands**: `/fishking stats` & `/fishking leaderboard [length|weight]`.
   - **Dedicated-Server & Anti-Dupe Hardened** + **Configurable LOD Distance** for 50+ specimen walls.

---

### 🤝 Recommended Modpack Pairings
- **Stardew Fishing** *(Recommended! Play the fishing minigame first, then keep or fillet your trophy!)*
- **BetterVannilaFishes** / **Nether Depths Upgrade** / **Aquamirae** / **Aquaculture 2** / **Hybrid Aquatic** / **Tide** / **Fish of Thieves**
- **Sodium** / **Iris** / **Jade** / **WTHIT** / **JEI** / **EMI**

---

### 📦 Modpack & Server Permissions
- **Modpacks**: Fully permitted in any CurseForge, Modrinth, or private modpack!
- **Datapacks**: Fully data-driven via `data/<ns>/forthefishking/fish_specs/<modid>/<fish>.json` and `#forthefishking:specimen_fish` / `#forthefishking:specimen_blacklist` tags.
- **Requirement**: Minecraft **1.21.1** + **NeoForge 21.1+**. No required library dependencies!
```

---

## 三、MC百科（MCMOD）词条与发布文案（中文）

### 模组简介（顶部摘要）
> **《为了鱼王！》（For the Fish King!）** 是一款面向 Minecraft 1.21.1（NeoForge）的**通用 3D 鱼类实体标本与鱼王展厅框架模组**。  
> 本模组坚持**不污染整合包原版/他模鱼池、不强迫拉条小游戏**的低侵入理念，自动将原版及主流钓鱼/海洋模组的鱼类纳入**真实公制体长（100cm = 1 格）、全鱼种自然体色与极稀有奇幻品相、钓起即分流（标本 / 可堆叠食材）以及 3D 立体挂墙展厅**体系。

### 模组特色与核心玩法

#### 1. 钓起即分流：告别「鱼带尺寸塞爆背包」
- 钓起鱼类时，屏幕**正上方**会弹出非阻塞的醒目横幅卡片（不锁鼠标、不影响战斗躲怪）：
  - 按 **`K`** 键（可在按键设置中自由修改）或按 `T` 点击按钮：**制作标本**（获得不可堆叠的 3D 鱼类标本，永久记录体长、体重、评级、品相、钓手、群系与日期）。
  - 忽略倒计时（默认 8 秒）或直接再次甩杆：**自动宰杀入袋**，变回原版/对应模组的可堆叠普通生鱼，无缝兼容烹饪、农夫乐事切鱼与村民交易。
- 客户端配置提供三档策略：
  - `SMART_PROMPT`（推荐默认）：仅在钓到大型及以上、破纪录或稀有变种时弹窗，日常小鱼自动宰杀不打扰；
  - `ALWAYS_PROMPT`：每条鱼都弹窗询问；
  - `AUTO_TROPHY_ONLY`：仅自动保留鱼王、个人纪录与奇幻异变，其余自动宰杀。

#### 2. 四级万能 3D 挂墙渲染 & 真实公制比例尺（`100 cm = 1.0 格`）
- **原生调用他模 3D 活体模型（支持 GeckoLib）**：内置 5 步自动发现引擎（配置 → 同名实体 → 去前后缀实体 → 伴生刷怪蛋 → 伴生鱼桶），无需额外贴图包即可直接将 *BetterVannilaFishes*、*Nether Depths Upgrade*、*Aquamirae*、*Hybrid Aquatic*、*Fish of Thieves*、*Tide* 等模组的 3D 活体鱼静止挂载到墙上！
- **单次真实 3D 顶点网格测量**：彻底统一不同模组的模型比例——无论哪款模组的鱼，只要钓起长度为 **100 cm**，上墙后头尾实测均为严格 **1.0 格**；巨型鱼王可横跨 2~4 格墙面，视觉震撼力拉满。
- **原版精修 + 5 套兜底 3D 模板**：内置原版 4 鱼专属 3D 模型与 5 套通用体型模板，为 *Aquaculture 2* 等无活体实体的纯物品钓鱼模组同样提供 3D 上墙展示。
- **动态贴墙碰撞箱 & 距离 LOD**：大鱼碰撞箱仅沿墙面水平/垂直扩展（厚度恒定 `0.20` 格不挡路），准星瞄准鱼头、鱼身、鱼尾均可弹出原生木纹鉴赏面板；内置可配置 LOD 距离（默认 `32` 格），单墙展示 50+ 标本依然流畅不掉帧。

#### 3. 全鱼种自然体色 + 稀有写实变种 + 极稀有奇幻异变
所有原版及模组鱼在钓起时都会赋予体色与品相属性，**背包图标与 3D 挂墙模型同步生效**：
- **常见自然色系（~77% + ~10% 原色）**：银鳞、碧青、翠绿、琥珀、珊瑚、深蓝、赤铜、原色 —— 同种鱼连钓多条也各有自然色差。
- **稀有写实变种（~12.5%，自动弹窗保护）**：
  - **肥硕**（体高/厚度更宽厚，**体重 +20%**，冲最重纪录利器）
  - **修长**（更纤长流线体态）
  - **赤霞**（朱红锦鳞）、**白化**（珍珠柔白覆色）、**墨影**（深炭黑化）、**黄金锦鳞**（暖金锦鲤质感）
- **极稀有奇幻异变（~0.5%，约 1/200 传家宝珍品）**：
  - **✦ 星辉虹彩**（`0.24%`）、**✦ 深渊虚空**（`0.18%`）、**✦ 神圣金芒**（`0.08%`）
  - 自带暗处自发光、脉动辉光、外沿星芒点缀与全服广播祝贺！

#### 4. 配套物品与多人竞技系统
| 物品 / 功能 | 说明 |
| :--- | :--- |
| **8 种材质标本底座** | 橡木、云杉、深色橡木、樱花、红树、磨制黑石、氧化铜，以及顶配 **★ 镀金鱼王座**（挂大鱼时皇冠自动抬升至鱼背上方不穿模，鱼王级触发皇冠星芒）。右键可翻转鱼头朝向，潜行右键安全取下。 |
| **鱼王钓鱼图鉴** | 右键翻阅双栏图鉴，独立记录每种鱼的**最长纪录 (cm)** 与 **最重纪录 (g/kg)**、累计捕获数、鱼王数与已发现品相，死亡不清空。 |
| **大鱼诱饵 / ★ 鱼王秘饵** | 放在背包或副手钓鱼时仅在钓上鱼时自动消耗 1 个（垃圾/跑鱼不浪费），提升大体型与稀有变种出率。 |
| **便携标本箱（18 格）** | 专门收纳不可堆叠的鱼类标本，自带持握槽防刷锁定，外出远征钓鱼必备。 |
| **多人排行榜指令** | `/fishking stats`（查看个人图鉴概览）<br>`/fishking leaderboard length`（全服最长鱼王榜）<br>`/fishking leaderboard weight`（全服最重鱼王榜） |

### 内置联动与兼容清单（内置 155 份跨模组配置）
- **强推黄金搭档**：**星露谷钓鱼（Stardew Fishing）**（本模组监听 `EventPriority.LOW`，先玩完小游戏再触发尺寸与标本分流，零冲突！）
- **直连 3D 活体鱼模组**：*BetterVannilaFishes*（70+ 鱼种）、*Nether Depths Upgrade*（11 种下界熔岩鱼）、*Aquamirae*、*Hybrid Aquatic*、*Fish of Thieves*、*Tide*（含防长度属性冲突策略配置）
- **模板 3D 适配**：*Aquaculture 2*（26 种鱼）
- **客户端优化与界面**：完美兼容 *Sodium*、*Iris* 光影、*Jade* / *WTHIT*（支持配置自动避让重复提示）、*JEI* / *EMI*
- **零门槛扩展**：任何未在列表中的模组鱼只要带 `#minecraft:fishes` 或 `#c:foods/raw_fish` 标签均可自动生效，亦支持通过数据包 `data/<ns>/forthefishking/fish_specs/<modid>/<fish>.json` 精细自定义。

### 常见 Q&A
- **Q：会影响我整合包里的原版或其他模组钓鱼战利品表吗？**  
  A：完全不会。本模组是纯粹框架，不往战利品表塞任何新鱼。
- **Q：会和大型整合包的按键冲突吗？**  
  A：仅默认占用一个低冲突的 `K` 键（可自由改键或解绑），即使完全解绑也可以按 `T` 点击卡片或聊天栏按钮制作标本。
- **Q：需要装 GeckoLib 或其他前置模组吗？**  
  A：不需要任何前置！如果你装了依赖 GeckoLib 的鱼类模组，本模组会自动兼容渲染其 3D 模型；不装也能独立完美运行。
- **Q：整合包可以自由收录吗？**  
  A：MIT 开源协议，欢迎任何公开/私人整合包自由收录与二次数据包魔改！
