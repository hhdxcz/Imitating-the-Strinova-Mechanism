# 开发状态交接（给新会话用）

> 目的：新会话只需读本文件即可恢复上下文，不必携带历史对话。
> 仓库：`F:\xiangmu\2dai\Imitating-the-Strinova-Mechanism`
> 当前版本：2.0.0（Minecraft 1.20.1 / Fabric + Forge / Architectury）

## 构建

```bash
.\gradlew.bat --offline --console=plain build -x test
```

产物：`fabric/build/libs/...-fabric-2.0.0.jar`、`forge/build/libs/...-forge-2.0.0.jar`。
提交前注意：仓库已配置 git 用户；推送 `git push origin main`。

## 已完成的模块

### 1. 原版核心机制
- 弦化（纸片）状态、贴墙、飘飞、多段跳，键位 Ctrl / R / Space；
- 碰撞箱分体/微调、描边颜色、TACZ 兼容（第一人称/退出状态/持枪屏蔽贴墙键）；
- 配置 `config/strinova.json`（服务端权威，启动自动启用 `autoEnableOnStart`）。

### 2. 战斗 HUD（P0，程序化绘制）
- 包：`common/.../client/hud/`，Painter 抽象（后续可换贴图实现）；
- 部件：顶部双方比分、左下血甲+增益、Q/X/C 技能、右下 5 格武器栏（TACZ 读弹匣/备弹）、击杀播报、伤害数字、准星、状态；
- TAB 计分板：`StrinovaScoreboardOverlay`，屏占比 66%×51.5%，无大背景/无外框，回合记录带在双方中间（我方/敌方 + 爆/拆/灭/时）；
- 计分板编辑器：`/strinova_client scoreboard`（拖动/列宽/行高/字体）、`scoreboard style`（逐部件可见/字号/颜色/居中/透明度）、`scoreboard export|import`（JSON+剪贴板）、`scoreboard values`（复制数值）；
- 默认值来自用户导出配置（列宽/行高/字号见 `StrinovaHudConfig`）；
- 字体：`StrinovaSystemFontRenderer` 运行时加载文泉驿微米黑（优先 config/strinova-fonts 与系统 wqy），失败回退；`useYaheiFont` 可关闭；
- UI 高斯模糊：本模组界面打开时用自定义 post shader（半径 8），`uiBlurEnabled` 可关。

### 3. 选角 / 成长界面（已接 wiki 真实文本）
- `/strinova_client agent` 选角（StrinovaAgentSelectScreen）：阶段条 / 5 名队友 / 24 格头像 / 中央立绘+角色简介+语录 / 右侧定位·阵营 chip、身份、**4 个技能卡（Q 主动 / P 被动 / X 终极 / E 战术，可点选切换下方名称+描述）**、武器/外观页签、**5 行武器（第 1 行为角色真实主武器名·类型，悬停显示武器介绍）**、锁定角色；
- `B` 键或 `/strinova_client growth` 弦能增幅网络（StrinovaGrowthScreen）：按当前角色 **8 个分支**（左列 4 武器网络 / 右列 主动技能 / 被动技能 / 护甲 / 弦化），每分支 1~2 项（150/250 能量点），悬停显示 wiki「属性变化」文案；底部 3 个**角色专属觉醒**（名称/描述/三色需求点，按已购数量点亮）；左侧立绘显示生命/护甲/移速/身份；
- 数据层：`StrinovaWikiData` 懒加载 `assets/strinova/data/wiki_zh.json`（主数据）+ `wiki_en.json`（英文文本覆盖），按游戏语言合并、缺字段回退；数据不可用时界面回退占位文案，不崩溃；
- 布局按真实游戏截图对齐（2026-10-31）：成长网络分支带类型图标（蓝菱形武器 / 金圆主动被动 / 绿盾护甲 / 绿三角弦化）、已升级项显示「已升级」、价格暖红+蓝宝石、右侧武器大卡（序号+类型+名称，战术槽提示「现在可装备战术技能」）、觉醒三色需求用「形状重复」表示（数量=需求）；选角界面顶部地图/阶段条+比分、右侧金色角色头衔块（定位图标+角色名）、主武器大卡 + 副武器/近战/战术 2×2 小卡、页签固定在面板底部、锁定按钮居中于头像网格上方；
- **可视化自定义（与 TAB 计分板同类体验）**：
  - `/strinova_client agent edit`（或界面右上角「自定义」）打开选角界面编辑器：拖拽队友列宽/右侧面板宽/锁定条高，逐区开关（顶部阶段条/队友列/立绘/简介/语录/右侧面板/技能/武器/页签/头像网格/锁定按钮/提示），不透明度，重置/保存/Esc 放弃；配置存 `config/strinova-client.json` 的 `agentSelectUi`，可 `agent export|import|values` 导入导出 JSON（`config/strinova-agent-select-ui.json`）；
  - `/strinova_client growth edit` 打开增幅网络界面编辑器：拖拽立绘宽/武器栏宽/觉醒区高、列/行间距、逐区开关、不透明度、配色覆盖、能量点 -/+（含重置购买）；配置存 `growthUi`，可 `growth export|import|values`（`config/strinova-growth-ui.json`）；
  - 价格颜色：能量点足够的未购项价格显示白色、不足显示红色（悬停提示框同步）；
  - 玩法：**每个分支只能选一项**（选中后同类其余项灰显不可点）；分支标题右上角绿色**刷新图标**可返还该分支点数并重新选择；左侧立绘满高、觉醒区在立绘右侧底部、武器栏 1/2/3 整行 + 4/5 并排（对齐真实截图）；TAB 计分板「成长等级」对本地玩家读取客户端加点进度（1+已选数，激活觉醒时金色），加点/刷新后即时更新；
  - 分界线可调（编辑器）：标题栏高度、网络左右列分界、网络 4 行行高权重、立绘宽、武器栏宽、觉醒区高共 8 条线全部可拖拽；
  - 觉醒 2 / 3 二选一：两卡之间「⇄ 切换激活」按钮，两者需求都满足时可切换；觉醒 1 自动激活；
  - 觉醒区为**一个整体面板**（内部三列细线分隔，不再是三个独立框）：每列自上而下为形色需求图标行 → 「觉醒N：」+ 圆角状态徽章（未激活灰 / 已激活绿）→ 名称 → 描述；「⇄ 切换激活」按钮在面板右上角；
  - 武器列底部与增幅网络最后一行底部对齐；觉醒区横跨立绘右侧到底，位于网络+武器区下方；
  - TAB 成长等级列（本地玩家）：蓝色方块（武器网络点数）/ 黄色圆（主动+被动技能点数）/ 绿色三角（护甲+弦化点数）计数 + ">" + 已激活觉醒的橙色八芒星（星内为觉醒序号），加点/刷新/切换实时更新；
  - 能量点可设置：命令 `/strinova_client growth points [数值]`（0~9999，存 `StrinovaHudConfig.growthEnergyPoints`，立即生效；重置购买后恢复该值）、`/strinova_client growth reset`（清空购买并恢复）；
