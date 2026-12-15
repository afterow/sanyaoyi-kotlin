package com.afterow.sanyaoyi.tabs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.data.BookInfo
import com.afterow.sanyaoyi.widgets.RoundedImageView

/** 学堂 · 书籍网格适配器 */
class BookAdapter(
    private val books: List<BookInfo>,
    private val onClick: (BookInfo) -> Unit
) : RecyclerView.Adapter<BookAdapter.VH>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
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
            loadCover(itemView.context, book)
            itemView.setOnClickListener { onClick(book) }
        }

        private fun loadCover(context: Context, book: BookInfo) {
            try {
                context.assets.open(book.coverPath).use { input ->
                    val src = BitmapFactory.decodeStream(input)
                    // 封面素材四周有统一白边，裁掉让书本铺满书封、立在隔板上
                    val bookBody = Bitmap.createBitmap(src, 58, 30, 230, 339)
                    cover.setImageBitmap(bookBody)
                }
            } catch (e: Exception) {
                cover.setImageResource(R.drawable.bg_book_item)
            }
        }
    }
}
