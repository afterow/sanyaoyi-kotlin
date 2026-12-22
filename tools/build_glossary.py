#!/usr/bin/env python3
"""生成「盘面术语 → 古籍原文」索引 assets/glossary.json。

数据全部来自仓库自带的 217 册古籍正文（assets/books/*.br，Brotli 压缩），
脚本只做检索与摘句，不写任何虚构引文。

用法：
    python3 tools/build_glossary.py            # 写入 app/src/main/assets/glossary.json
    python3 tools/build_glossary.py --dry-run  # 只打印统计，不落盘

要点：
1. 正文先按 BookReaderActivity.loadText 的同一套规则规整（去行首全角缩进、重加 1~2 个全角空格），
   否则记录下来的字符偏移在阅读器里会错位；
2. 出处按书目优先级排序，命理类原典优先，同一本书只留一条；
3. 摘句取术语所在整句，句长上限 88 字，超出前后截断；
4. 章节标题按 BookToc 的四条正则近似还原，找不到就留空。
"""

import argparse
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
CATALOG_KT = os.path.join(ROOT, "app", "src", "main", "java", "com", "afterow", "sanyaoyi", "data", "BookCatalog.kt")
SHENSHA_KT = os.path.join(ROOT, "app", "src", "main", "java", "com", "afterow", "sanyaoyi", "utils", "ShenShaTables.kt")
# 神煞全集的权威来源：ShenSha.ORDER 比 ShenShaTables.ORDER 多 14 个（八专日、九丑日、
# 十灵日、六秀日、孤鸾煞、魁罡日、天转日、地转日、天赦日、四废日、童子煞、十恶大败、
# 阴差阳错、金神），盘面上这些词同样可点，索引必须一起收
SHENSHA_FULL_KT = os.path.join(ROOT, "app", "src", "main", "java", "com", "afterow", "sanyaoyi", "utils", "ShenSha.kt")
OUT = os.path.join(ASSETS, "glossary.json")

# 书目优先级：命理原典在前，同一术语优先引这些书
BOOK_PRIORITY = [
    "三命通会", "渊海子平", "神峰通考", "子平真诠", "穷通宝鉴",
    "玉照定真经", "星学大成", "滴天髓", "命理约言", "星平会海",
]

# 十神：盘面「十神」行直接点击的词
SHISHEN = ["比肩", "劫财", "食神", "伤官", "偏财", "正财", "七杀", "正官", "偏印", "正印"]

# 十神别称与合称（古书里更常用的写法，一并收，评论区/其他页面按原名查得到）
SHISHEN_ALIAS = ["偏官", "枭神", "印绶", "阳刃"]
SHISHEN_GROUP = ["官杀", "财星", "食伤", "印星", "比劫"]

# 命理结构术语：盘面不直接可点，但在「术语索引」里可查，出处同样来自古籍原文
STRUCT_TERMS = [
    # 排盘基本构件
    "日主", "日元", "月令", "干支", "天干", "地支", "五行", "阴阳", "纳音", "藏干",
    "透干", "通根", "得令", "旺相休囚死", "十二长生", "长生", "沐浴", "冠带", "临官", "帝旺",
    "胎元", "胎息", "命宫", "身宫", "空亡", "旬空", "神煞", "十神",
    # 论命取用
    "用神", "忌神", "喜神", "仇神", "闲神", "格局", "从格", "化格", "专旺",
    "身旺", "身弱", "调候", "扶抑", "通关", "病药",
    # 生克刑冲合会
    "相生", "相克", "三合", "三会", "六合", "六冲", "三刑", "六害",
    # 六亲宫位与运程
    "六亲", "夫妻宫", "子女宫", "父母宫", "兄弟宫", "大运", "小运", "流年", "流月", "起运", "交运",
]

# 检索时跳过过于靠前的目录区（很多书开头就是全书目录，引出来没意义）
SKIP_HEAD = 800


def load_catalog():
    """解析 BookCatalog.kt，取 (书名, 封面 id, 分类)。"""
    src = open(CATALOG_KT, encoding="utf-8").read()
    books = []
    for m in re.finditer(r'BookInfo\(\s*\d+,\s*"([^"]+)",\s*"([^"]*)",\s*"([a-z]+_\d+)"[^)]*?"([山医命相卜])"\)', src):
        books.append((m.group(1), m.group(3), m.group(4)))
    return books


