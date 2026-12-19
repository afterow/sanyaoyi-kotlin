#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
三爻版本更新志生成器
===================

把 sanyaoyi-kotlin 的 GitHub Release 变更日志整理成一张紫垣水墨风格的
时间线海报（PNG）。生成逻辑分三步：

    1) 取数据：从 GitHub Releases API 拉取（--fetch），或读取随仓库附带的
       versions.json（离线、可复现，默认）。
    2) 解析：从每个 Release 正文的「变更日志」里提取该版本的功能描述。
    3) 渲染：先拼一份自包含 HTML（内嵌字体样式），再用无头浏览器截成长图。

用法
----
    # 用随仓库附带的数据生成（离线，推荐用于复现现有海报）
    python3 tools/changelog-poster/make_poster.py

    # 从 GitHub 重新拉取最新 Release 再生成（需要网络；token 可选）
    GH_TOKEN=xxx python3 tools/changelog-poster/make_poster.py --fetch

    # 自定义输出路径 / 宽度 / 缩放
    python3 tools/changelog-poster/make_poster.py --out poster.png --width 1000 --scale 2

    # 只要 HTML（不依赖浏览器，可自行截图）
    python3 tools/changelog-poster/make_poster.py --html-only --html-out poster.html

依赖
----
    * 取数据 / 解析 / 生成 HTML：仅 Python 3 标准库。
    * 渲染 PNG：优先 Playwright（pip install playwright && playwright install chromium），
      否则回退到系统 Chrome/Chromium 的 --headless --screenshot。
      若两者都没有，用 --html-only 生成 HTML 后手动截图即可。

