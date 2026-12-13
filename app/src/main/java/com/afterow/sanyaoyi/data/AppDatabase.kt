package com.afterow.sanyaoyi.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService

@Database(
    entities = [DivinationRecord::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun recordDao(): DivinationRecordDao

    companion object {
        private const val DB_NAME = "sanyaoyi.db"

        /** 数据库读写统一放到单线程，避免占用主线程 */
        val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()

        /** v2：卦例补充占问之事、断语、反馈 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE divination_record ADD COLUMN question TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE divination_record ADD COLUMN judgment TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE divination_record ADD COLUMN feedback TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}