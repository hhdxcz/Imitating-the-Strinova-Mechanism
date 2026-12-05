#!/usr/bin/env python3
"""Strinova 模组资源/本地化/版本一致性校验。

不依赖 Minecraft 运行环境，CI 与本地都可以直接跑：
    python3 tools/validate_resources.py

检查项：
1. wiki_zh.json / wiki_en.json 结构、24 角色、技能字段、英文 tactical/stats 完整性；
2. zh_cn / en_us 语言 key 完全一致、英文值不含中文、无重复 key；
3. Java 里静态引用的 lang key 都存在；
4. 24 角色 5 套 HUD 资源、27 把主武器图标都存在；
5. gradle.properties 的 mod_version 与 README 徽章一致。
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
COMMON = ROOT / "common"
RES = COMMON / "src/main/resources"
JAVA_DIRS = [COMMON / "src/main/java", ROOT / "fabric/src/main/java", ROOT / "forge/src/main/java"]
AGENTS = [
    "michele", "xin", "xinxia", "yvette", "flavia", "youwu", "leona", "chiyo",
    "ming", "lawi", "meridith", "ling", "kanami", "aika", "fagrans", "mala",
    "nono", "audrey", "madeleine", "freesia", "xinghui", "baimo", "galatea", "xi",
]
SKILLS = ("active", "passive", "ultimate", "tactical")
WEAPONS = [f"m{i:02d}" for i in range(25)]
CJK = re.compile(r"[\u4e00-\u9fff]")
ERRORS: list[str] = []


def fail(message: str) -> None:
    ERRORS.append(message)


def load_json(path: Path, *, unique_keys: bool = False):
    def hook(pairs):
        seen = set()
        for key, _ in pairs:
            if key in seen:
                fail(f"{path}: 重复 key {key!r}")
            seen.add(key)
        return dict(pairs)

    try:
        with path.open("r", encoding="utf-8") as handle:
            return json.load(handle, object_pairs_hook=hook if unique_keys else None)
    except Exception as exc:  # noqa: BLE001
        fail(f"{path}: JSON 解析失败: {exc}")
        return None


def norm_agents(data):
    agents = data.get("agents") if isinstance(data, dict) else None
    if isinstance(agents, list):
        return agents
    if isinstance(agents, dict):
        return list(agents.values())
    fail("wiki agents 字段不是 list/dict")
    return []


def check_wiki() -> dict:
    zh_path = RES / "assets/strinova/data/wiki_zh.json"
    en_path = RES / "assets/strinova/data/wiki_en.json"
    zh = load_json(zh_path)
    en = load_json(en_path)
    if zh is None or en is None:
        return {}
    zh_agents = {a.get("id"): a for a in norm_agents(zh)}
    en_agents = {a.get("id"): a for a in norm_agents(en)}
    if set(zh_agents) != set(AGENTS):
        fail(f"wiki_zh 角色 id 不匹配: 缺少 {sorted(set(AGENTS) - set(zh_agents))}, 多出 {sorted(set(zh_agents) - set(AGENTS))}")
    if set(en_agents) != set(zh_agents):
        fail(f"wiki_en 角色 id 与中文不一致: 缺少 {sorted(set(zh_agents) - set(en_agents))}")
    for agent_id in sorted(set(zh_agents) & set(en_agents)):
        zh_agent = zh_agents[agent_id]
        en_agent = en_agents[agent_id]
        for slot in SKILLS:
            zh_skill = zh_agent.get("skills", {}).get(slot, {}) or {}
            en_skill = en_agent.get("skills", {}).get(slot, {}) or {}
            if not str(zh_skill.get("name", "")).strip():
                fail(f"{agent_id} 中文 {slot} 技能名为空")
            if not str(en_skill.get("name", "")).strip():
                fail(f"{agent_id} 英文 {slot} 技能名为空")
            if slot == "tactical" and not str(en_skill.get("desc", "")).strip():
                fail(f"{agent_id} 英文 tactical 描述为空")
        if not isinstance(en_agent.get("stats"), dict):
            fail(f"{agent_id} 英文 stats 缺失")
        if len(zh_agent.get("network", [])) != 8:
            fail(f"{agent_id} 增幅网络分支数量不是 8")
    print(f"[wiki] zh/en 角色 {len(zh_agents)}/{len(en_agents)}")
    return en_agents


def check_lang() -> set[str]:
    zh_path = RES / "assets/strinova/lang/zh_cn.json"
    en_path = RES / "assets/strinova/lang/en_us.json"
    zh = load_json(zh_path, unique_keys=True) or {}
    en = load_json(en_path, unique_keys=True) or {}
    if set(zh) != set(en):
        fail(f"lang key 不一致: zh 独有 {sorted(set(zh) - set(en))[:10]}, en 独有 {sorted(set(en) - set(zh))[:10]}")
    for key, value in en.items():
        if CJK.search(str(value)):
            fail(f"en_us 含中文: {key} = {value!r}")
    for key, value in zh.items():
        if not str(value).strip():
            fail(f"zh_cn 空值: {key}")
    print(f"[lang] key 数量 zh={len(zh)} en={len(en)}")
    return set(zh)


def check_java_lang_keys(lang_keys: set[str]) -> None:
    pattern = re.compile(r'(?:Component\.translatable|StrinovaText\.(?:str|tr))\("([a-z0-9_.]+)"')
    vanilla_prefix = ("gui.", "options.", "key.", "item.", "block.", "effect.", "entity.",
                      "menu.", "narration.", "advancements.", "death.", "subtitles.")
    missing: set[str] = set()
    for directory in JAVA_DIRS:
        for path in directory.rglob("*.java"):
            text = path.read_text(encoding="utf-8", errors="ignore")
            for key in pattern.findall(text):
                if key.startswith(vanilla_prefix):
                    continue
                if key not in lang_keys:
                    missing.add(key)
    if missing:
        fail(f"Java 引用了不存在的 lang key: {sorted(missing)[:20]}")
    print(f"[java] 静态 lang key 引用检查完成 (缺 {len(missing)})")


def check_assets() -> None:
    hud = RES / "assets/strinova/textures/gui/hud"
    for agent in AGENTS:
        for sub in ("avatars", "rolehud", "select", "growth", "avatars_mobile"):
            path = hud / sub / f"{agent}.png"
            if not path.exists():
                fail(f"角色素材缺失: {path.relative_to(RES)}")
    weapons = RES / "assets/strinova/textures/gui/weapons"
    for weapon in WEAPONS:
        if not (weapons / f"{weapon}.png").exists():
            fail(f"武器素材缺失: {weapon}.png")
    print(f"[assets] 角色 24×5 套 + 武器 {len(WEAPONS)} 张")


def check_version() -> None:
    props = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    match = re.search(r"^mod_version=(.+)$", props, re.MULTILINE)
    version = match.group(1).strip() if match else ""
    if not version:
        fail("gradle.properties 缺少 mod_version")
        return
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    if f"Version-{version}-" not in readme:
        fail(f"README 版本徽章未同步 mod_version={version}")
    docs = (ROOT / "docs/dev-status.md").read_text(encoding="utf-8")
    if version not in docs:
        fail(f"docs/dev-status.md 未包含当前版本 {version}")
    print(f"[version] mod_version={version}")


def main() -> int:
    check_wiki()
    lang_keys = check_lang()
    check_java_lang_keys(lang_keys)
    check_assets()
    check_version()
    if ERRORS:
        print(f"\n[FAIL] {len(ERRORS)} 项检查失败:")
        for error in ERRORS:
            print("  -", error)
        return 1
    print("\n[OK] 资源/本地化/版本校验通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
