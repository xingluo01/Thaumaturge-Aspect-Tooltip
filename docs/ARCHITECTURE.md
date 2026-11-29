# 架构约定

改任何代码前先读本页。

## 源集

| 源集 | 放什么 | 依赖 |
|---|---|---|
| `src/main/java` | 公共标记、常量；纯客户端功能下保持最小 | main |
| `src/client/java` | tooltip 注入、渲染相关全部代码 | main.output + main.compileClasspath |
| `src/test/java` | NeoForge GameTest / 单测 | main.output |
| `src/main/templates` | `neoforge.mods.toml` 模板，经 `generateModMetadata` 展开 | — |

客户端边界：`src/main` 不得 import `net.minecraft.client.*` 或本模组的 client 包。
`jar` 任务已把 `sourceSets.client.output` 合并进产物，remapJar 亦依赖它。

## 功能边界

只做一件事：**物品有要素数据、却没有原生文本要素行时，在 tooltip 追加一行文本。**

三条硬约束：

1. 原生已有文本要素行 → 跳过。不重复、不覆盖、不重排原生 tooltip。
2. Shift 触发的图形 Chip 版属于本体，本模组不监听 Shift、不渲染图标、不改 Chip。
3. 服务端不注册任何内容。注入只发生在客户端 tooltip 事件。

可见性另有一条边界：本模组追加的行由自己的键位开关控制，默认显示；关闭时只停本模组这一路，
本体原生的文本要素行与 Chip 照旧。详见下文「快捷键与可见性」。

本体目前的文本覆盖只有两类物品：实现 `IItemEssentia` 的源质容器（魔力安瓿等）与实现
`ILabel` 的物品（魔力水晶碎片、魔豆等）。其余物品只有 Shift 图形 Chip，正是本模组要补的范围。

## 要素数据来源

只经 Thaumaturge 的公开 API 读，包为 `com.leclowndu93150.thaumaturge.api.aspect`。
以下签名已用 `javap` 对 Thaumaturge 1.1.0（当前走 CurseMaven 坐标 `curse.maven:thaumaturge-1628024:9452543`）核对过，改版本要重核：

| 用途 | 签名 |
|---|---|
| 取物品要素 | `AspectIndexAccess.of(ItemStack) → AspectList`（另有 `of(Item)`） |
| 要素列表 | `AspectList.isEmpty()`、`size()`、`sortedByAmount() → List<AspectInstance>` |
| 单条要素 | `AspectInstance.aspect() → Holder<IAspect>`、`amount() → int` |
| 名称 | `AspectComponents.name(Holder<IAspect>) → MutableComponent`（另有 `shortName`/`trueName`/`description`/`help`/`composition`） |
| 颜色 | `IAspect.color() → int`（RGB） |
| 知识门槛 | `AspectKnowledgeAccess.isKnown(Holder<IAspect>) → boolean` |
| 图形 Chip | `AspectChipsTooltip(AspectList)`，由本体 `AspectTooltipEvents` 在 Shift 时挂载 |

不反射私有字段、不复制要素表、不硬编码要素 id。

两个易踩的点：

- `AspectIndexAccess.index()` 在绑定前抛 `IllegalStateException`（`bind` 未调用时），
  取数据要 try/catch 并做一次性降级，不要让它冒到 tooltip 渲染里。
- `AspectKnowledgeAccess` 自带默认 resolver（返回 `AspectKnowledge.KNOWN`），未绑定时不抛异常，
  但**仍然要用它**：玩家没研究出来的要素，本体只显示名字不显示数量。

## 判定口径（已定）

「原生已有文本行」= **tooltip 里存在要素表头**，按翻译键 `tooltip.thaumaturge.aspects.header`
比对，递归看兄弟节点。理由：

- 按翻译键而不是渲染后的字符串，切语言、装汉化包都不影响判定。
- 本体只对两类物品输出文本（`IItemEssentia` 源质容器、`ILabel` 物品），它们都会带这行表头；
  其它 mod 若也照这个格式写，同样能被识别，不会叠两份。
- 比「按物品类型判断」稳：以后本体扩到别的物品，本模组自动让位。

## 实现要点

- 监听 `ItemTooltipEvent`，优先级 `LOWEST`：本体与其它 mod 都是默认 NORMAL，先让它们写完
  再判断，否则本类先插入、本体随后再插一份，会出现两组要素行。
- 插入位置与本体一致：表头插在索引 1（紧贴物品名），要素行依次排在后面。
- 排序跟**图形 Chip** 走：`AspectList.sortedByAmount()`，数量降序（多在前）。
  本体文本行用的是 `sortedByAmount().reversed()`（升序），与 Chip 正好相反——
  照抄文本会导致同一个物品「先看文本、再按 Shift 看图标」时顺序翻过来，所以这里刻意不跟文本。
  副作用：本体自带文本的那三类物品仍按本体顺序（升序），与本模组覆盖的物品不一致。
- 颜色照抄本体：表头 `0xB59ED9`（十进制 11902681），要素行用 `IAspect.color()`，整行同色。
- 缩进照抄本体：要素行以两个半角空格起头（`Component.literal("  ")`），表头不缩进。
  少了这两个空格，本模组的行会顶到表头左边，和本体那几类物品并排看就不齐。