- 角色 id/定位/阵营/主题色仍以 `StrinovaAgentRoster` 为权威；客户端配置 `config/strinova-client.json`。

### 4. 对局/战斗数据层（M1）
- 服务端 `StrinovaCombatManager`（护甲 80、KDA、绝招、击杀事件）、`StrinovaMatchManager`（分队/比分/回合/90s/回合记录）；
- S2C 同步 `s2c_match_state`（500ms 节流 + 登录单发），客户端写 MatchState/ScoreboardState/HudState；
- 命令：`/strinova match start|stop|status`（OP 2）；
- 平台钩子：伤害吸收（先纸片减伤）、死亡去重（Tag）、登录/登出/重生、server tick 广播。
- **TACZ 弹药计数（v1.2.4）**：弹匣数 = IGun#getCurrentAmmoCount + 闭膛枪械枪膛内 1 发（hasBulletInBarrel）；备弹优先虚拟备弹（useDummyAmmo → getDummyAmmoAmount），其次背包弹药物品（IAmmo#isAmmoOfGun）与弹盒（IAmmoBox#getAmmoCount），旧 NBT/物品 id 兜底；
- **TACZ / 命中部位（v1.2.3）**：护甲吸收对所有伤害通用（含 TACZ 子弹）；爆头通过反射探测 `DamageSource` / 直接实体 / NBT 标记（探测失败安全回退 false）；`KillEvent.headshot` 真实；真实伤害数字（S2C 附带 `DamageEvent`：amount/headshot/mitigated）；弹药 HUD 继续通过 `StrinovaTaczCompat` 读取 TACZ 弹匣/备弹。
- **对局真实数据（v1.2.3）**：新增 C2S `c2s_profile`（选角 id + 成长等级 + 蓝方块/黄圆/绿三角三类增幅点数，服务端校验后缓存到 `StrinovaPlayerProfile`）；S2C 计分板条目同步下发三类点数，TAB 成长列全队可见（默认显示 0，加点后显示次数）；S2C 计分板条目新增 `agentName`、真实 `growthLevel`、输出分（累计真实伤害）、技能分（非枪械伤害）、真实 `ping`（`ServerPlayer.latency`）与伤害事件列表；计分板角色名不再空白，成长等级/输出分/技能分为真实数据。

