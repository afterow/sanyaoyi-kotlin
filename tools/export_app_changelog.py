#!/usr/bin/env python3
"""把 git 标签之间的提交整理成应用内「更新日志」用的 changelog.json。

数据只来自本地仓库：每个版本取「上一个标签..当前标签」之间的非发版提交，
去掉流水线式的发版提交本身，保留最多 MAX_ITEMS 条，供 App 离线展示。
当前 build.gradle.kts 的版本还没打标签时（发版前的构建），额外补一条「未发布」版本，
内容取上一个标签到 HEAD 的用户可见提交，保证应用里置顶版本号与实际版本一致。
运行：python3 tools/export_app_changelog.py（CI 在打包前自动执行）
产物：app/src/main/assets/changelog.json
"""

from __future__ import annotations

import datetime
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/changelog.json"
GRADLE = ROOT / "app/build.gradle.kts"
MAX_ITEMS = 4
MAX_VERSIONS = 40

# 发版提交不进更新日志（它们只说「发版」，对用户没有信息量）
RELEASE_COMMIT = re.compile(r"release\(|^Release:|^chore\(release\)")
# 只留用户能感知的类型；文档、构建、重构、测试类改动对使用者没有信息量
HIDDEN_TYPES = ("docs", "build", "chore", "test", "tests", "ci", "refactor", "comment")
# 提交前的 emoji / 符号前缀，例如「✨ feat(卦例): ...」里的 ✨
EMOJI_PREFIX = re.compile(r"^[^\w(（]+")


def git(*args: str) -> str:
    return subprocess.run(
        ["git", *args], cwd=ROOT, check=True, capture_output=True, text=True
    ).stdout.strip()


def version_key(tag: str) -> tuple[int, ...]:
    """版本段只取前导数字：rc/预览版形如 v1.22.6-rc1，靠 6 参与排序即可，
    尾部的 -rc1 不能让它排在 1.22.5 之前，也不能让 int() 抛错"""
    parts = tag.lstrip("v").split(".")
    return tuple(int(re.match(r"\d+", p).group()) if re.match(r"\d+", p) else 0 for p in parts)


def clean_message(raw: str) -> str | None:
    text = EMOJI_PREFIX.sub("", raw).strip()
    text = re.sub(r"[,，]?\s*升至?\s*v?\d+\.\d+\.\d+.*$", "", text).strip(" ，,")
    if not text or RELEASE_COMMIT.search(text):
        return None
    head = text.split(":", 1)[0]
    if head.split("(", 1)[0].strip().lower() in HIDDEN_TYPES:
        return None
    # 「fix(测试)」这类非用户可见范围同样过滤
    if re.search(r"\((测试|注释|文档|构建)\)", head):
        return None
    return text


def declared_version() -> str:
    """build.gradle.kts 里的 versionName，即本次构建的版本"""
    found = re.search(r'versionName\s*=\s*"([^"]+)"', GRADLE.read_text(encoding="utf-8"))
    return found.group(1) if found else ""


def untagged_entry(tags: list[str], version: str) -> dict | None:
    """版本号还没打标签时，用「上个标签..HEAD」的提交拼一条待发布记录"""
    if not version or f"v{version}" in tags:
        return None
    known = [t for t in tags if version_key(t) < version_key(f"v{version}")]
    rng = f"{known[-1]}..HEAD" if known else "HEAD"
    items: list[str] = []
    for subject in reversed(git("log", "--no-merges", "--pretty=%s", rng).splitlines()):
        cleaned = clean_message(subject)
        if cleaned and cleaned not in items:
            items.append(cleaned)
    if not items:
        return None
    return {
        "ver": version,
        "date": datetime.date.today().isoformat(),
        # 只保留最新几条：列表按开发顺序（旧→新），截断要取尾部
        "items": items[-MAX_ITEMS:],
    }


def main() -> None:
    tags = [t for t in git("tag", "--list").splitlines() if re.fullmatch(r"v\d+\.\d+\.\d+", t)]
    tags.sort(key=version_key)

    entries = []
    for index in range(len(tags) - 1, max(len(tags) - MAX_VERSIONS, 0) - 1, -1):
        tag = tags[index]
        previous = tags[index - 1] if index > 0 else None
        # 提交按时间正序取回，展示时同版本内保持开发顺序
        rng = f"{previous}..{tag}" if previous else tag
        subjects = git("log", "--no-merges", "--pretty=%s", rng).splitlines()

        items: list[str] = []
        for subject in reversed(subjects):
            cleaned = clean_message(subject)
            if cleaned and cleaned not in items:
                items.append(cleaned)

        # 整版只有发版提交时，退回用标签提交自身的说明，避免出现空版本
        if not items:
            fallback = clean_message(git("log", "-1", "--pretty=%s", tag).replace("release(", "("))
            items = [fallback] if fallback else ["维护性发版"]

        entries.append(
            {
                "ver": tag.lstrip("v"),
                "date": git("log", "-1", "--format=%ad", "--date=short", tag),
                # 只保留最新几条：列表按开发顺序（旧→新），截断要取尾部
        "items": items[-MAX_ITEMS:],
            }
        )

    pending = untagged_entry(tags, declared_version())
    if pending:
        entries.insert(0, pending)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(entries, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {OUT.relative_to(ROOT)}：{len(entries)} 个版本")


if __name__ == "__main__":
    main()
