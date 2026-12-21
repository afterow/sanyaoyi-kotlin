package com.afterow.sanyaoyi.tabs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.data.BookInfo
import com.afterow.sanyaoyi.widgets.RoundedImageView

/**
 * 书籍封面缓存与解码。
 *
 * 原实现每次 onBindViewHolder 都执行 assets.open + decodeStream + createBitmap，
 * 快速滑动时反复解码裁剪、分配 Bitmap，造成 GC 抖动与掉帧。这里用 LruCache
 * 缓存裁剪后的封面：同一张只解码一次，滑动回来直接命中缓存，消除重复解码。
 * 裁剪坐标与原实现一致（58,30,230,339），显示效果不变。
 */
private object CoverCache {
    /** 预热是否在跑，避免重复起线程 */
    private val warming = java.util.concurrent.atomic.AtomicBoolean(false)

    // 裁剪后 230x339 ARGB_8888 约 312KB/张，8MB 约可缓存 26 张
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun get(path: String): Bitmap? = synchronized(this) { cache.get(path) }

    /**
     * 后台预热一批封面：真机上滚动时 onBind 直接命中缓存，不必在主线程解码。
     * 只跑一次单线程、低优先级，失败静默（onBind 仍有同步兜底）。
     */
    fun prewarm(context: Context, books: List<BookInfo>) {
        if (books.isEmpty()) return
        if (!warming.compareAndSet(false, true)) return
        val app = context.applicationContext
        Thread({
            try {
                // LruCache 只有 8MB（约 26 张），预热前 24 张即可覆盖首屏与一屏滚动
                books.take(24).forEach { book -> if (get(book.coverPath) == null) getOrDecode(app, book) }
            } finally {
                warming.set(false)
            }
        }, "book-cover-prewarm").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    fun getOrDecode(context: Context, book: BookInfo): Bitmap? {
        val cached = get(book.coverPath)
        if (cached != null) return cached
        val bmp = try {
            context.assets.open(book.coverPath).use { input ->
                val src = BitmapFactory.decodeStream(input) ?: return null
                // 封面素材四周有统一白边，裁掉让书本铺满书封、立在隔板上
                val body = Bitmap.createBitmap(src, 58, 30, 230, 339)
                if (body !== src) src.recycle()
                body
            }
        } catch (e: Exception) {
            null
        }
        if (bmp != null) {
            synchronized(this) {
                if (cache.get(book.coverPath) == null) cache.put(book.coverPath, bmp)
            }
        }
        return bmp
    }
}

/** 学堂 · 书籍网格适配器 */
class BookAdapter(
    private val books: List<BookInfo>,
    private val onClick: (BookInfo) -> Unit
) : RecyclerView.Adapter<BookAdapter.VH>() {

    private var prewarmed = false

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        // 第一次建行时把封面塞到后台预解码，之后的绑定基本都命中缓存
        if (!prewarmed) {
            prewarmed = true
            CoverCache.prewarm(parent.context, books)
        }
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_book, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(books[position])

    override fun getItemCount(): Int = books.size

    inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cover = itemView.findViewById<RoundedImageView>(R.id.bookCover)
        private val name = itemView.findViewById<TextView>(R.id.bookName)
        private val author = itemView.findViewById<TextView>(R.id.bookAuthor)

        fun bind(book: BookInfo) {
            name.text = book.name
            author.text = book.author
            itemView.setOnClickListener { onClick(book) }
            val bmp = CoverCache.getOrDecode(itemView.context, book)
            if (bmp != null) cover.setImageBitmap(bmp)
            else cover.setImageResource(R.drawable.bg_book_item)
        }
    }
}
