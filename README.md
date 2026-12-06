# Imitating the Strinova Mechanism

[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-brightgreen)](https://www.minecraft.net)
[![Loader](https://img.shields.io/badge/Loader-Fabric%20%7C%20Forge-orange)](https://architectury.dev)
[![Version](https://img.shields.io/badge/Version-2.1.5-blue)](https://github.com/hhdxcz/Imitating-the-Strinova-Mechanism)
[![Java](https://img.shields.io/badge/Java-17-red)](https://adoptium.net/)
[![License](https://img.shields.io/github/license/hhdxcz/Imitating-the-Strinova-Mechanism)](LICENSE)

> 在 Minecraft 里还原《卡拉彼丘》的弦化与对局机制喵~

---

## 目录

- [核心玩法](#核心玩法)
- [既有机制](#既有机制)
- [操作说明](#操作说明)
- [命令一览](#命令一览)
- [安装](#安装)
- [从源码构建与测试](#从源码构建与测试)
- [技术架构](#技术架构)
- [已知近似与约定](#已知近似与约定)
- [致谢](#致谢)

---

## 核心玩法

### 对局与爆破

- `/strinova match start` 开始一局：选角 → 预备 → 战斗 → 休整的完整阶段循环，支持半场换边与先到 N 分获胜（默认 9 分、半场 8 回合，可在服务端配置调整）；
- 进攻方携带 C4，到包点按右键下包（默认 3 秒），防守方按右键拆包（默认 5 秒）；C4 默认 40 秒爆炸；
- F3+B 会为弦化/飘飞玩家绘制自定义旋转碰撞体（OBB 薄片/长条），不再显示轴对齐方块框；
- 包点会在世界里以金色线框高亮：圆形包点画半径圆环，矩形包点按放置朝向画宽/深边框；
  支持 `/strinova match site add <名称> <半径>` 与 `/strinova match site addrect <名称> <宽> <深>`；
- 下包/拆包/爆炸/拆包成功都会结算回合胜负，顶部比分面板与 TAB 计分板同步；
- 单条命模式（默认开启）：阵亡后进入观战，下一回合复活；中途加入的玩家会进入观战并在下一回合加入；
- `/strinova match spawn ...` 设置双方/攻防出生点，`/strinova match site ...` 设置包点；对局阶段会按攻防自动选择出生点。

### 技能与绝招

- 对局内按 **Q / X / C** 释放战术 / 绝招 / 主动技能（可在按键设置改键）；
- 24 名角色按 wiki 数据读取技能名与描述；官方没有公开精确数值，技能效果/冷却/范围按描述关键词与角色定位做可玩近似；
- 绝招点通过造成伤害累积（满 7 点释放），HUD 技能栏实时显示冷却、就绪与绝招点；
- 服务端权威校验释放请求（阶段/角色/冷却/绝招点/是否阵亡）。

### 弦能增幅网络与觉醒

- `/strinova_client growth` 或 **B** 键打开增幅网络；三色点数、8 个分支、3 个觉醒与 wiki 数据一致；
- 购买选择会压缩成位掩码上报，服务端重新计算点数/成长等级/觉醒，客户端改包无法伪造；
- 实际生效：武器伤害/爆头/弦化伤害、技能强度与冷却、护甲上限/回甲、弦化减伤/弦化移速；枪械射速/弹匣类因 TACZ 无公开 API 按等效伤害近似。

### 角色、素材与外观

- 24 名角色全部可选，含 7 名新角色（忧雾/蕾欧娜/千代/玛拉/诺诺/加拉蒂亚/汐）的头像、选角、增幅立绘、移动端头像；
- 选角界面右侧「外观选择」提供 5 种配色（默认/赤红/霜蓝/鎏金/翠绿），按角色持久化，选角立绘/头像/队友头像/增幅立绘/HUD 顶部与 TAB 头像同步染色；
- 官方皮肤贴图体积大且不在仓库内，当前外观用染色近似。

### 本地化

- 中文/英文语言文件 key 完全对齐；UI、命令反馈、五个可视化编辑器、选角/成长/计分板文案均已 lang 化；
- 英文 wiki 补全 24 角色属性与缺失的战术技能描述；英文升级明细缺失处回退中文并在数据源注明；
- 网络协议版本 **6**，客户端与服务端需一起更新。

---

## 既有机制

### 弦化

按一下 `Ctrl` 切换弦化状态，将玩家碰撞箱压缩为薄片，降低受击面积；受击伤害按可配置倍率减免（默认减免 40%）。

### 贴墙

按 `R` 贴附到面前实体墙，沿墙面移动；再按 `R` 解除。支持黑名单与分享码。

### 飘飞

空中按 `Ctrl` 朝视线方向滑翔；再按 `Ctrl` 主动取消，落地/入水/撞墙自动结束。

### 多段跳

空中按空格触发额外跳跃，默认额外 1 段；支持每名玩家单独设置。

### 自定义碰撞箱

图形化编辑弦化/飘飞碰撞箱：整体偏移、尺寸增量、分体模式、3D 实时预览。

### 战斗 HUD / 计分板

护甲、KDA、输出分/技能分、绝招点、真实 PING、伤害数字、击杀播报、TAB 计分板、HUD 布局编辑器、选角/成长/计分板可视化编辑器。

### TACZ 兼容

读取手持 TACZ 枪械的枪名/弹匣/备弹；子弹击杀归属反射到开枪玩家；持枪时贴墙键让位。TACZ 第三人称无法开火属于 TACZ 原版限制。

---

## 操作说明

| 按键 | 功能 | 说明 |
|------|------|------|
| `Ctrl`（按一下） | 弦化 | 变身纸片人；再按解除 |
| `Ctrl`（空中） | 飘飞 | 滑翔/取消 |
| `R` | 贴墙 | 贴附/解除，可改键 |
| `空格` | 多段跳 | 空中额外跳跃 |
| `Q` | 战术技能 | 对局中释放；与原版丢弃冲突时可改键 |
| `X` | 绝招 | 消耗满绝招点 |
| `C` | 主动技能 | 对局中释放 |
| `H` | 更换角色 | 对局中挂起，下一回合生效 |
| `B` | 增幅网络 | 手持 TACZ 时 B 让位给开火模式，可用 `J` |
| `J` | 增幅网络备用键 | 不受 TACZ 让位影响 |

> 所有按键均可在原版「按键设置」中修改。

---

## 命令一览

> `/strinova_client` 的大部分功能也集成在 `/strinova_client edit_collision` 图形菜单中。

### 模组开关

| 命令 | 权限 | 说明 |
|------|:---:|------|
| `/strinova enable` / `disable` | OP | 启用/停用模组玩法 |

### 对局与爆破

| 命令 | 权限 | 说明 |
|------|:---:|------|
| `/strinova match start` | OP | 开始对局 |
| `/strinova match stop` | OP | 结束对局 |
| `/strinova match status` | OP | 查看阶段/比分/剩余时间 |
| `/strinova match skip` | OP | 跳过当前阶段 |
| `/strinova match spawn ally\|enemy\|attack\|defend` | OP | 设置双方/攻防出生点 |
| `/strinova match spawn clear` | OP | 清除出生点 |
| `/strinova match site add <名称> [半径]` | OP | 添加圆形包点（默认半径 6） |
| `/strinova match site addrect <名称> <宽> <深>` | OP | 添加矩形包点（以玩家位置为中心、朝向取当前 yaw） |
| `/strinova match site remove <名称>` / `list` / `clear` | OP | 管理包点 |

### 玩家功能

| 命令 | 权限 | 说明 |
|------|:---:|------|
| `/strinova outline <颜色>` / `clear` | 玩家 | 设置/清除描边 |
| `/strinova outline set <玩家> <颜色>` | OP | 设置他人描边 |
| `/strinova wall blacklist add\|remove\|clear\|list\|import` | OP | 贴墙黑名单管理 |
| `/strinova paper damage_reduction get\|<0~1>` | OP | 弦化减伤倍率 |
| `/strinova jump get\|set ...` | 玩家/OP | 多段跳设置 |
| `/strinova boxpos ...` / `/strinova boxlen ...` | 玩家 | 碰撞箱偏移/尺寸微调 |

### 客户端界面

| 命令 | 说明 |
|------|------|
| `/strinova_client agent` | 选角界面（含外观选择页签） |
| `/strinova_client agent edit` | 选角界面可视化编辑器 |
| `/strinova_client growth` | 增幅网络（B/J 键） |
| `/strinova_client growth edit` | 增幅网络界面编辑器 |
| `/strinova_client growth points <数值>` / `reset` | 能量点设置/重置购买 |
| `/strinova_client hud` / `hud editor` / `hud mock` | HUD 设置/布局编辑器/模拟数据 |
| `/strinova_client scoreboard` / `scoreboard style` | 计分板布局/样式编辑器 |
| `/strinova_client scoreboard export\|import\|values` | 计分板配置导入导出 |
| `/strinova_client feedback` | 打开游戏内反馈界面 |
| `/strinova_client status` | 自查状态（enabled/握手/TACZ/状态） |

> 描边颜色支持 16 种 ChatFormatting 颜色名；游戏内反馈通过 Formspree 提交并保存在本地历史，邮件主题为 `【Strinova模组反馈】`。

---

## 安装

### 前置依赖

| 模组 | 端 | 说明 |
|------|:---:|------|
| [Fabric API](https://modrinth.com/mod/fabric-api) | Fabric | Fabric 端必需 |
| [Mod Menu](https://modrinth.com/mod/modmenu) | Fabric | 可选，提供模组设置入口 |
| Architectury API | 双端 | **已内嵌**，无需单独安装 |

- 本模组是**双端模组**：服务器端也必须安装（协议版本需一致，当前为 6）；
- Forge 端无需 Fabric API / Mod Menu。

### 专用服务器与跨版本

- **Fabric 服务端**：Fabric Loader + Fabric API + 本模组；**Forge 服务端**：Forge 47.x + 本模组；
- 本模组是双端模组，**服务端必须安装**；客户端/服务端协议必须一致（当前 **6**），升级时请同时替换两端 jar，
  旧端会收到协议不一致提示；
- 专用服务器不需要 Mod Menu / Cloth Config；服务端在停止/切换存档时会清理对局、战斗与玩家档案状态；
- 当前支持 Minecraft **1.20.1**；其他版本需自行移植（未保证兼容）。

### 反馈与日志

- 游戏内 `/strinova_client feedback` 或主菜单「反馈Bug…」可提交反馈；
- 开启「附带系统信息」时，会额外附带最近 80 行 `logs/latest.log`（只读、最多 7000 字符）与模组/MC/Java/系统信息；
- 两次提交至少间隔 **30 秒**（防止误触/刷接口），本地保留最近 100 条提交记录。

### 常见问题

**弦化/多段跳/飘飞无法使用？**

1. `/strinova_client status` 查看 `enabled=` 与 `serverHandshake=`；
2. 服务端未装模组时相关机制无法同步；
3. 删除 `config/strinova.json` 可重新生成服务端配置（会重置黑名单等设置）。

---

## 从源码构建与测试

### 环境要求

- JDK 17
- Git
- Python 3（仅资源校验脚本需要）

### 构建

```bash
git clone https://github.com/hhdxcz/Imitating-the-Strinova-Mechanism.git
cd Imitating-the-Strinova-Mechanism

./gradlew build          # 构建 Fabric + Forge
./gradlew :fabric:build  # 只构建 Fabric
./gradlew :forge:build   # 只构建 Forge
```

产物位于 `fabric/build/libs/` 与 `forge/build/libs/`。

### 测试与校验

```bash
./gradlew test                              # 资源契约测试（JUnit）
python3 tools/validate_resources.py         # wiki/语言/素材/版本一致性校验
```

CI（`.github/workflows/build.yml`）会自动执行资源校验、测试与双端构建。

### 开发环境运行

```bash
./gradlew :fabric:runClient
./gradlew :forge:runClient
```

---

## 技术架构

基于 [Architectury API](https://architectury.dev/) 实现 Fabric + Forge 跨平台，核心代码在 `common` 模块共享：

```
Imitating the Strinova Mechanism/
├── common/          # 共享逻辑
│   ├── gameplay/    # 对局/爆破/技能/成长/战斗数据
│   ├── net/         # 网络协议（当前 protocol 6）
│   ├── command/     # /strinova 服务端命令
│   ├── client/      # 选角/成长/HUD/编辑器/反馈
│   ├── mixin/       # 状态与伤害等 Mixin
│   ├── paper/       # 弦化/贴墙/飘飞状态
│   ├── collision/   # 碰撞箱
│   ├── outline/     # 描边
│   └── config/      # 服务端配置
├── fabric/          # Fabric 适配（客户端命令树与 common 共享，仅保留事件/键位适配）
├── forge/           # Forge 适配（同上）
├── common/src/test/ # 资源契约测试
├── tools/           # wiki 同步、资源导入、校验脚本
└── docs/            # 开发状态、素材索引、数据契约
```

### 数据与本地化

- 中文主数据：`common/src/main/resources/assets/strinova/data/wiki_zh.json`
- 英文覆盖层：`wiki_en.json`
- 语言文件：`assets/strinova/lang/zh_cn.json` / `en_us.json`
- 素材索引：`docs/ui-assets/README.md`
- 开发进度与详细说明：`docs/dev-status.md`

---

## 已知近似与约定

1. **技能数值**：官方未公开精确冷却/伤害，当前按技能描述关键词与定位做可玩近似；
2. **爆破爆炸**：爆炸以粒子/音效/回合结算为主，不破坏地形；
3. **枪械类成长**：TACZ 无公开射速/弹匣/换弹 API，部分升级按等效伤害近似；
4. **外观**：官方皮肤贴图不在仓库内，当前使用 RGB 染色近似；
5. **素材**：7 名新角色与 7 把武器图标由 biligame wiki 官方授权图按模组规范生成，非官方 `T_Dynamic_*` 原始切片；
6. **英文升级明细**：英文 wiki 无批量 `change` 文案，英语界面回退中文；
7. **协议**：客户端/服务端协议必须一致（当前 6），旧端会收到提示；
8. **弦化/飘飞碰撞箱**：F3+B 使用自定义 OBB 绘制真正的斜向薄片/长条，并按“自定义碰撞箱”界面的偏移/尺寸设置更新；
   子弹/投掷物伤害命中已用 OBB 过滤，玩家移动/方块碰撞也已替换为 OBB SAT + 逐轴二分滑动；
   未实现的细节：自动台阶抬升、液体/特殊方块的额外逻辑，以及其它仍直接读取 AABB 的原版系统。

---

## 致谢

- 灵感来源：《卡拉彼丘》(Strinova / 卡拉比丘)
- 祝卡拉彼丘永远不似喵！
- 作者：[hhdxcz](https://github.com/hhdxcz)
- 特别感谢所有在开发过程中提供帮助的朋友们喵~