### 5. wiki 文本数据层（本次新增）
- 契约：`docs/wiki-research/wiki-data-schema.md`；
- 数据：`common/src/main/resources/assets/strinova/data/wiki_zh.json`（24 角色 × 8 分支 × 1~2 项 = 192 组 / 365 项，全部带成本与属性变化文案；技能/觉醒/档案/数值齐全）与 `wiki_en.json`（英文文本覆盖层，成本/需求与中文逐项校验一致）；
- 生成脚本：`tools/wiki-sync.mjs`（biligame 中文全量抓取）、`tools/en-wiki-sync.mjs`（strinova.org 英文离线合并 + validator）；英文原始抓取经 web_fetch 获取后解析为 `docs/wiki-research/raw-en/*.json`；
- 说明与缺口：`docs/wiki-research/README.md`（含两站数据来源、重新生成步骤、已知缺口）；
- **增幅网络角色立绘（v1.3.14）**：左侧栏改用官方基础立绘 T_Dynamic_RoleGrowth_<roleId>（裁透明边后统一放 700×725 画布、带线性过滤 mcmeta），以 cover 铺满为基准再乘 0.9（水平居中/顶部对齐，底部加压暗渐变保证名字/定位可读），立绘下方的生命/护甲/移速数值行已删除；目前素材包覆盖 17 位角色（其余角色回退名字首字占位）；导入脚本 	ools/import_growth_portraits.py；
- **对局流程（v1.3.15）**：完整的回合制比赛流程——
  /strinova match start 后进入**选角阶段 40 秒**（客户端自动弹出选角界面，顶部为真实 UI 的斜切三件套：
  左右斜切阵营条「我方进攻（红）/ 我方防守（蓝）· 敌方进攻/防守」，中央梯形底板「选择角色 + 大号倒计时」，下方两侧阵营色比分小牌）→
  **预备 30 秒 → 战斗 2 分钟 → 休整 8 秒**循环，顶部面板显示「目标 9 回合」；
  对局中按 **H** 打开选角界面换角色，锁定后**下一回合预备阶段生效**（挂起 pendingAgentId，客户端提示）；
  打满 **8 回合进入中场**：攻防互换 + 再次弹出选角界面（20 秒），面板下方额外显示**回合胜利计数**（我方/对方比分 + 每回合胜负圆点）；
  任一方先赢 **9 回合**即宣判胜负（顶部面板显示「我方胜利 / 对方胜利」，展示 15 秒后自动结束对局）。
  服务端 StrinovaMatchManager 改为 SELECT/PREP/COMBAT/BREAK/MATCH_END 状态机（选角 20 / 预备 30 / 战斗 120 / 休整 8），
  网络包新增阶段/攻防方/目标回合/胜者字段；新增 H 键 key.strinova.change_agent、客户端流程 StrinovaMatchClientFlow；
  调试命令 /strinova match skip（立即结束当前阶段）、/strinova match status（查看阶段）；
