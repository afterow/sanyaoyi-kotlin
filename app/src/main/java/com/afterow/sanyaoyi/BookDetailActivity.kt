package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.BookCatalog
import com.afterow.sanyaoyi.widgets.RoundedImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** 学堂 · 书籍详情 */
class BookDetailActivity : AppCompatActivity() {

    private lateinit var bookName: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_book_detail)
        bookName = intent.getStringExtra("bookName").orEmpty()
        val book = BookCatalog.find(bookName) ?: run { finish(); return }

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<TextView>(R.id.detailName).text = book.name
        findViewById<TextView>(R.id.detailAuthor).text = book.author
        findViewById<TextView>(R.id.detailEra).text = book.era.ifEmpty { "古籍典籍" }
        findViewById<TextView>(R.id.detailWords).text = formatNum(book.words)
        findViewById<TextView>(R.id.detailChapters).text = book.chapters
        findViewById<TextView>(R.id.detailIntro).text = book.intro.ifEmpty { "暂无叙录。" }

        // 封面是 assets 里的 webp；解码放后台，避免首帧主线程读文件
        val coverView = findViewById<RoundedImageView>(R.id.detailCover)
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    assets.open(book.coverPath).use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (bmp != null && !isFinishing) coverView.setImageBitmap(bmp)
        }

        val readAction = View.OnClickListener {
            startActivity(BookReaderActivity.createIntent(this, bookName))
        }
        findViewById<View>(R.id.btnToc).setOnClickListener {
            startActivity(BookReaderActivity.createIntent(this, bookName, openToc = true))
        }
        findViewById<View>(R.id.btnRead).setOnClickListener(readAction)
    }

    private fun formatNum(s: String): String = try {
        val n = s.toInt()
        if (n >= 10000) String.format(Locale.CHINA, "%.1f万", n / 10000f) else s
    } catch (e: Exception) { s }

    companion object {
        fun createIntent(context: Context, bookName: String): Intent =
            Intent(context, BookDetailActivity::class.java).putExtra("bookName", bookName)
    }
}