说明
----
个别版本的触发提交是纯版本号提交（如 `chore: 升至 v1.16.1`），正文里没有功能
描述。这些版本用下方 MANUAL_OVERRIDES 里的文案兜底（依据其变更日志上下文中的
相邻功能提交整理）。这样海报里每个版本都有一条可读的更新说明。
"""

from __future__ import annotations

import argparse
import html as html_mod
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
DEFAULT_REPO = "afterow/sanyaoyi-kotlin"
DEFAULT_OUT = HERE / "三爻_版本更新志.png"

# 纯版本号提交的内容兜底（key 为版本号，不含前导 v）
MANUAL_OVERRIDES = {
    "1.16.1": "feat(三爻卦): 记录区改为页内手势展开，分享入口收敛至节气卡箭头图标",
    "1.16.0": "feat(排盘配置): 人元司令六派排法弹窗与考据修正，新增偏好存储与配置规格",
    "1.15.0": "style(排盘配置): 删除偏好设置标题上方面包屑 + 三爻卦截图接入预览页",
    "1.14.0": "feat(排盘配置): 新增独立配置页与我的页入口，真页接入并调整命盘排版",
    "1.13.3": "feat(主题): 生肖篆字改为细体大字并恢复米色徽章底",
    "1.17.6": "style(时间选择器): 紫垣风格改版 + 滚轮振动与阻尼手感",
    "1.17.9": "feat(主题): 新增6套主题风格并完成全页面主题适配",
    "1.17.8": "feat(九爻排盘): 完善九爻排盘交互与512卦解卦诗",
    "1.18.0": "feat(小成图): 新增小成图排盘第四页与天地数起卦",
    "1.18.1": "fix(主题): 修复主题风格与夜间模式冲突，改善九爻夜间可读性",
    "1.18.2": "perf(记录): 卦例列表分页加载与DiffUtil增量刷新，补无障碍与对比度审计",
    "1.18.3": "feat(卦例): 新增关键词搜索与应验状态多维筛选",
}

# ---------------------------------------------------------------------------
# 1) 取数据
# ---------------------------------------------------------------------------

def fetch_releases(repo: str, token: str | None = None) -> list[dict]:
    """从 GitHub API 拉取全部 Release（含正文）。token 可选，仅用于提额/私有库。"""
    url = f"https://api.github.com/repos/{repo}/releases?per_page=100"
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "sanyaoyi-changelog-poster",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def _version_key(v: str) -> tuple:
    return tuple(int(x) for x in v.split("."))


def parse_versions(releases: list[dict]) -> list[dict]:
    """把 Release 列表解析成 [{ver, date, tag, text}, ...]，按版本倒序。

    取每个 Release 的「触发提交」对应的 message 作为该版本的更新说明；若该
    message 只是纯版本号提交，则用 MANUAL_OVERRIDES 兜底。
    """
    # 收集所有变更日志里的提交 hash -> message（去重）
    commits: dict[str, str] = {}
    for r in releases:
        for line in (r.get("body") or "").splitlines():
            m = re.match(r"^- ([0-9a-f]{7,40}) (.+)$", line.strip())
            if m:
                commits[m.group(1)[:7]] = m.group(2).strip()

    out: dict[str, dict] = {}
    for r in releases:
        tag = r.get("tag_name", "")
        vm = re.match(r"v?(\d+\.\d+(?:\.\d+)?)", tag)
        if not vm:
            continue
        ver = vm.group(1)
        body = r.get("body") or ""

        # 触发提交：正文里 [40 位 hash] 链接；找不到就用变更日志第一条
        trig = None
        tm = re.search(r"\[([0-9a-f]{40})\]", body)
        if tm:
            trig = tm.group(1)[:7]
        msg = ""
        if trig and trig in commits:
            msg = commits[trig]
        else:
            for line in body.splitlines():
                m = re.match(r"^- ([0-9a-f]{7,40}) (.+)$", line.strip())
                if m:
                    msg = m.group(2).strip()
                    break

        out[ver] = {
            "ver": ver,
            "date": (r.get("published_at") or "")[:10],
            "tag": tag,
            "msg": msg,
        }

    def clean(raw: str) -> str | None:
        s = re.sub(r"[,，]?\s*升至?\s*v?\d+\.\d+\.\d+.*$", "", raw).strip(" ，,")
        s = re.sub(r"^[✨🔖\s]+", "", s)
        if re.match(r"^(chore|Update main\.yml|Release:)", s):
            return None
        return s or None

    result = []
    for ver in sorted(out, key=_version_key, reverse=True):
        o = out[ver]
        text = MANUAL_OVERRIDES.get(ver) or clean(o["msg"])
        if not text:
            continue
        result.append({"ver": ver, "date": o["date"], "tag": o["tag"], "text": text})
    return result


def load_versions(path: Path) -> list[dict]:
    return json.loads(path.read_text(encoding="utf-8"))


# ---------------------------------------------------------------------------
# 2) 生成 HTML
# ---------------------------------------------------------------------------

def _tag_type(text: str) -> tuple[str, str]:
    for prefix, label, cls in (
        ("feat", "功能", "feat"),
        ("fix", "修复", "fix"),
        ("perf", "优化", "perf"),
        ("style", "样式", "style"),
        ("docs", "文档", "docs"),
    ):
        if text.startswith(prefix):
            return label, cls
    return "更新", "misc"


def _body_and_module(text: str) -> tuple[str, str]:
    m = re.match(r"^(feat|fix|perf|style|docs)(\([^)]*\))?:\s*(.+)$", text)
    if m:
        return m.group(3), (m.group(2) or "").strip("()")
    return text, ""


CSS = """
*{margin:0;padding:0;box-sizing:border-box}
body{width:1000px;background:#FBF8F3;font-family:"Noto Sans CJK SC","Noto Sans CJK",sans-serif;color:#2A2333;
  background-image:radial-gradient(circle at 12% 8%,#F3ECFB 0,transparent 32%),radial-gradient(circle at 92% 40%,#FBF0F4 0,transparent 30%);}
.wrap{padding:64px 72px 72px}
.header{position:relative;text-align:center;padding-bottom:34px;border-bottom:2px solid #EDE4F5;margin-bottom:14px}
.seal{display:inline-flex;align-items:center;justify-content:center;width:58px;height:58px;border:2.5px solid #7B5BC7;
  border-radius:14px;color:#7B5BC7;font-family:"Noto Serif CJK SC",serif;font-size:30px;font-weight:700;
  transform:rotate(-4deg);margin-bottom:20px;letter-spacing:-2px}
h1{font-family:"Noto Serif CJK SC",serif;font-size:44px;letter-spacing:4px;color:#4A327E;font-weight:700}
h1 .accent{color:#7B5BC7}
.sub{margin-top:14px;font-size:16px;color:#8A8199;letter-spacing:2px}
.meta{margin-top:22px;display:flex;justify-content:center;gap:36px;font-size:14px;color:#6E6480}
.meta b{color:#4A327E;font-size:19px;font-family:"Noto Serif CJK SC",serif}
.divider{display:flex;align-items:center;gap:14px;justify-content:center;margin:26px 0 20px;color:#B8A9D0}
.divider::before,.divider::after{content:"";height:1px;width:120px;background:#E3D8F0}
.divider span{font-size:13px;letter-spacing:3px}
.timeline{position:relative;padding-left:8px}
.row{display:flex;position:relative}
.rail{width:46px;flex:none;position:relative;display:flex;justify-content:center}
.rail::before{content:"";position:absolute;top:0;bottom:0;width:2px;background:linear-gradient(#C9B6EA,#E6DDF3)}
.row:first-child .rail::before{top:26px}
.row:last-child .rail::before{bottom:auto;height:26px}
.dot{position:absolute;top:24px;width:13px;height:13px;border-radius:50%;background:#7B5BC7;border:3px solid #FBF8F3;
  box-shadow:0 0 0 2px #7B5BC7;z-index:2}
.card{flex:1;background:#FFFFFF;border:1px solid #EFE7F6;border-radius:16px;margin:9px 0;padding:18px 24px;
  box-shadow:0 3px 14px rgba(90,60,150,.05)}
.chead{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
.ver{font-family:"Noto Serif CJK SC",serif;font-size:24px;font-weight:700;color:#4A327E;letter-spacing:.5px}
.majtag{font-size:12px;color:#9B8BB5;background:#F4EEFB;border-radius:20px;padding:3px 11px}
.badge{font-size:12px;font-weight:700;border-radius:20px;padding:3px 12px;letter-spacing:1px}
.badge.feat{background:#EDE3FD;color:#6B45C4}
.badge.fix{background:#FBE9EC;color:#C0455B}
.badge.perf{background:#E4F2EC;color:#2E8060}
.badge.style{background:#FDF0E2;color:#B8782E}
.badge.docs{background:#E8EFF6;color:#4A6E96}
.badge.misc{background:#EEEAF3;color:#7A6E8C}
.date{margin-left:auto;font-size:13px;color:#B3AAC0;letter-spacing:.5px}
.cbod{margin-top:10px;font-size:16px;line-height:1.7;color:#4A4256}
.mod{display:inline-block;font-size:13px;color:#7B5BC7;background:#F4EEFB;border:1px solid #E6D8FA;
  border-radius:6px;padding:1px 9px;margin-right:10px;vertical-align:1px;font-weight:600}
.footer{margin-top:34px;padding-top:22px;border-top:2px solid #EDE4F5;text-align:center;color:#9A90AA;font-size:13px;letter-spacing:1px}
.footer b{color:#7B5BC7}
"""


def build_html(versions: list[dict]) -> str:
    e = html_mod.escape
    cards: list[str] = []
    prev_major = None
    for x in versions:
        label, cls = _tag_type(x["text"])
        body, module = _body_and_module(x["text"])
        major = "1." + x["ver"].split(".")[1]
        new_major = major != prev_major
        prev_major = major
        mod_html = f'<span class="mod">{e(module)}</span>' if module else ""
        maj_html = f'<span class="majtag">{major} 系列</span>' if new_major else ""
        cards.append(
            '<div class="row"><div class="rail"><span class="dot"></span></div>'
            '<div class="card"><div class="chead">'
            f'<span class="ver">{e(x["ver"])}</span>{maj_html}'
            f'<span class="badge {cls}">{label}</span>'
            f'<span class="date">{e(x["date"])}</span></div>'
            f'<div class="cbod">{mod_html}{e(body)}</div>'
            '</div></div>'
        )

    total = len(versions)
    span = f"{versions[-1]['ver']} → {versions[0]['ver']}" if versions else "-"
    latest = versions[0]["date"] if versions else "-"
    return (
        '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8"><style>'
        + CSS
        + '</style></head><body><div class="wrap">'
        '<div class="header"><div class="seal">爻</div>'
        '<h1>三爻 <span class="accent">版本更新志</span></h1>'
        '<div class="sub">sanyaoyi-kotlin &nbsp;·&nbsp; 更新历程</div>'
        '<div class="meta">'
        f'<span>版本跨度 <b>{e(span)}</b></span>'
        f'<span>共 <b>{total}</b> 个版本</span>'
        f'<span>最新发布 <b>{e(latest)}</b></span>'
        '</div></div>'
        '<div class="divider"><span>◆ 更新脉络 ◆</span></div>'
        '<div class="timeline">' + "".join(cards) + '</div>'
        '<div class="footer">三爻 · 观象授时 &nbsp;|&nbsp; 由 GitHub Release 变更日志整理 &nbsp;|&nbsp; '
        '<b>afterow/sanyaoyi-kotlin</b></div>'
        '</div></body></html>'
    )


# ---------------------------------------------------------------------------
# 3) 渲染 PNG
# ---------------------------------------------------------------------------

def render_png(html_text: str, out: Path, width: int, scale: int) -> None:
    """优先 Playwright，失败则回退 Chrome/Chromium headless。"""
    html_path = out.with_suffix(".render.html")
    html_path.write_text(html_text, encoding="utf-8")
    try:
        _render_with_playwright(html_path, out, width, scale)
        return
    except Exception as exc:  # noqa: BLE001
        print(f"[提示] Playwright 渲染不可用（{exc}），尝试 Chrome headless...", file=sys.stderr)
    _render_with_chrome(html_path, out, width, scale)
    html_path.unlink(missing_ok=True)


def _render_with_playwright(html_path: Path, out: Path, width: int, scale: int) -> None:
    from playwright.sync_api import sync_playwright  # 缺依赖时抛异常，触发回退

    with sync_playwright() as p:
        browser = p.chromium.launch(
            headless=True, args=["--no-sandbox", "--font-render-hinting=none"]
        )
        page = browser.new_page(
            viewport={"width": width, "height": 1000}, device_scale_factor=scale
        )
        page.goto(html_path.as_uri(), wait_until="networkidle")
        page.evaluate("document.fonts.ready")
        page.wait_for_timeout(400)
        height = page.evaluate("document.querySelector('.wrap').scrollHeight")
        page.set_viewport_size({"width": width, "height": height})
        page.screenshot(path=str(out), full_page=True)
        browser.close()
    print(f"[OK] Playwright 渲染完成 -> {out}")


def _render_with_chrome(html_path: Path, out: Path, width: int, scale: int) -> None:
    chrome = shutil.which("google-chrome") or shutil.which("chromium") or shutil.which("chromium-browser")
    if not chrome:
        raise RuntimeError(
            "未找到 Playwright 或 Chrome/Chromium。请安装其一，或用 --html-only 生成 HTML 后手动截图。"
        )
    # Chrome headless 的 --screenshot 按窗口尺寸出图，无法像 Playwright 那样精确取内容高。
    # 这里给一个足够大的高度，再用 PIL 按纸张底色裁掉底部多余空白。
    tmp = out.with_suffix(".raw.png")
    subprocess.run(
        [chrome, "--headless", "--no-sandbox", "--disable-gpu", "--hide-scrollbars",
         f"--force-device-scale-factor={scale}", f"--window-size={width},12000",
         f"--screenshot={tmp}", html_path.as_uri()],
        capture_output=True, text=True, timeout=120, check=True,
    )
    try:
        from PIL import Image
        im = Image.open(tmp).convert("RGB")
        px = im.load()
        # 从底部向上找最后一行「非纸色」像素（纸色约 #FBF8F3）
        last = im.height - 1
        for y in range(im.height - 1, -1, -1):
            if any(not (px[x, y][0] > 235 and px[x, y][1] > 230 and px[x, y][2] > 225)
                   for x in range(0, im.width, 8)):
                last = y
                break
        im.crop((0, 0, im.width, min(im.height, last + int(40 * scale)))).save(out)
        tmp.unlink(missing_ok=True)
    except ImportError:
        shutil.move(str(tmp), str(out))
    print(f"[OK] Chrome headless 渲染完成 -> {out}")


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main() -> int:
    ap = argparse.ArgumentParser(description="三爻版本更新志海报生成器")
    ap.add_argument("--fetch", action="store_true", help="从 GitHub API 重新拉取 Release（默认用随仓库的 versions.json）")
    ap.add_argument("--repo", default=DEFAULT_REPO, help=f"GitHub 仓库（默认 {DEFAULT_REPO}）")
    ap.add_argument("--data", type=Path, default=HERE / "versions.json", help="离线数据文件")
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT, help="输出 PNG 路径")
    ap.add_argument("--width", type=int, default=1000, help="海报宽度 px（默认 1000）")
    ap.add_argument("--scale", type=int, default=2, help="渲染缩放倍率（默认 2，即 2x 清晰度）")
    ap.add_argument("--html-only", action="store_true", help="只生成 HTML，不渲染 PNG")
    ap.add_argument("--html-out", type=Path, default=None, help="HTML 输出路径（--html-only 时默认用 --out 的 .html）")
    args = ap.parse_args()

    if args.fetch:
        token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
        print(f"[取数据] 从 GitHub 拉取 {args.repo} 的 Release...")
        releases = fetch_releases(args.repo, token)
        versions = parse_versions(releases)
        args.data.write_text(json.dumps(versions, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"[取数据] 解析出 {len(versions)} 个版本，已更新 {args.data}")
    else:
        if not args.data.exists():
            print(f"[错误] 数据文件不存在：{args.data}（可加 --fetch 联网生成）", file=sys.stderr)
            return 1
        versions = load_versions(args.data)
        print(f"[取数据] 读取 {args.data}，共 {len(versions)} 个版本")

    html_text = build_html(versions)

    if args.html_only:
        html_out = args.html_out or args.out.with_suffix(".html")
        html_out.write_text(html_text, encoding="utf-8")
        print(f"[OK] HTML 已生成 -> {html_out}")
        return 0

    args.out.parent.mkdir(parents=True, exist_ok=True)
    render_png(html_text, args.out, args.width, args.scale)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