- **武器更换面板（v1.3.13）**：增幅网络右侧武器栏支持点击更换——点 1~5 任意武器卡，在其左侧弹出与游戏一致的竖排候选列表（上边对齐被点的卡、宽度约卡片 0.72 倍、主武器 25 把 / 副武器 4 把 / 近战 / 战术道具 10 件，超长可用滚轮翻页），点选即装配（当前装配金色标记），点面板外或 ESC 关闭，无全屏遮罩；配置存 config/strinova-hud.json 的 weaponLoadout（槽位→武器名，主武器槽留空跟随角色），HUD 武器栏同步显示配置结果；新增 StrinovaWeaponCatalog 分类清单；
- **HUD 武器栏细节（v1.3.12）**：槽位贴图缩到 0.8 倍（90x30）并靠右对齐、右侧留 3 空隙；投掷物选中时贴图留在槽位里（靠右），灰黑矩形只负责在贴图下方显示名字；枪械/近战选中时矩形里显示放大剪影，弹药数字（弹匣白/备弹蓝）放右侧靠白线，近战显示 ∞；
- **HUD 武器栏按游戏重排（v1.3.11）**：武器贴图不缩小——5 把武器按游戏尺寸完整显示（图标区 112x37，约为 1080p 下 224x74px，整把长枪/刀都完整）；滚轮切枪只是在选中的那一行武器贴图后面加一块灰黑色矩形（向下延伸放武器名、向左放弹药数字），矩形右边缘的 sprite_211 白线紧挨 1~5 数字键；去掉槽位小方框与选中槽亮框；槽位间距 44、武器栏高度 219；
- **HUD 武器栏尺寸（v1.3.10）**：槽位图标区从 22x22 改为 34x24（宽图标，整把武器完整显示，刀/长枪不再缩成一小块），槽位间距按游戏比例 40，武器栏整体高度 148→190，更接近游戏里 5 把武器竖排占的高度；没有官方贴图的武器继续程序化仿制剪影；
- **HUD 武器栏切换样式（v1.3.9）**：对齐游戏——sprite_211 白线按官方 12x63 像素比例绘制（GUI 2 倍缩放下 6x32），放在卡片右边缘、竖直居中在选中槽那一行；去掉选中槽的亮灰框（游戏里选中槽不套框，靠展开卡片+白线+高亮数字表示选中）、去掉卡片左上角三根装饰竖条，卡片边框改为暗色细边；卡片仍从选中槽那一层向左展开（1 在底部、5 在顶部，贴边时自动上下夹紧）；
- **武器剪影贴图修正（v1.3.8）**：增幅网络/选角界面的武器图标发糊，根因有两条——① 旧版 `T_Dynamic_WeaponWhite_*`（270×90 / 72×72）被重采样放大塞进 256×128 画布后又被裁剪到内容外接框铺满卡片，等于把贴图放大 2~4 倍；② 曾用卡面抠图当贴图。现改为：贴图 = 旧版原图**整张原样复制**（`tools/gen_weapon_icons.py`，不裁剪不缩放）；`StrinovaWeaponIcons` 运行时读 PNG 真实尺寸，`fit()` 等比适配卡片且**只缩不放**（按 GUI 缩放换算，绘制像素数不超过贴图原始像素），因此不会再放大发糊；没有旧版贴图的 7 把（潮音/枫鸣/静风/绝对执行/校准仪/夜镰/雨鸥）不生成贴图，渲染端直接程序化画仿制剪影；
- **回合记录样式（v1.3.7）**：中间回合格改为等距菱形点（最多 20 格，按面板宽度自适应），结果图标直接替换对应格、另一排保留暗点，并加中间竖向分隔线；
- **TAB 状态图标（v1.3.6）**：接入 SS_UI_ScoreboardPC 切片：PING 断链图标、输出/技能/协作最高分奖章、回合结果图标（爆炸/拆包/超时/灭队，蓝/红按我方/敌方）、阵营横幅（按队伍色染色）；回合格随行高自适应放大到 16px；
- **计分板默认值调整（v1.3.5）**：`rows` 默认字号改为 **1.05x**（旧 0.85/0.90 自动迁移）；列头/数据行文字再上移 **2px**；计分板整体默认不透明度改为 **20%**（0.20，旧默认 0.95 自动迁移）；
- **数据行默认字号（v1.3.4）**：`rows` 部件默认 `fontScale` 0.85 → **0.90**（`/strinova_client scoreboard` 的默认值）；旧配置若仍为 0.85 会自动迁移到 0.90，自定义过的值不动；数值基准倍率恢复 1.00，所以数据行实际默认 0.90x；
- **计分板文字微调（v1.3.3）**：数据行字号 ×1.05（数值/名字），列头行与数据行文字整体上移 1~2px（按缩放自动取整）；
- **字重调整（v1.3.2）**：HUD/TAB 字体从 Noto Sans SC Medium + Saira SemiBold 换成 **Noto Sans SC Regular + Saira Medium**（反馈“有点粗”），字形尺寸/图集不变；
- **HUD 字体切换（v1.3.1）**：内置 OFL 字体 **Noto Sans SC Medium（中文）+ Saira SemiBold（数字/英文）**（按用字子集化，共约 550KB），运行时按字符自动选字体；缺失字符回退 config/system 字体；字形图集 1024/28px 留白 + 18px 光栅化（同 v1.3.0 修正）；
- **计分板字体渲染修正（v1.3.0）**：字形图集 512→1024、每格 16→28px 且四周留 4px 透明边（消除线性过滤采样到相邻字导致的重影/糊字）；字形改为 18px 光栅化再缩到 9px 显示；阴影偏移随缩放变化（不再小字号固定 1px 双层边）；
- **头像边框修正（v1.2.9）**：顶部面板头像的底框/边框贴合头像图片本身（56:32 矩形，不再包正方形大框）；TAB 计分板头像移除左侧高亮竖线；
- **头像素材修正（v1.2.8）**：TAB 计分板行头像改用官方移动端头像 `T_Dynamic_RoleHUDMobile_*`（100×100 方图等比缩放到方框）；顶部面板加宽到 560×60、头像框 24px、白细边框 + 底部高光，头像比之前大一圈；
- **头像缩放修正（v1.2.7）**：TAB 计分板与顶部面板的 RoleScoreboard 头像改为按 56:32 原比例缩到方框内（不再 32×32 中心裁切放大脸部，上下留暗底）；
- **头像位置修正（v1.2.6）**：`RoleHUD_*` 改放到选角界面**左侧队友卡片**（中间大立绘恢复程序化首字）；底部可点人物 `SelectTalent_*` 按**原始比例 98:78** 绘制（格子比例同步调整）并改为深底 + 白色细边框；
- **三套官方头像接入（v1.2.5）**：选角左侧人物头像 `T_Dynamic_RoleHUD_*`（点选后出现，默认 HalfEnterEmpty）、选角底部可点人物 `T_Dynamic_SelectTalent_*`、顶部面板 5v5 玩家头像 `T_Dynamic_RoleScoreboard_*`（中途加入/未选角用 HalfEnterEmpty）；缺素材角色回退空头像/首字；
- **官方头像（v1.2.4）**：TAB 计分板行头像与顶部面板本机头像改用 `T_Dynamic_RoleScoreboard_*`（17 名角色，biligame wiki 角色 ID 映射），未收录角色回退首字头像；
- **官方数码数字（v1.2.4）**：顶部面板倒计时改用 `DP_Num` 七段数码精灵表（`StrinovaHudDigits` + `textureRegion`）；
- **HUD 贴图化（v1.2.4）**：TAB 成长列改用官方贴图 `T_UI_HUD_Square/Circle/Triangle`（资源路径 `assets/strinova/textures/gui/hud/growth_{square,circle,triangle}.png`）；`StrinovaHudPainter` 新增 `texture(...)`，程序化 painter 也能绘制 PNG，后续可逐步替换为图集；
- **顶部面板重做（v1.2.4）**：`StrinovaMatchHeaderWidget` 改为截图布局（目标回合 + 大号倒计时 + 左右斜切比分板 + 本机角色头像/段位徽记 + 两侧银色装饰翼，520×58）；
- **素材索引**：`docs/ui-assets/strinova-assets.csv`（全部 7,940 张）与 `strinova-hud-assets.csv`（HUD 相关 2,107 张），含名称/分类/尺寸/字节/相对路径；
- 界面预览：`tools/ui-preview.mjs` 生成 `docs/ui/growth-real-{zh,en}.png` 与 `select-real-{zh,en}.png`（1600×900，Edge 无头截图）。

### 6. 公告中心（进入世界自动弹出）
- **入口**：玩家进世界（单人/联机）后后台联网检查，有未读公告约 3 秒后自动弹出 `StrinovaAnnouncementScreen`；
  左侧页签「全部 / 更新公告 / 游玩说明 / 版本说明 / 活动公告 / 系统公告（支持任意自定义分类）」，右侧可滚轮滚动查看正文；