- 文案直接复用本体键 `tooltip.thaumaturge.aspects.header`（「要素：」/「Aspects:」）与
  `tooltip.thaumaturge.amount`（`%s x%s`）。本体已带 zh_cn / en_us 译文，措辞与本体永远一致，
  tooltip 文案本模组不自带语言文件；`assets/thaumaturge_aspect_tooltip/lang/` 里的那份只放键位相关键。
- 本体 `shouldShow()` 要求 `Minecraft.getInstance().screen != null`，本模组同样加这道判断。

## 快捷键与可见性

| 类 | 总线 | 职责 |
|---|---|---|
| `AspectTooltipKeyMappings` | MOD | 在 `RegisterKeyMappingsEvent` 注册唯一键位 |
| `AspectTooltipVisibility` | GAME | 收输入、持有当前可见性、进/退存档时读写状态 |
| `AspectTooltipStateStore` | 无 | 解析存档键、读写 `visibility.json` |

- 键位：分类 `key.categories.thaumaturge_aspect_tooltip`、名称
  `key.thaumaturge_aspect_tooltip.toggle_aspect_text`，默认键 `InputConstants.UNKNOWN`，
  即**默认不绑定**，控制界面显示「未绑定」/「Not Bound」。玩家改过的绑定由 NeoForge 写进 `options.txt`。
- `Bus.MOD` 在 NeoForge 21.1 已标 `forRemoval`，官方建议在 `@Mod` 构造器里
  `modBus.addListener(...)`。本仓库的 `@Mod` 入口在 `src/main`，而 main 编译期看不到 client 源集，
  引用不了客户端注册方法，所以继续用 `@EventBusSubscriber(bus = Bus.MOD)` 并抑制告警；
  接口一旦真被删，做法是把 `@Mod` 入口整体迁到 client 源集，不是把客户端类塞进 main。
- 默认可见。**口径是「首次进入某个存档时显示」**：状态按存档分别记，在该存档里按过键之后，
  重进这个存档保持上次的选择；没记录过的存档一律显示。不是每次进存档都回显示，也不是全局一个开关。
- 状态只作用于本模组追加的行，见上文功能边界的第四条。

## 状态存储（按存档）

- 位置：`config/thaumaturge_aspect_tooltip/visibility.json`，内容为扁平的 `{存档键: 是否显示}`。
  不进存档目录，也不往服务端发任何东西。
- 存档键：单机 `sp:<存档文件夹名>`（集成服务器 `LevelResource.ROOT` 的目录名）；
  多人 `mp:<服务器地址>`（含端口，小写）。LAN 直连每次端口可能变，会当成新存档重新从显示开始——
  刻意取舍：宁可偶尔回默认，也不要把两台服务器混成一条记录。
- 时机：`ClientPlayerNetworkEvent.LoggingIn` 读取（无记录 → 显示），按键切换时立即写盘，
  `LoggingOut` 清掉存档键。不在渲染路径上做文件 IO。
- 容错：文件缺失、读坏、写失败都只记日志——读坏按「没有任何记录」处理（全部显示），
  绝不让异常冒到 tooltip 渲染或进档流程里。
- 副作用：改名存档会换键，回到默认显示；删掉配置文件等于全部复位。

### 输入侧三个实现上的坑

- **不要用 `KeyMapping#consumeClick()` 轮询。** vanilla 的 `KeyboardHandler#keyPress` 只在
  `minecraft.screen == null` 时才调用 `KeyMapping.click()`；而 tooltip 只在打开界面时才渲染，
  也就是玩家真正要按键的那一刻（背包里悬停物品）`clickCount` 永远是 0，轮询必然失效。
  改用 `InputEvent.Key` 与 `InputEvent.MouseButton.Pre`：两者都不看 `screen == null`。
  触发时机不同——`InputEvent.Key` 在屏幕处理之后、界面没消费该键时才到；
  `InputEvent.MouseButton.Pre` 在屏幕处理之前。所以把键位绑到已被界面占用的键
  （如背包键 `E`）时，在背包内按键不生效，换其他键即可。
- **绑到鼠标键也要能收。** 界面开着时 vanilla 同样不派发鼠标键，所以额外监听
  `InputEvent.MouseButton.Pre`，用 `InputConstants.Type.MOUSE.getOrCreate(button)` 走同一套
  `isActiveAndMatches` 判定，键位修饰键与冲突上下文一并生效。
- 焦点在可输入的 `EditBox` 里时不响应（条件同 vanilla 派发键位时的检查），
  免得在 JEI 搜索框里打字时按到绑定的字母就翻状态。

## 依赖

- `thaumaturge`：required，版本下限 `gradle.properties` 的 `thaumaturge_version`，同步写进 mods.toml。
- 不兼容其他神秘重制核心（三花 / Thavma / Thaumon / Etherology）：
  它们的要素注册与 api 包不同，本模组只认 modid `thaumaturge`。

## 生成物

`neoforge.mods.toml` 从模板生成，不手改 `build/generated/` 下的东西。
`generateModMetadata` 把 `gradle.properties` 的字段展开进模板。
