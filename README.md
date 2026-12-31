# 《为了鱼王！》 For the Fish King!

> **Minecraft 1.21.1 · NeoForge**  
> **通用 3D 鱼类实体标本与鱼王展厅框架（Universal 3D Fish Specimen & Trophy Hall Framework）**

模组为钓鱼增加遛鱼、体长与重量记录。上钩的鱼可以做成标本挂到墙上、装袋养在水族箱里，或保留为原鱼物品。

本次更新使用网络协议 `4`，联机时请同步更新客户端和服务端。

## 钓鱼与收藏

### 1. 遛鱼和鱼获选择

- 服务端 `reelingMode` 默认 `AUTO`，检测到已识别的外部钓鱼小游戏时停用本模组遛鱼。可改为 `ENABLED` 或 `DISABLED`。默认小鱼也要遛，开启 `skipReelingForTinyAndCommon` 可跳过非奇幻的小鱼和普通鱼。
- 咬钩时右键收竿，按住右键收线，张力过高时松开。按住 Shift 加左键放弃。连续松开 `reelingIdleSeconds` 秒后鱼会逃走，默认 30 秒。最大线长 `maxLineDistance` 默认 40 格，可设 20–64 格。
- 成功后先松开右键。按 **K** 留标本，按 **J** 留活鱼，还可以在设置里绑定保留普通鱼的按键。默认选择时限为 8 秒。超时或主动再次抛竿会按普通鱼结算。一次掉落多件时只选择其中一条，其余原样掉落。
- 服务端默认开启活鱼捕获，优先消耗一个空活鱼袋。若开启 `allowWaterBucketLiveCapture`（默认开启），也能消耗一个水桶或空桶。没有合适容器时保留普通鱼。
- 客户端筛选模式包括 `SMART_PROMPT`（默认）、`ALWAYS_PROMPT`、`AUTO_TROPHY_ONLY`。可在按键设置中改键。

### 2. 水族箱与标本展示

1. 先搭建长方体鱼缸，用完整方块或玻璃封住底面和四壁，顶部可敞开。用控制器替换紧贴内部液体的一块外壁。可从内部 5 × 3 × 3 格开始，填满水或熔岩。鱼的栖息介质须匹配。
2. 用活鱼袋右键控制器或缸壁玻璃放鱼。可用海带、小麦种子等投喂。用空活鱼袋瞄准鱼右键捞取，未瞄准时默认取列表最后一条。空手右键控制器或潜行空手右键缸壁玻璃打开管理列表，可指定取鱼。
3. 只接收有明确映射或能匹配鱼类物品的生物桶。转换会重新生成鱼的尺寸与品相，**不会保留原实体的名字、花纹和自定义数据**。带附加数据的桶或模组鱼需潜行右键确认。不希望转换时请保留原桶。
4. 长边至少为显示鱼长的 1.6 倍，短边至少为鱼长加 0.12 格，高度至少为鱼长的 0.55 倍。缩缸、换介质或容量降低后，不合条件的鱼暂停显示，仍可在控制器列表中取回。
5. 默认以 100 cm 对应 1 格，基础显示长度限制在 0.22–4.50 格，另受规格中的 `render_scale_multiplier` 影响。图鉴仍记录实测值。标本可使用实体、专用或通用模型、展示物品和物品贴图。
6. 客户端 `dynamicRod` 控制动态竿和鱼线。默认只接管原版钓鱼竿，开启 `dynamicModdedRods` 可对支持钓竿动作的模组物品启用。

### 3. 体色品相与奇幻异变
参与分流的鱼会随机获得品相，以下为基础概率。
- **常见自然色系（~77% + ~10% 原色）**：银鳞、碧青、翠绿、琥珀、珊瑚、深蓝、赤铜、原色。
- **稀有写实变种（~12.5%，自动弹窗保护）**：肥硕（体高/厚度加大，**体重 +20%**）、修长、赤霞、白化、墨影、黄金锦鳞。
- **极稀有奇幻异变（~0.50%，约 1/200 传家宝）**：**✦ 星辉虹彩**（`0.24%`）、**✦ 深渊虚空**（`0.18%`）、**✦ 神圣金芒**（`0.08%`，全服播报 + 暗处自发光 + 脉动辉光 + 外沿星芒）。

### 4. 8 档标本底座、钓鱼图鉴、诱饵与便携标本箱
- **8 种立体标本底座**：橡木、云杉、深色橡木、樱花、红树、磨制黑石、氧化铜、**★ 镀金鱼王座**（挂鱼后皇冠自动抬升至鱼背上方不穿模，鱼王级触发皇冠金芒点缀）。
- **鱼王钓鱼图鉴（Fishing Journal）**：双栏图鉴界面，独立追踪每条鱼的 **最长纪录 (cm)** 与 **最重纪录 (g/kg)**、捕获次数、鱼王数与已发现品相，死亡不清空。
- **大鱼诱饵 / ★ 鱼王秘饵**：在咬钩时选定饵种，钓到可分流的鱼时才消耗同种诱饵并应用加成。中途移走后不会扣除其他诱饵。
- **便携标本箱（18 格）**：专收不可堆叠鱼类标本，自带防刷锁定。
- 用 `/fishking stats` 查看个人统计。`/fishking leaderboard length` 和 `/fishking leaderboard weight` 仅比较在线玩家。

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
| **Stardew Fishing** | 可由 AUTO 模式让出遛鱼流程。需由对方触发未取消的钓鱼事件才能分流 |
| **Jade / WTHIT** | 可配置隐藏本模组准星检视 HUD |

内置规格描述鱼类物品，实际模型与事件顺序取决于所安装的模组版本。已有第三方长度时，`thirdPartySizePolicy` 默认为 `SKIP_EXISTING`。如需沿用识别到的长度并制作标本，可选 `IMPORT_EXISTING`。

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

- 精确匹配的规格可让无标准标签的鱼参与分流。也可仅添加物品标签 `#forthefishking:specimen_fish`，使用默认规格。黑名单和熟食等路径排除规则优先。
- 覆盖内置规格时建议沿用原文件的完整路径，例如 `data/forthefishking/forthefishking/fish_specs/minecraft/cod.json`，由数据包优先级决定。同一物品被多个不同路径声明时先读 `forthefishking`，再按其他资源 ID 的字典序读取，后读的有效规格生效并输出警告。
- 如需排除熟鱼、鱼片或外模组自带标本装饰品，将其加入 `#forthefishking:specimen_blacklist`。

---

## 构建说明 / Building from Source

需要 **JDK 21**（Minecraft 1.21.1 + NeoForge 21.1.219）：

```bash
./gradlew clean build
```

构建产物位于 `build/libs/forthefishking-1.1.0.jar`。

## License

MIT License