- **只弹一次 / 更新再弹**：公告按 `id` 记录已读（`config/strinova-client.json` 的 `announcementSeenIds`，保留最近 500 条）；
  模组更新或在线公告新增 id 后会再次弹出；关闭界面即记已读，「我已阅读」按钮同效；
- **内容来源**：在线优先（`announcementUrls` 可覆盖，默认 jsDelivr → ghfast/gh-proxy 国内镜像 → GitHub raw 的仓库根 `announcements.json`），
  拉取失败但设备联网（探测 baidu/bing/mozilla）时回退模组内置 `assets/strinova/announcements.json`；
  **设备离线时不自动弹出**（手动查看仍可用）；
- **设置**：`/strinova_client hud` → 战斗HUD设置底部新增「进入世界公告弹窗: 开/关」（默认开启）与「查看公告…」；
- **命令**：`/strinova_client announcement`（手动打开）、`announcement reset`（清已读，下次进世界重弹）、`announcement fetch`（立即联网刷新）；
- **实现**：`client/StrinovaAnnouncements`（联网/解析/已读/自动弹出调度，后台线程 + `Minecraft.execute` 回主线程）、
  `client/StrinovaAnnouncementScreen`（继承 `StrinovaScaledScreen`，960×540 设计分辨率）；
  Fabric/Forge 分别在 JOIN / LoggingIn、DISCONNECT / LoggingOut、END_CLIENT_TICK 接入；
  文档 `docs/announcements.md`（JSON 格式、发布方式、自测清单）。

### 7. Bug 反馈（Formspree + 本地提交记录）
- **入口**：`/strinova_client edit_collision` 呼出的主界面（碰撞菜单）底部「反馈Bug…」、公告中心底部「反馈Bug…」、
  战斗HUD设置底部「反馈Bug / 问题反馈…」；命令 `/strinova_client feedback`；
- **提交页**：反馈类型（问题反馈/功能建议/其他）、标题、问题描述、复现步骤、期望结果、联系方式；校验后通过 HTTPS POST 把 JSON 发到 Formspree 表单，
  可自动附带系统信息（玩家名/模组版本/构建号/MC 版本/加载器/Java/系统/语言/TACZ 版本，提交页可一键开关）；
  邮件主题固定为 `【Strinova模组反馈】 <标题>`；
- **Formspree 地址**：内置默认地址 `https://formspree.io/f/xbgyjjnz`（开箱即用，已实测 POST 返回 `{"ok":true}`）；
  可用 `config/strinova-client.json` 的 `feedbackFormspreeUrl` 覆盖（填合法地址就用它，留空/无效用默认），
  也可 `/strinova_client feedback url <地址>`；界面不再提供设置页；
- **防刷与日志附件**：两次提交至少间隔 30 秒（M11）；开启「附带系统信息」时额外附带最近 80 行 `logs/latest.log`
  （只读、最多 7000 字符），方便定位崩溃/报错；
- **提交记录**：本机保存最近 100 条（时间/类型/标题/正文/成功或失败/回执或错误），支持分页浏览、查看详情、失败重试、删除、清空；
  完整提交记录在 Formspree 后台查看；记录随 `config/strinova-client.json` 保存；
- **实现**：`client/StrinovaFeedback`（Formspree POST、环境信息、错误提炼，后台线程 + 主线程回调）、
  `client/StrinovaFeedbackScreen`（960×540 设计分辨率，提交/记录两页签）、`StrinovaHudConfig.FeedbackRecord`（本地记录模型）。

## 全量完善计划（P0~P2）

> 2026-12 起按里程碑推进“把演示对局补成完整玩法 + 工程收尾”，每完成一个里程碑构建通过并推送。

- [x] **M1 工程基础**：删除未使用的 cloth-config 依赖（Fabric/Forge 元数据 + 构建脚本）；
  新增 Fabric ModMenu 配置入口（模组列表可直接打开战斗 HUD 设置）；网络协议版本 `StrinovaNetwork.PROTOCOL_VERSION`
  （S2C_MOD_ENABLED 携带，版本不一致时聊天栏提示，兼容旧服务端不崩）；服务端停止/切换存档时清空对局与战斗状态
  （`SERVER_STOPPING`/`SERVER_STARTED`）；`match start` 重置 KDA/护甲/绝招/伤害事件；新增 GitHub Actions CI；
- [x] **M2 对局规则**：单局生命（战斗阶段致命伤害改为观战、保留物品，下一回合预备阶段统一复活并传送到队伍出生点）；
  `/strinova match spawn ally|enemy|clear` 设置队伍出生点；中途加入补到人数较少队伍（战斗/结算阶段先观战）；
  超出人数上限自动观战并在对局结束恢复；队伍按人数平衡；对局参数（胜场/半场/选角/预备/战斗/休整/结束秒数/人数上限/单局生命）
  全部移到 `config/strinova.json` 的 `match*` 字段；服务端停止/开新对局恢复原版游戏模式与状态；
