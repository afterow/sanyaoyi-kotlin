package com.afterow.sanyaoyi

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.databinding.ActivityChangelogBinding
import com.afterow.sanyaoyi.databinding.ItemChangelogBinding
import org.json.JSONArray

/**
 * 更新日志：离线读取 assets/changelog.json，按版本倒序列出各版本改动。
 *
 * 数据由 tools/export_app_changelog.py 从 git 标签之间的提交生成，随包分发；
 * 页面不联网，末行的链接只是给出完整 Release 与下载入口。
 */
class ChangelogActivity : AppCompatActivity() {

    companion object {
        private const val RELEASES_URL = "https://github.com/afterow/sanyaoyi-kotlin/releases"

        fun createIntent(context: Context): Intent = Intent(context, ChangelogActivity::class.java)
    }

    /** 一个版本：版本号、日期与该版本的改动条目 */
    data class Entry(val version: String, val date: String, val items: List<String>)

    private lateinit var binding: ActivityChangelogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChangelogBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.changelogRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val entries = loadEntries()
        val current = currentVersionName()
        binding.changelogBack.setOnClickListener { finish() }
        binding.changelogSubtitle.text = if (entries.isEmpty()) {
            "每个版本改了什么"
        } else {
            "共 ${entries.size} 个版本 · 截至 ${entries.first().date}"
        }
        binding.changelogList.layoutManager = LinearLayoutManager(this)
        binding.changelogList.adapter = ChangelogAdapter(entries, current)
        binding.changelogRepoLink.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "没有可打开链接的应用", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun currentVersionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull().orEmpty()

    /** 读随包的版本记录；解析失败时返回空表，页面退化成「暂无记录」而不崩 */
    private fun loadEntries(): List<Entry> = runCatching {
        val raw = assets.open("changelog.json").bufferedReader().use { it.readText() }
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val version = obj.optString("ver")
            if (version.isBlank()) return@mapNotNull null
            val items = obj.optJSONArray("items")
            Entry(
                version = version,
                date = obj.optString("date"),
                items = if (items == null) emptyList()
                else (0 until items.length()).map { items.optString(it) }.filter { it.isNotBlank() }
            )
        }
    }.getOrDefault(emptyList())

    private class ChangelogAdapter(
        private val entries: List<Entry>,
        private val currentVersion: String
    ) : RecyclerView.Adapter<ChangelogAdapter.Holder>() {

        class Holder(val binding: ItemChangelogBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemChangelogBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = entries.size

        /** 把提交里的 feat(scope): 说明 换成中文小标题，读起来不像提交日志 */
        private fun pretty(raw: String): String {
            val withScope = Regex("^([A-Za-z]+)\\(([^)]*)\\):\\s*").find(raw)
            if (withScope != null) {
                val label = labelOf(withScope.groupValues[1])
                var body = raw.substring(withScope.range.last + 1)
                // 避免出现「新增 …：新增 …」这种重复
                if (label == "新增") body = body.removePrefix("新增").trim()
                return "$label ${withScope.groupValues[2]}：$body"
            }
            val plain = Regex("^([A-Za-z]+):\\s*").find(raw)
            if (plain != null) {
                return "${labelOf(plain.groupValues[1])}：${raw.substring(plain.range.last + 1)}"
            }
            return raw
        }

        private fun labelOf(type: String): String = when (type.lowercase()) {
            "feat" -> "新增"
            "fix" -> "修复"
            "perf" -> "优化"
            "style" -> "样式"
            else -> type
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = entries[position]
            val binding = holder.binding
            binding.versionName.text = "v${entry.version}"
            binding.versionDate.text = entry.date
            binding.versionCurrent.visibility =
                if (entry.version == currentVersion) android.view.View.VISIBLE else android.view.View.GONE
            // 一条改动一行，前置圆点；空条目时退回一句占位，避免出现空白卡
            binding.versionItems.text = if (entry.items.isEmpty()) "· 维护性发版"
            else entry.items.joinToString("\n") { "· ${pretty(it)}" }
        }
    }
}
