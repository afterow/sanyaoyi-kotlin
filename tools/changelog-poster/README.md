# 版本更新志海报生成器

把 `sanyaoyi-kotlin` 的 GitHub Release 变更日志整理成一张紫垣水墨风格的时间线海报（PNG）。

## 生成逻辑

1. **取数据**：从 GitHub Releases API 拉取全部 Release（每个正文都带「最近 10 个提交」的变更日志），或读取随仓库附带的 `versions.json`（离线、可复现）。
2. **解析**：以每个 Release 的「触发提交」message 作为该版本更新说明，去掉 `升X.Y.Z` 尾巴与纯版本号提交；纯版本号提交（如 `chore: 升至 v1.16.1`）用脚本里的 `MANUAL_OVERRIDES` 兜底。按版本号倒序。
3. **渲染**：拼一份自包含 HTML（内嵌 CSS、用系统 Noto CJK 字体），再用无头浏览器按内容高度截成长图（2x 清晰度）。

配色沿用应用的「紫垣」纸墨风格：`#FBF8F3` 纸底、`#7B5BC7` 紫垣紫、`#4A327E` 深紫标题，并按 `feat / fix / perf / style / docs` 分色徽章。

## 用法

```bash
# 用随仓库附带的数据生成（离线，可复现现有海报）
python3 tools/changelog-poster/make_poster.py

# 从 GitHub 重新拉取最新 Release 再生成（需要网络；token 可选，用于提额/私有库）
GH_TOKEN=xxx python3 tools/changelog-poster/make_poster.py --fetch

# 自定义输出 / 宽度 / 缩放
python3 tools/changelog-poster/make_poster.py --out poster.png --width 1000 --scale 2

# 只要 HTML（不依赖浏览器）
python3 tools/changelog-poster/make_poster.py --html-only --html-out poster.html
```

默认输出：`tools/changelog-poster/三爻_版本更新志.png`

## 依赖

- 取数据 / 解析 / 生成 HTML：**仅 Python 3 标准库**。
- 渲染 PNG：优先 **Playwright**（`pip install playwright && playwright install chromium`），否则回退到系统 **Chrome / Chromium** 的 `--headless --screenshot`。两者都没有时用 `--html-only` 生成 HTML，手动截图即可。

## 文件

- `make_poster.py` —— 生成器（取数 / 解析 / 渲染一体）
- `versions.json` —— 版本数据快照（离线来源；`--fetch` 会覆盖更新）