- [x] **M3 爆破目标点**：进攻方每回合发 C4（原版 TNT + 自定义名/NBT，右键不再能放置）；
  `/strinova match site add <name> [radius]` / `remove` / `list` / `clear` 管理包点（当前维度内以玩家位置为圆心）；
  包点内右键开始下包（默认 3 秒，进度 actionbar），下包后生成炸弹物品实体 + 默认 40 秒引爆倒计时；
  防守方潜行+右键靠近炸弹开始拆包（默认 5 秒）；炸弹爆炸=进攻方回合胜，拆除=防守方回合胜，
  回合记录会产生 `reason.explode` / `reason.defuse`；已下包时不再因灭队提前结束回合；
  `/strinova match spawn attack|defend` 设置攻防出生点（中场换边后按角色生效，未设置时回退队伍出生点）；
  爆炸只做特效+胜负结算（不破坏地形/不额外伤害，避免毁地图）。
- [x] **M4 技能/绝招**：Q/X/C 三个技能按键（可在按键设置里改；Q 与原版丢弃冲突，建议改键）；
  客户端发 `c2s_cast_skill`，服务端 `StrinovaSkillManager` 校验对局阶段/角色/冷却/绝招点后结算；
  角色技能名/描述从内置 wiki 数据读取，官方没有精确冷却/数值，按描述关键词+定位推算近似效果
  （伤害/治疗/护盾/减速/透视/加速，战术 18 秒、主动 22 秒冷却、绝招消耗满 7 点），HUD 技能栏通过 `s2c_skill_state`
  实时显示冷却与绝招点；网络协议版本升到 3（客户端/服务端需一起更新）。被动技能暂未实现（后续里程碑）。
- [x] **M5 增幅/觉醒生效**：客户端把 8 个分支的购买选择压缩成位掩码随 `c2s_profile` 上报（协议升到 4），
  服务端 `StrinovaGrowthEffects` 按“分支选择 + 觉醒 bitmask”计算实际加成并缓存：
  武器伤害/爆头伤害/弦化伤害（枪械伤害参与护甲结算）、技能强度与冷却缩减（SkillManager）、
  护甲上限/回甲速度（CombatManager）、弦化减伤（PlayerMixin 纸片减伤后叠乘）、弦化移速（AttributeModifier 随弦化开关生效）；
  枪械射速/弹匣/换弹/散射类升级没有 TACZ 公开 API，按“等效伤害”近似处理并在代码注释与文档注明；
- [x] **M6 服务端权威选角/成长准入**：新增 `c2s_select_agent` / `s2c_select_agent_result`：
  选角阶段立即生效，预备/战斗/休整阶段挂起到下一回合 PREP；角色 id 由服务端图鉴校验；
  对局中 `c2s_profile` 的角色字段以服务端当前角色为准（改本地配置/重连无法绕过换人流程）；
  成长数据由 `StrinovaGrowthCatalog` 读取内置 wiki 的分支/觉醒需求，按选择位掩码重算三色点数、成长等级，
  只保留满足条件且二/三觉互斥的觉醒 bit；网络协议升到 5。
- [x] **M7 素材补全**：7 名新角色（忧雾/蕾欧娜/千代/玛拉/诺诺/加拉蒂亚/汐）头像、选角、
  增幅立绘、移动端头像全部补齐；flavia 的 rolehud/select、fagrans 的移动端头像一并补上；新增 7 把主武器图标
  （潮音/枫鸣/静风/绝对执行/校准仪/夜镰/雨晦——原目录里的“雨鸥”实际是「雨晦」，已修正并保留旧名兼容）。
  **来源与近似说明**：本地 skowt dump 缺新角色/新武器，以上图片来自 biligame wiki 官方授权头像/立绘/武器图，
  由脚本按既有尺寸规范生成（头像 56×32、选角 98×78、rolehud 256×256、移动端 100×100、增幅立绘 700×725、
  武器白色剪影 270×90）；构图/裁切不是官方 T_Dynamic_* 原图 1:1，部分立绘并非默认皮肤，属于可用的近似素材。
- [x] **M8 英文/本地化**：`wiki_en.json` 补全 24 角色 stats 与 8 个缺失战术技能描述英译；
  反馈/配置导入导出/两个加载器的客户端命令反馈/选角限制/击杀播报回退名、`/strinova` 服务端命令反馈、
  计分板组件名、成长界面提示、弹药 HUD 槽位名、选角/成长/顶部面板/计分板布局/计分板样式 5 个编辑器 GUI
  全部迁移到 lang（中英 key 对齐，合计 700+ key）。
  **保留中文的例外（均非可翻译 UI 文案）**：官方角色/武器专有名词（AgentRoster/WeaponCatalog/WeaponIcons）、
  HudMockData 调试假数据、技能关键词匹配、TACZ/YSM 名称匹配、描边颜色输入别名、弦能关键词、固定反馈邮件主题
  「【Strinova模组反馈】」；`wiki_en.json` 的 `network[].items[].change` 英文 wiki 无批量数据，英语界面回退中文，
  已在数据源 note 说明。
- [x] **M9 外观系统**：选角右侧「外观选择」页由占位改为 5 种外观配色（默认 / 赤红 / 霜蓝 / 鎏金 / 翠绿）
  的预设卡片，选择按角色 id 持久化到 `config/strinova-client.json`；
  中央立绘、底部选角头像、左侧队友头像、增幅网络左侧立绘、HUD 顶部头像与 TAB 计分板头像均按外观染色；
  **近似方案**：官方皮肤贴图不在仓库内（体积/版权原因），当前用 RGB 乘算染色近似，默认外观保持原图；
  后续若接入官方皮肤贴图，可在此系统上扩展贴图替换。
