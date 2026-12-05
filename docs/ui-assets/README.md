# Strinova UI 素材索引（skowt dump）

素材来自 skowt.cc 的 Strinova 资产包（用户下载后放在 `F:\xiangmu\2dai\strinova`，**不在本仓库内**）：

| 分类 | 数量 | 说明 |
|---|---|---|
| strinova-characters | 1,542 | 立绘 / 皮肤 / 角色头像 |
| strinova-icons | 1,186 | 技能 / 武器 / 界面图标 |
| strinova-id-cards | 572 | 基板 / 名片 |
| strinova-items | 377 | 道具图 |
| strinova-logos-names | 24 | Logo / 文字 |
| strinova-other | 4,239 | UI 杂项（大部分 HUD 元素） |

> 站点还有 `textures` 分类（5,541 张，5.69GB zip），下载接口限速且不支持断点续传，暂未纳入。

## 索引文件

- `strinova-assets.csv`：全部 7,940 张，列：`name, section, width, height, bytes, rel_path`
- `strinova-hud-assets.csv`：HUD/UI 相关 2,107 张（按名称关键词筛：hud/score/playerinfo/growth/dp_ 等）

`rel_path` 相对 `F:\xiangmu\2dai\strinova`，可直接定位文件。

## 已接入模组的贴图

| 模组资源 | 来源文件 |
|---|---|
| `assets/strinova/textures/gui/hud/growth_square.png` | `strinova-other/strinova/other/T_UI_HUD_Square · Strinova.png` |
| `assets/strinova/textures/gui/hud/growth_circle.png` | `T_UI_HUD_Circle · Strinova.png` |
| `assets/strinova/textures/gui/hud/growth_triangle.png` | `T_UI_HUD_Triangle · Strinova.png` |
| `assets/strinova/textures/gui/hud/digits.png` | `DP_Num · Strinova.png`（7 段数码数字表，11 格 170×256，0~9 + 空档） |
| `assets/strinova/textures/gui/hud/avatars/<agentId>.png` | `T_Dynamic_RoleScoreboard_<数字ID> · Strinova.png`（56×32，顶部面板/计分板头像） |
| `assets/strinova/textures/gui/hud/avatars/empty.png` | `T_Dynamic_RoleScoreboard_HalfEnterEmpty · Strinova.png`（中途加入/未选角） |
| `assets/strinova/textures/gui/hud/avatars_mobile/<agentId>.png` | `T_Dynamic_RoleHUDMobile_<数字ID> · Strinova.png`（100×100，TAB 计分板行头像） |
| `assets/strinova/textures/gui/hud/rolehud/<agentId>.png` | `T_Dynamic_RoleHUD_<数字ID> · Strinova.png`（原 128/256，统一缩放到 256×256，选角左侧队友卡片头像） |
| `assets/strinova/textures/gui/hud/rolehud/empty.png` | `T_Dynamic_RoleHUD_HalfEnterEmpty · Strinova.png`（选角默认/未点选） |
| `assets/strinova/textures/gui/hud/select/<agentId>.png` | `T_Dynamic_SelectTalent_<数字ID> · Strinova.png`（98×78，选角底部可点人物） |

用途：TAB 计分板「成长等级」列的蓝方块 / 黄圆 / 绿三角（次数文字仍用系统字体白色绘制）。

## 新角色 / 新武器补全（M7）

本地 dump 只有 17 角色、部分武器。2026-12 补全以下资源，来源为 biligame wiki 官方授权头像/立绘/武器图，
按模组规范重新裁切生成（不是 skowt 原始 T_Dynamic 切片）：

| 模组资源 | 新增角色 |
|---|---|
| `textures/gui/hud/avatars|rolehud|select|avatars_mobile|growth/<id>.png` | youwu(121) / leona(123) / chiyo(125) / mala(122) / nono(126) / galatea(205) / xi(130) |
| `rolehud/flavia.png`、`select/flavia.png` | 芙拉薇娅（此前缺） |
| `avatars_mobile/fagrans.png` | 珐格兰丝（此前缺） |
| `textures/gui/weapons/m02,m05,m07,m09,m18,m20,m22.png` | 潮音/枫鸣/静风/绝对执行/校准仪/夜镰/雨晦 |