def _ordered_names(path):
    """取某个 Kotlin 文件里 ORDER 列表的全部字符串。"""
    if not os.path.exists(path):
        return []
    src = open(path, encoding="utf-8").read()
    m = re.search(r"val ORDER: List<String> = listOf\((.*?)\n\s*\)", src, re.S)
    return re.findall(r'"([^"]+)"', m.group(1)) if m else []


def load_shensha():
    """神煞全集：ShenSha.ORDER（55）优先，再并上 ShenShaTables.ORDER（41）。"""
    names = _ordered_names(SHENSHA_FULL_KT)
    names = [n for n in names if re.fullmatch(r"[\u4e00-\u9fa5]{2,5}", n)]
    for n in _ordered_names(SHENSHA_KT):
        if n not in names and re.fullmatch(r"[\u4e00-\u9fa5]{2,5}", n):
            names.append(n)
    return names


def read_br(path):
    import brotli
    with open(path, "rb") as f:
        return brotli.decompress(f.read()).decode("utf-8", errors="ignore")


def normalize(raw):
    """与 BookReaderActivity.loadText 等价的规整：偏移必须与阅读器显示文本一致。"""
    out = []
    for line in raw.splitlines():
        trimmed = line.lstrip("\u3000 ")
        if not trimmed:
            out.append("")
            continue
        indent_len = len(line) - len(trimmed)
        indent = "\u3000\u3000" if indent_len >= 4 else ("\u3000" if indent_len >= 2 else "")
        out.append(indent + trimmed)
    return "\n".join(out)


# ---- 章节标题（BookToc 的四条正则，Python 侧近似还原） ----
RE_BRACKET = re.compile(r"^[《【][^》】]{1,16}[》][\s\u3000]{0,4}\S{0,6}$|^【[^】]{1,16}】[\s\u3000]{0,4}\S{0,6}$")
RE_JUAN = re.compile(r"^.{0,8}卷[一二三四五六七八九十百上中下]{1,4}.*$")
RE_NUM = re.compile(r"^[一二三四五六七八九十百]{1,4}[、.．]\s*\S{1,14}$")
RE_CHAPTER = re.compile(r"^第[一二三四五六七八九十百0-9]{1,4}[章回篇节卷]\s*\S{0,14}$")
RE_SHORT = re.compile(r".*(篇|论|赋|诀|歌|序|例|述|说|辨|解)$")


def is_title(s):
    if RE_BRACKET.match(s) or RE_CHAPTER.match(s):
        return True
    if RE_JUAN.match(s) and len(s) <= 20:
        return True
    if RE_NUM.match(s):
        return True
    if 2 <= len(s) <= 12 and RE_SHORT.match(s):
        return True
    return False


def titles_of(text):
    """返回 [(offset, title)]，按 offset 递增。"""
    items = []
    offset = 0
    for raw in text.split("\n"):
        line = raw.strip("\u3000 ")
        compact = re.sub(r"[\s\u3000]", "", line)
        if compact and is_title(compact):
            title = re.sub(r"[《》【】]", "", compact)
            title = re.sub(r"^第[一二三四五六七八九十百0-9]{1,4}[章回篇节卷]", "", title).strip("\u3000 .．、")
            if 2 <= len(title) <= 18:
                items.append((offset, title))
        offset += len(raw) + 1
    return items


def section_at(titles, offset):
    """取 offset 之前最近的章节标题。"""
    name = ""
    for pos, title in titles:
        if pos <= offset:
            name = title
        else:
            break
    return name


PARA_END = "。！？；\n"