- [x] **M10 工程化**：
  自动化：`common/src/test` JUnit 资源契约测试（wiki/语言/素材/版本/协议/Java lang key）+ `tools/validate_resources.py`
  独立校验脚本；CI 更新为「资源校验 → 测试 → Fabric/Forge 构建」。
  工程化：版本统一 **2.0.0**（gradle.properties / README / docs / jar / 水印 BUILD_TAG）；README 全面重写；
  清理构建日志并加入 .gitignore；依赖清理（Cloth Config 已移除）。
  Fabric/Forge 去重：客户端 `/strinova_client` 命令树（约 280 行）抽到
  `common/.../client/StrinovaClientCommands.java`，两个加载器只保留约 100 行适配器/事件注册，
  消除命令树双份维护。
- [x] **M11 P2 收尾**：
  UI 缩放：修正武器图标在设计分辨率界面中的有效缩放（GUI 缩放 1 + 1080p 时不再把 270px 贴图放大到 540 屏幕像素）；
  公告内容：`announcements.json` 与内置公告更新到 v2.0.0（新增更新/操作速查/版本说明 3 条，共 6 条）；
  反馈增强：30 秒防刷 + 开启系统信息时附带最近 80 行 `logs/latest.log`；
  TACZ 兼容：IGun 反射探测结果缓存，TACZ 未加载/API 变化时安全回退，不再重复 Class.forName；
  跨版本说明：README 新增专用服务器/协议/双端安装/反馈日志说明。
  专用服务器冒烟：Fabric `runServer`（2.0.0，EULA 接受）启动到 `Done (17.601s)`，无 Mixin/网络通道/模组加载错误；
  停止后未残留对局状态（生命周期清理路径已接入）。

> 版本说明：开发过程中曾使用 2.1.0~2.1.8 作为内部迭代编号，对外发布统一使用 **2.0.0**；
> 下方“增量更新 2.1.x”章节保留当时的开发记录，jar、模组元数据与公告中心条目版本均已统一为 2.0.0。

## 增量更新：2.1.0 包点高亮（2026-12-06）

- 包点模型从「圆心 + 半径」扩展为 `StrinovaBombSite`（圆形 / 矩形两种形状）：
  - 圆形：`/strinova match site add <名称> [半径]`，下包判定为水平半径 + 8 格垂直容差；
  - 矩形：`/strinova match site addrect <名称> <宽> <深>`，以玩家位置为中心，
    宽沿玩家左右、深沿玩家前后，朝向取放置时 yaw；
- 新增 `s2c_bomb_sites`：添加/删除/清空包点、玩家加入时服务端下发；
- 客户端渲染：Fabric `WorldRenderEvents.AFTER_TRANSLUCENT`、Forge `RenderLevelStageEvent.AFTER_TRANSLUCENT_BLOCKS`
  每帧绘制金色线框（圆形上下圆环 + 竖直支柱；矩形上下边框 + 竖直支柱 + 对角线）；
- 协议版本升到 **6**，客户端与服务端需一起更新。

## 增量更新：2.1.1 弦化/飘飞碰撞箱平滑旋转（2026-12-06）

- 弦化碰撞箱：不再按视角象限在 X/Z 薄轴之间 90° 跳变，改为旋转薄矩形在 X/Z 轴上的连续投影：
  `sizeX = |cos(yaw)|·wide + |sin(yaw)|·thin`，`sizeZ = |sin(yaw)|·wide + |cos(yaw)|·thin`；
- 飘飞碰撞箱：不再用 `longAxisX` 判断 90° 朝向，改为长轴沿视线方向的旋转矩形外接 AABB 连续投影；
- 新增 `setYRot` 注入：站着只转视角时也会立即刷新包围盒，F3+B 框会平滑跟随；
- **限制**：MC 包围盒只能轴对齐，斜向时外接盒面积/宽度会大于真实薄片/长条；
  如需精确任意角度碰撞，需要自定义旋转碰撞体，属于后续大改。

## 增量更新：2.1.2 自定义旋转碰撞体（F3+B）（2026-12-06）

- 新增 `StrinovaRotatedHitbox`：弦化薄片 / 飘飞长条的真正 OBB（中心 + right/up/forward + 三个半长），
  含 8 角点、点包含、线段 slab 命中检测，为后续自定义碰撞/命中判定预留；
- F3+B 时通过 `EntityRenderDispatcher.renderHitbox` Mixin 隐藏弦化/飘飞玩家的原版轴对齐方块框；
- 新增 `StrinovaRotatedHitboxRenderer`，Fabric `WorldRenderEvents` / Forge `RenderLevelStageEvent`
  绘制旋转盒线框（白色，含斜边辅助线）；
- **限制**：目前 OBB 用于 F3+B 显示；玩家移动/方块碰撞仍使用外接 AABB，因为替换原版移动碰撞引擎风险大；
  伤害命中判定也仍走原版 AABB（后续可用 `intersectsSegment` 接入自定义命中）。

## 增量更新：2.1.3 旋转碰撞体对齐与命中过滤（2026-12-06）

