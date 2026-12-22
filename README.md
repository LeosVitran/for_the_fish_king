# 《为了鱼王！》 For the Fish King!

> **Minecraft 1.21.1 · NeoForge**  
> **通用 3D 鱼类实体标本与鱼王展厅框架（Universal 3D Fish Specimen & Trophy Hall Framework）**

**不污染整合包鱼池、不强迫拉条小游戏**——《为了鱼王！》把原版与全网主流鱼类模组钓上来的每一条鱼，都接入**统一真实体长（`100 cm = 1.0 格`）、全鱼种自然体色与极稀有奇幻品相、一键分流（标本 / 可堆叠食材）以及 3D 立体挂墙标本展厅**！

---

## 核心特色 / Key Features

### 1. 钓起即分流，彻底解决「尺寸 vs 背包堆叠」痛点
- 钓到鱼后屏幕正上方弹出醒目非阻塞横幅卡片，可按 **`K`（可自定义）** 一键保留为不可堆叠的 **3D 鱼类标本**，或按 `T` 点击卡片/聊天栏按钮选择，也可直接继续甩杆等待自动宰杀为**可堆叠普通生鱼**（完全兼容烹饪、农夫乐事与村民交易）。
- 服务端一次性令牌防刷机制（`PendingCatchManager`），断线、死亡、超时、再次抛竿或关服时均安全回退，绝不丢鱼也不刷鱼。
- 三档客户端筛选模式：`SMART_PROMPT`（推荐默认：大鱼/破纪录/稀有变种自动弹窗）、`ALWAYS_PROMPT`（每条都问）、`AUTO_TROPHY_ONLY`（仅自动留鱼王/纪录/奇幻异变）。

### 2. 四级万能 3D 立体挂墙渲染 & 真实公制比例尺
- **全鱼种统一 `100 cm = 1.0 格` 物理标尺**：通过单次零开销 3D 顶点网格采样，无论原版鱼还是第三方模组（含 **GeckoLib** 骨骼实体）的原生模型有多大，只要同为 `100 cm`，挂墙后头尾实测长度完全一致，巨型鱼王轻松横跨 2~4 格墙面！
- **四级兼容管线**：
  1. **Level 1 活体 3D 实体引擎**：5 步自动发现（显式配置 → 同名实体 → 去前后缀实体 → 伴生刷怪蛋 → 伴生鱼桶），直接渲染原版与 GeckoLib 活体鱼 3D 模型（自动冻结离水抽搐，支持距离 LOD 保帧率）。
  2. **Level 2 Blockbench 专属/通用 3D 模型**：原版 4 鱼精修 3D 模型 + 5 套通用体型模板（专为 *Aquaculture 2* 等无活体实体钓鱼模组兜底）。
  3. **Level 3 外部 3D 展示物品借用**（`display_item`）。
  4. **Level 4 立体 2D 厚片保底**（任何未知鱼类零崩溃）。

### 3. 全鱼种体色品相 + 极稀有奇幻异变（原版 & 模组鱼全生效）
每一条钓上来的鱼都会随机获得色泽与体态属性，在**背包图标**与**3D 挂墙模型**上同步呈现：
- **常见自然色系（~77% + ~10% 原色）**：银鳞、碧青、翠绿、琥珀、珊瑚、深蓝、赤铜、原色。
- **稀有写实变种（~12.5%，自动弹窗保护）**：肥硕（体高/厚度加大，**体重 +20%**）、修长、赤霞、白化、墨影、黄金锦鳞。
- **极稀有奇幻异变（~0.50%，约 1/200 传家宝）**：**✦ 星辉虹彩**（`0.24%`）、**✦ 深渊虚空**（`0.18%`）、**✦ 神圣金芒**（`0.08%`，全服播报 + 暗处自发光 + 脉动辉光 + 外沿星芒）。

### 4. 8 档标本底座、钓鱼图鉴、诱饵与便携标本箱
- **8 种立体标本底座**：橡木、云杉、深色橡木、樱花、红树、磨制黑石、氧化铜、**★ 镀金鱼王座**（挂鱼后皇冠自动抬升至鱼背上方不穿模，鱼王级触发皇冠金芒点缀）。
- **鱼王钓鱼图鉴（Fishing Journal）**：双栏图鉴界面，独立追踪每条鱼的 **最长纪录 (cm)** 与 **最重纪录 (g/kg)**、捕获次数、鱼王数与已发现品相，死亡不清空。
- **大鱼诱饵 / ★ 鱼王秘饵**：放在背包或副手钓鱼时自动消耗（仅钓到鱼时消耗，垃圾/空竿不浪费），提升大体型与稀有品相出率。
- **便携标本箱（18 格）**：专收不可堆叠鱼类标本，自带防刷锁定。
- **多人排行榜指令**：`/fishking stats`、`/fishking leaderboard length`、`/fishking leaderboard weight`。

---

## 内置兼容生态 / Built-in Mod Compatibility (155 Specs)

| 模组 / Mod | 兼容方式 / Support Level |
| :--- | :--- |
| **Vanilla Minecraft** | 原版 4 鱼精修 Blockbench 3D 模型 |
| **BetterVannilaFishes** | 内置 70+ 鱼种规格，直接调用 GeckoLib 3D 活体模型 |
| **Nether Depths Upgrade** | 内置 11 种下界熔岩鱼规格，直接调用 3D 活体模型 |
| **Aquamirae** | 内置 Spinefish 规格，直接调用 3D 活体模型 |
| **Aquaculture 2** | 内置 26 种鱼规格，自动匹配 5 套 Blockbench 3D 鱼模板 |
| **Hybrid Aquatic** | 内置 18 种鱼规格，自动调用 3D 活体模型 |
| **Tide** | 内置 15 种鱼规格 + 防冲突长度策略配置（`SKIP_EXISTING` / `IMPORT_EXISTING` / `OVERRIDE`） |
| **Fish of Thieves** | 内置 10 种鱼规格，自动调用 3D 活体模型 |
| **Stardew Fishing** | `EventPriority.LOW` 原生和平共存，小游戏通关后触发尺寸与标本分流 |
| **Jade / WTHIT** | 支持配置自动避让，不与原版准星检视 HUD 重叠 |
| **Sodium / Iris** | 顶点缓冲与着色器 100% 兼容 |

---

## 整合包作者数据包指南 / Datapack Authoring Guide

你可以随时通过数据包为**任意第三方模组的鱼**定制尺寸范围、密度或渲染微调，文件路径：

```text
data/<your_namespace>/forthefishking/fish_specs/<mod_id>/<item_path>.json
```

示例（`data/mypack/forthefishking/fish_specs/somemod/giant_carp.json`）：

```json
{
  "min_length": 35.0,
  "avg_length": 75.0,
  "max_length": 165.0,
  "density_k": 0.014,
  "prefer_entity_render": true,
  "entity_type": "somemod:giant_carp",
  "model": "forthefishking:specimen/template_streamlined",
  "render_scale_multiplier": 1.0,
  "yaw_offset": 0.0,
  "pitch_offset": 0.0,
  "y_offset": 0.0,
  "z_offset": 0.0
}
```

- 如需强制纳入某种无标准标签的鱼类，将其加入物品标签 `#forthefishking:specimen_fish`。
- 如需排除熟鱼、鱼片或外模组自带标本装饰品，将其加入 `#forthefishking:specimen_blacklist`。

---

## 构建说明 / Building from Source

需要 **JDK 21**（Minecraft 1.21.1 + NeoForge 21.1.219）：

```bash
./gradlew clean build
```

构建产物位于 `build/libs/forthefishking-1.0.0.jar`。

## License

MIT License