def sentence_at(text, pos, limit=88):
    """截取 pos 所在整句（术语落在句中）。"""
    start = pos
    floor = max(0, pos - 60)
    while start > floor and text[start - 1] not in PARA_END:
        start -= 1
    end = pos
    ceil = min(len(text), pos + limit + 60)
    while end < ceil and text[end] not in PARA_END:
        end += 1
    snippet = text[start:end].strip()
    snippet = re.sub(r"[ \u3000]+", "", snippet)
    if len(snippet) > limit:
        # 太长就围绕术语截取，保留术语本身
        rel = pos - start
        head = max(0, rel - limit // 2)
        snippet = snippet[head:head + limit] + "…"
    return snippet


# 「更像在讲这个术语」的句式特征，用来在多处出现里挑一条
DEF_MARKERS = ("主", "曰", "为", "名", "即", "谓", "云", "是")


def pick_occurrence(text, term, titles):
    """在多处出现里挑「最像在讲这个术语」的一条。

    打分优先级：所在章节标题就是讲这个术语（最强信号） > 术语位于句首 >
    句中出现「者/即/主/为/乃」定义句式 > 附近有释义用字。
    """
    scored = []
    for m in re.finditer(re.escape(term), text):
        pos = m.start()
        if pos < SKIP_HEAD:
            continue
        score = 0.0
        # 章节标题命中：如《三命通会·论天乙贵人》
        head = section_at(titles, pos)
        if head and (term in head or (len(head) >= 2 and head.strip("论说解") in term)):
            score += 8
        # 术语是否在句首（前面就是句读）
        sent_start = pos
        while sent_start > 0 and text[sent_start - 1] not in PARA_END:
            sent_start -= 1
        if pos - sent_start <= 10:
            score += 4
        # 定义句式
        if text[pos + len(term):pos + len(term) + 2].startswith(("者", "即", "主", "为", "乃")):
            score += 3
        window = text[max(0, pos - 12):pos + 24]
        score += 0.5 * sum(1 for k in DEF_MARKERS if k in window)
        # 同一本书里越靠前越可能是定义处
        score -= pos / max(len(text), 1)
        scored.append((score, pos))
    scored.sort(reverse=True)
    return [p for _s, p in scored]


def usable_snippet(snippet, term):
    """摘句至少要讲点东西：只有术语本身、或只剩标点的句子丢弃。"""
    if len(snippet) < 12:
        return False
    core = snippet.strip("「」『』（）()：:，,。、；;… \u3000")
    if core == term or core.replace(term, "") in ("", "者", "也", "煞"):
        return False
    return True


# 古籍里常省字：十灵日多写作「十灵」、德秀贵人常只称「德秀」、孤鸾煞称「孤鸾」
SUFFIXES = ("贵人", "日", "煞", "神", "星")

# 这些核心词在古籍里另有常用义（太极=太初、国印=六国印、童子=小孩…），省字检索误命中率高，不别名
AMBIGUOUS_CORES = {"太极", "天乙", "国印", "福星", "天转", "童子", "文昌"}

# 异体写法：古籍里常用另一种写法的，按别名再检索一次
ALIASES = {
    "阴差阳错": ["阴错阳差"],
    "披麻": ["披麻煞"],
}


def variants(term):
    """术语的检索变体：原名优先，其次异体写法，最后去掉日/煞/贵人这类后缀。"""
    out = [term] + ALIASES.get(term, [])
    for suf in SUFFIXES:
        core = term[: -len(suf)] if term.endswith(suf) else ""
        if len(core) >= 2 and core not in AMBIGUOUS_CORES:
            out.append(core)
    return list(dict.fromkeys(out))


def looks_defining(text, pos, variant):
    """省字命中是否像在讲这个术语：后接者/乃/为/曰/杀/煞，或句中就在说「命」。"""
    tail = text[pos + len(variant):pos + len(variant) + 1]
    if tail in ("者", "乃", "为", "曰", "即", "杀", "煞", "日", "贵"):
        return True
    return "命" in text[max(0, pos - 10):pos + 12]


def quality(text, pos, anchor, head, snippet):
    """一句话有多像「在解释这个术语」：章节标题就是它最重，其次是定义句式和长度合适。"""
    score = 0.0
    if head and (anchor in head or (len(head) >= 2 and head.strip("论说解") in anchor)):
        score += 3
    tail = text[pos + len(anchor):pos + len(anchor) + 2]
    if tail.startswith(("者", "即", "主", "为", "乃", "曰")):
        score += 2
    window = text[max(0, pos - 10):pos + 26]
    score += 0.35 * sum(1 for k in DEF_MARKERS if k in window)
    if 14 <= len(snippet) <= 64:
        score += 1
    return score


def build():
    catalog = {cover: (name, cat) for name, cover, cat in load_catalog()}
    terms = load_shensha() + SHISHEN + SHISHEN_ALIAS + SHISHEN_GROUP + STRUCT_TERMS
    # 单字词在古籍里到处都是，摘出来没有释义价值；统一只收两字及以上
    terms = [t for t in dict.fromkeys(terms) if len(t) >= 2]

    # 按优先级排书：命理原典 → 其他命类 → 卜类 → 其余
    def rank(name, cat):
        if name in BOOK_PRIORITY:
            return BOOK_PRIORITY.index(name)
        if cat == "命":
            return 100
        if cat == "卜":
            return 200
        return 300

    order = sorted(catalog.items(), key=lambda kv: rank(kv[1][0], kv[1][1]))

    texts = {}
    titles = {}
    loaded = 0
    for cover, (name, _cat) in order:
        path = os.path.join(BOOKS_DIR, cover + ".br")
        if not os.path.exists(path):
            continue
        try:
            text = normalize(read_br(path))
        except Exception as e:  # 损坏文件跳过，不阻断生成
            print(f"  跳过 {name}: {e}", file=sys.stderr)
            continue
        texts[name] = text
        titles[name] = titles_of(text)
        loaded += 1
    print(f"已载入 {loaded} 册正文")

    result = {}
    missing = []
    for term in terms:
        # 每本书最多留一条候选，最后统一按「像不像在解释这个术语」排序，
        # 避免只因为某本书排得靠前，就把一句顺口提到的句子放到第一位
        cands = []
        for idx, (cover, (name, cat)) in enumerate(order):
            text = texts.get(name)
            if not text:
                continue
            # 命理书（命类 + 命理原典）之外的引用要更严格：丹道、风水、六壬里的同名词往往是别义，
            # 只有句子明确在定义这个术语（章节标题命中或定义句式）才认
            lenient = cat == "命" or name in BOOK_PRIORITY
            hit = None  # (pos, anchor)
            for variant in variants(term):
                is_alias = variant in ALIASES.get(term, [])
                # 省字写法歧义大（「童子」可能是小孩、「六秀」可能是分金），只在命理书里认；
                # 异体写法（阴错阳差、披麻煞）是同一个词，不限书目
                if variant != term and not is_alias and cat != "命":
                    continue
                for cand in pick_occurrence(text, variant, titles.get(name, [])):
                    if variant != term and not is_alias and not looks_defining(text, cand, variant):
                        continue
                    if usable_snippet(sentence_at(text, cand), variant):
                        hit = (cand, variant)
                        break
                if hit:
                    break
            if hit is None:
                continue
            pos, anchor = hit
            snippet = sentence_at(text, pos)
            head = section_at(titles.get(name, []), pos)
            item = {
                "b": name,          # 书名
                "c": cover,         # 封面 id（阅读器与列表都用它定位）
                "h": head,          # 所属章节
                "o": pos,           # 字符偏移（与阅读器正文同一坐标系）
                "s": snippet,       # 引文
            }
            # 只有引的是省字写法时才记，避免 JSON 冗余；阅读器按它高亮
            if anchor != term:
                item["a"] = anchor
            # 命理原典优先：同等情况下一律让命类书排在前面，丹道/风水里同名词不算好出处
            q = quality(text, pos, anchor, head, snippet)
            if not lenient and q < 2.0:
                continue
            cands.append((q - rank(name, cat) / 60.0 - idx / 400.0, item))

        cands.sort(key=lambda kv: kv[0], reverse=True)
        sources = [item for _s, item in cands[:3]]
        if sources:
            result[term] = {"src": sources}
        else:
            missing.append(term)

    print(f"收录 {len(result)} 个术语，未找到原文 {len(missing)} 个: {'、'.join(missing[:12])}{'…' if len(missing) > 12 else ''}")
    return {"version": 1, "terms": result}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    data = build()
    total = sum(len(v["src"]) for v in data["terms"].values())
    print(f"共 {total} 条引文")
    if args.dry_run:
        return
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
    print(f"已写入 {OUT}（{os.path.getsize(OUT) // 1024} KB）")


if __name__ == "__main__":
    main()
