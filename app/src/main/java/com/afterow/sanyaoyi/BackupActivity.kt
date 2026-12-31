package com.afterow.sanyaoyi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.databinding.ActivityBackupBinding
import com.afterow.sanyaoyi.data.BackupManager
import com.afterow.sanyaoyi.data.RemoteBackup
import com.afterow.sanyaoyi.data.WebDavClient
import com.afterow.sanyaoyi.data.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 数据备份页：本地导出/导入（SAF）与 WebDAV 上传/列表恢复 */
class BackupActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent = Intent(context, BackupActivity::class.java)
        private const val REQ_EXPORT = 1001
        private const val REQ_IMPORT = 1002
    }

    private lateinit var binding: ActivityBackupBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBackupBinding.inflate(layoutInflater)

        // 状态栏与导航栏都要让位：低分辨率机型用三键导航时，底部内容会被导航栏压住
        val baseTop = binding.root.paddingTop
        val baseBottom = binding.root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(v.paddingLeft, baseTop + bars.top, v.paddingRight, baseBottom + bars.bottom)
            insets
        }
        setContentView(binding.root)

        binding.backButton.setOnClickListener { finish() }
        binding.localExportRow.setOnClickListener { exportLocal() }
        binding.localImportRow.setOnClickListener { pickImportFile() }

        loadConfig()
        binding.webdavSave.setOnClickListener { saveConfig() }
        binding.webdavTest.setOnClickListener { webdavAction { cfg -> WebDavClient.testConnection(cfg); "连接成功" } }
        binding.webdavUpload.setOnClickListener { webdavAction { cfg ->
            val json = BackupManager.export(this@BackupActivity, appVersion())
            val name = WebDavClient.upload(cfg, json)
            "已上传备份：$name"
        } }
        binding.webdavDownload.setOnClickListener { listAndRestore() }
    }

    private fun appVersion(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    }.getOrDefault("")

    private fun status(text: String) { binding.statusText.text = text }

    private fun loadConfig() {
        val c = WebDavConfig.get(this)
        binding.webdavUrl.setText(c.url)
        binding.webdavUser.setText(c.user)
        binding.webdavPassword.setText(c.password)
        binding.webdavFolder.setText(if (c.folder == WebDavConfig.DEFAULT_FOLDER) "" else c.normalizedFolder)
    }

    private fun currentConfigFromInputs(): WebDavConfig.Config {
        val c = WebDavConfig.get(this)
        return WebDavConfig.Config(
            url = binding.webdavUrl.text.toString().trim(),
            user = binding.webdavUser.text.toString().trim(),
            password = binding.webdavPassword.text.toString(),
            folder = binding.webdavFolder.text.toString()
        ).let { if (it.url.isBlank()) c else it }
    }

    private fun saveConfig() {
        val url = binding.webdavUrl.text.toString()
        WebDavConfig.save(
            this,
            url,
            binding.webdavUser.text.toString(),
            binding.webdavPassword.text.toString(),
            binding.webdavFolder.text.toString()
        )
        val plain = url.trim().startsWith("http://", ignoreCase = true)
        Toast.makeText(
            this,
            if (plain) "WebDAV 配置已保存（http 明文连接，账号密码会明文经过网络）" else "WebDAV 配置已保存",
            Toast.LENGTH_SHORT
        ).show()
        status("WebDAV 配置已保存")
    }

    /** 统一的 WebDAV 操作：读输入框配置→后台执行→回主线程反馈 */
    private fun webdavAction(action: suspend (WebDavConfig.Config) -> String) {
        val cfg = currentConfigFromInputs()
        if (!cfg.isValid) {
            Toast.makeText(this, "请先填写 WebDAV 地址与用户名", Toast.LENGTH_SHORT).show()
            return
        }
        status("处理中…")
        lifecycleScope.launch {
            try {
                val message = withContext(Dispatchers.IO) { action(cfg) }
                status(message)
                Toast.makeText(this@BackupActivity, message, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                val msg = "操作失败：${e.message ?: "未知错误"}"
                status(msg)
                Toast.makeText(this@BackupActivity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** 列出远端备份文件，让用户选择后下载恢复 */
    private fun listAndRestore() {
        val cfg = currentConfigFromInputs()
        if (!cfg.isValid) {
            Toast.makeText(this, "请先填写 WebDAV 地址与用户名", Toast.LENGTH_SHORT).show()
            return
        }
        status("正在获取远端备份列表…")
        lifecycleScope.launch {
            try {
                val backups = withContext(Dispatchers.IO) { WebDavClient.listBackups(cfg) }
                if (backups.isEmpty()) {
                    status("远端文件夹内暂无备份文件，请先上传一次")
                    Toast.makeText(this@BackupActivity, "远端文件夹内暂无备份文件", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                showBackupPicker(backups) { chosen -> downloadAndConfirm(cfg, chosen) }
            } catch (e: Exception) {
                val msg = "获取列表失败：${e.message ?: "未知错误"}"
                status(msg)
                Toast.makeText(this@BackupActivity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** 弹窗展示备份文件名列表（时间倒序，最新在前） */
    private fun showBackupPicker(backups: List<RemoteBackup>, onPick: (RemoteBackup) -> Unit) {
        val labels = backups.map { b ->
            val time = b.name.removePrefix("backup_").removeSuffix(".json").replace('_', ' ')
            "$time\n${b.size / 1024} KB"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("选择要恢复的备份")
            .setItems(labels) { _, which -> onPick(backups[which]) }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 下载选中的备份并弹窗确认导入 */
    private fun downloadAndConfirm(cfg: WebDavConfig.Config, backup: RemoteBackup) {
        status("正在下载 ${backup.name}…")
        lifecycleScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { WebDavClient.download(cfg, backup.name) }
                withContext(Dispatchers.Main) { confirmImport(json) }
            } catch (e: Exception) {
                val msg = "下载失败：${e.message ?: "未知错误"}"
                status(msg)
                Toast.makeText(this@BackupActivity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun exportLocal() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "sanyaoyi-backup-${java.time.LocalDate.now()}.json")
        }
        startActivityForResult(intent, REQ_EXPORT)
    }

    @Suppress("DEPRECATION")
    private fun pickImportFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQ_IMPORT)
    }

    @Suppress("DEPRECATION")
    @Deprecated("兼容旧 startActivityForResult 回调")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQ_EXPORT -> writeExport(uri)
            REQ_IMPORT -> readImport(uri)
        }
    }

    private fun writeExport(uri: Uri) {
        status("正在导出…")
        lifecycleScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { BackupManager.export(this@BackupActivity, appVersion()) }
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: throw Exception("无法写入所选文件")
                }
                val msg = "导出成功：${BackupManager.inspect(json).recordCount} 条卦例"
                status(msg)
                Toast.makeText(this@BackupActivity, msg, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                status("导出失败：${e.message}")
            }
        }
    }

    private fun readImport(uri: Uri) {
        status("正在读取备份…")
        lifecycleScope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw Exception("无法读取所选文件")
                }
                withContext(Dispatchers.Main) { confirmImport(json) }
            } catch (e: Exception) {
                status("读取失败：${e.message}")
            }
        }
    }

    private fun confirmImport(json: String) {
        val summary = try {
            BackupManager.inspect(json)
        } catch (e: Exception) {
            status("备份文件无效：${e.message}")
            Toast.makeText(this, "备份文件无效：${e.message}", Toast.LENGTH_LONG).show()
            return
        }
        val message = buildString {
            append("备份时间：${summary.exportedAt.ifBlank { "未知" }}\n")
            append("来源版本：${summary.appVersion.ifBlank { "未知" }}\n")
            append("卦例：${summary.recordCount} 条 · 配置项：${summary.prefCount} 项\n\n")
            append("导入将合并去重，不会删除现有数据。是否继续？")
        }
        AlertDialog.Builder(this)
            .setTitle("导入备份")
            .setMessage(message)
            .setNegativeButton("取消", null)
            .setPositiveButton("导入") { _, _ -> doImport(json) }
            .show()
    }

    private fun doImport(json: String) {
        status("正在导入…")
        lifecycleScope.launch {
            try {
                val (added, skipped) = withContext(Dispatchers.IO) { BackupManager.import(this@BackupActivity, json) }
                val msg = "导入完成：新增 $added 条卦例，跳过重复 $skipped 条"
                status(msg)
                Toast.makeText(this@BackupActivity, msg, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                status("导入失败：${e.message}")
                Toast.makeText(this@BackupActivity, "导入失败：${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