- 弦化 OBB 按纸片模型的实际视觉朝向旋转 **-45°**，贴合角色身体，不再横平竖直；
- 飘飞/弦化 OBB 关联“自定义碰撞箱”界面设置：`offsetX/Y/Z`、`sizeX/Y/Z` 都参与旋转盒尺寸/位置；
- 子弹/投掷物命中接入 OBB 过滤：伤害来源为 Projectile 或类名含 bullet、且 victim 处于弦化/飘飞时，
  用线段与 OBB 相交检测（0.35 格容差）判定，原版 AABB 斜角误命中会被取消；
- **仍未实现**：玩家移动/方块碰撞仍使用外接 AABB；要真正任意角度参与移动，需要替换原版 `Entity.collide` 引擎。

## 增量更新：2.1.4 真正的 OBB 移动碰撞（2026-12-06）

- 新增 `StrinovaObbCollision`，并在 `Entity.collide(Vec3)` 头部 Mixin：弦化/飘飞玩家的移动不再走原版 AABB，
  改用旋转 OBB 对周围方块/实体 AABB 做 SAT 相交检测；
- 采用 Y→X→Z 逐轴二分（12 次）求最大可移动距离，保留贴墙滑动；
- 广相收集 `getBlockCollisions` + `getEntityCollisions`，OBB 与 AABB 做 3+3+9 分离轴检测；
- 新增 JUnit `ObbCollisionTest`，验证薄片中心命中、斜角不命中；
- **限制**：未实现自动台阶抬升（需要手动跳上台阶）、液体等特殊移动；其他原版系统仍可能直接读 AABB；
  当前 OBB 外的原版 AABB 仅作 broad phase/兜底。

## 增量更新：2.1.5 贴墙碰撞体与飘飞长度修正（2026-12-06）

- 贴墙弦化：OBB 改为按墙面对齐（薄轴沿墙面法线、长轴沿墙面切向），不再使用纸片模型的 45° 平面，
  避免碰撞框斜穿墙体；贴墙移动的 OBB 碰撞同步使用墙面对齐方向；
- 飘飞：OBB 长轴长度从 `身高` 改为 `身高 × 1.4`，F3+B 长条显示与 OBB 移动/命中碰撞同步变长；
- 非贴墙弦化仍保留 45° 纸片贴合朝向；自定义碰撞箱的偏移/尺寸照常叠加。

## 增量更新：2.1.6 贴墙恢复旧碰撞箱（2026-12-06）

- 按反馈修正：**贴墙状态不改**，继续使用以前的碰撞箱（原版轴对齐 AABB + 原有贴墙 AABB 调整逻辑）；
- 非贴墙弦化/飘飞仍使用自定义 OBB：F3+B 旋转显示、OBB 移动碰撞、子弹命中过滤、自定义碰撞箱参数；
- 具体实现：`StrinovaRotatedHitbox.forPlayer` 在贴墙时返回 null；原版 hitbox 隐藏、OBB collide、OBB 命中过滤均跳过贴墙玩家。

## 增量更新：2.1.7 修复 OBB 平地卡住/误飘飞（2026-12-06）

- SAT 相交检测加入 `1e-5` 接触容差：OBB 底面刚好贴着地面/墙面时不再视为碰撞，
  修复“空地上弦化被地面卡住、必须跳起才能走”；
- 新增 OBB 落地探针 + `Entity.move` RETURN 修正 `onGround`：
  平地弦化/飘飞不会再被误判为空中，避免连按 Ctrl 误进飘飞；
- 贴墙状态仍沿用以前的 AABB 碰撞箱/逻辑（2.1.6 行为不变）。

## 增量更新：2.1.8 OBB 渲染插值与飘飞长度（2026-12-06）

- F3+B 自定义 OBB 渲染使用 partialTick 插值玩家位置/朝向（`xo/yo/zo`、`yRotO`），
  修复移动时碰撞框抖动/滞后；碰撞逻辑仍使用当前 tick；
- 飘飞 OBB 长轴长度改为 **身高 × 1.4 + 1 格**，F3+B、移动碰撞、命中过滤同步。

## 已知限制 / 近似实现

以下为**有意保留的近似/限制**，不影响 P0~P2 审计条目完成，后续可按需继续打磨：

1. **技能数值**：官方没有公开精确冷却/伤害/范围，按 wiki 描述关键词与角色定位近似；被动技能暂未逐一做机制化实现；
2. **炸弹爆炸**：只做粒子/音效/回合结算，不破坏地形、不追加伤害（避免毁地图）；
3. **枪械类成长**：TACZ 无公开射速/弹匣/换弹 API，部分升级按等效伤害/冷却近似；
4. **英文升级明细**：英文 wiki 没有 `network[].items[].change` 批量文案，英语界面回退中文；
5. **外观**：官方皮肤贴图不在仓库内，当前用 5 种配色染色近似；
6. **素材**：7 名新角色/7 把新武器由 biligame wiki 官方授权图生成，非官方 `T_Dynamic_*` 原始切片；
7. **专用服务器**：Fabric 专用服务器已做启动冒烟测试（2.0.0，`Done (17.601s)`，无加载/Mixin 错误）；
   Forge 服务端复用同一 common 逻辑，构建通过，开服前仍建议按 README 再做一次实际联机验证。

## 约定

- 用户偏好中文回复；希望有可视化预览（截图/示意图）后再交付；
- 不要问“是否继续”这类确认，直接做；
- 大文件改动前用 grep/read 精确定位，避免整文件重复读入（控制上下文）。