武器原表里的「雨鸥」为「雨晦」笔误，`StrinovaWeaponCatalog` 已修正，`StrinovaWeaponIcons` 保留旧名别名。

## 下一步可用的关键素材

- `T_Dynamic_RoleScoreboard_*`（17 张，56×32）：角色在计分板中的头像裁切；**数字 ID 已通过 biligame wiki 角色信息框 `ID` 字段确认**：
  101 米雪儿·李 / 105 奥黛丽·格罗夫 / 107 玛德蕾娜·利里 / 108 信 / 109 令 / 110 白墨 / 112 绯莎 / 115 芙拉薇娅 /
  119 艾卡 / 120 珐格兰丝 / 124 心夏 / 128 拉薇 / 131 伊薇特 / 132 明 / 133 梅瑞狄斯 / 137 香奈美 / 146 星绘。
  未收录头像的角色（忧雾/蕾欧娜/千代/诺诺/玛拉/汐/加拉蒂亚）自动回退为首字头像。
- `DP_Num` 已用于顶部面板倒计时（`StrinovaHudDigits`，冒号用两个方块绘制）。

### 三套头像的用途（用户确认）
- `rolehud/`：选角界面**左侧「队友」列表卡片**头像（不是中间大立绘）；
- `select/`：选角界面**底部可点人物**缩略头像，按原始比例 98:78 绘制（格子也按 98:78）；
- `avatars/`：**顶部面板**玩家头像；中途加入对局尚未结束时用 `avatars/empty.png`；
- `avatars_mobile/`：**TAB 计分板行头像**（100×100 方图，按方框等比缩放）；缺素材角色回退 `avatars/` 或空头像。
- 缺失素材的角色回退：左侧用空头像、底部用首字、顶部用 HalfEnterEmpty；M7 已用 wiki 官方图补齐新角色与 flavia/fagrans 的缺口（见下节）。
- `DP_Num`（1870×256）：0–9 数码数字精灵表，适合倒计时/比分。
- `SS_UI_HUDPC`（1619×1633）：HUD 精灵表（排名 1st–10th、击杀/技能图标、准星等），需按 UV 切图。
- `T_UI_HUD_2020/2021`：发光方框 / 白色圆角框，可做选中框、状态框。
- `T_UI_HUDPC_SPR_UI_HUDPC_ScoreLine`：斜线装饰。
- `T_UI_RechargePC_top_img`（1920×74）：细长顶部条。

## 重新生成索引

```powershell
# 需要把素材放在 F:\xiangmu\2dai\strinova
python tools/...  # 或在仓库根执行等价脚本
```

（当前索引由一次性 Python 脚本生成，未入库脚本；如需可再补一个 `tools/ui-asset-index.mjs`。）
## TAB 计分板状态图标（SS_UI_ScoreboardPC 切片）

已接入 `assets/strinova/textures/gui/scoreboard/`：

| 资源 | 用途 |
|---|---|
| `disconnect.png` | 玩家断链（显示在 PING 列） |
| `medal.png` | 输出/技能/协作分最高项右侧奖章 |
| `bomb_ally/enemy.png` | 炸弹爆炸（我方/敌方回合） |
| `defuse_ally/enemy.png` | 成功拆除炸弹 |
| `timeout_ally/enemy.png` | 进攻超时 |
| `elimination_ally/enemy.png` | 全部击杀/灭队 |
| `faction_banner.png` | 阵营名下方横幅（按队伍色染色） |

## 精灵表切图（sprite sheet）

	ools/slice-spritesheet.py 可按透明 alpha 自动切分精灵表，支持连通块/邻近合并/过滤碎片：

`powershell
python tools/slice-spritesheet.py "输入.png" "输出目录" --mode grouped --gap 1 --min-size 3 --min-area 20
`

输出每个图标 PNG + manifest.json（x/y/w/h/parts）+ _contact.png 索引图。
