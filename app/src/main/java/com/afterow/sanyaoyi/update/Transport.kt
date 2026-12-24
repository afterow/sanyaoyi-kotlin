package com.afterow.sanyaoyi.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * 下载通道：只做「按 Range 取一段字节」和「问总长」两件事，抽成接口方便单测注入假网络。
 */
interface Transport {

    /** 把 [start]..[end] 这段字节读出来交给 [sink]；拿不到完整区间就抛异常 */
    fun fetch(url: String, start: Long, end: Long, sink: (ByteArray, Int) -> Unit)

    /** 问文件总长；拿不到返回 -1 */
    fun totalSize(url: String): Long
}

/**
 * 真实网络：GitHub 的 releases/download 会 302 到 objects.githubusercontent.com，
 * 那条 CDN 支持 Range（206 + Content-Range），镜像站是透传的，所以分片请求两边都能用。
 */
class HttpTransport : Transport {

    override fun fetch(url: String, start: Long, end: Long, sink: (ByteArray, Int) -> Unit) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("Range", "bytes=$start-$end")
        }
        try {
            val code = conn.responseCode
            // 多数情况是 206；不支持 Range 的源会回 200 整包，只有从头取时才凑合能用
            if (code != HttpURLConnection.HTTP_PARTIAL && !(code == HttpURLConnection.HTTP_OK && start == 0L)) {
                error("HTTP $code")
            }
            var remain = end - start + 1
            val buf = ByteArray(BUFFER_BYTES)
            conn.inputStream.use { input ->
                while (remain > 0) {
                    val want = minOf(buf.size.toLong(), remain).toInt()
                    val n = input.read(buf, 0, want)
                    if (n <= 0) break
                    sink(buf, n)
                    remain -= n
                }
            }
            if (remain > 0) error("连接提前中断，还差 $remain 字节")
        } finally {
            conn.disconnect()
        }
    }

    override fun totalSize(url: String): Long {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", UA)
            // 用 0-0 而不是 HEAD：部分镜像不实现 HEAD，但 Content-Range 里一样有总长
            setRequestProperty("Range", "bytes=0-0")
        }
        return try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_PARTIAL && code != HttpURLConnection.HTTP_OK) return -1
            val range = conn.getHeaderField("Content-Range")
            val total = range?.substringAfter('/', "")?.trim()?.toLongOrNull()
            total?.takeIf { it > 0 } ?: conn.contentLengthLong
        } catch (t: Throwable) {
            -1
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 8000
        const val READ_TIMEOUT_MS = 15000
        const val BUFFER_BYTES = 64 * 1024
        const val UA = "sanyaoyi-android"
    }
}

/** 一个源的试读结果：只用来排序，不参与校验 */
data class Probe(val url: String, val millis: Long, val bytes: Long, val failed: Boolean) {
    val bytesPerSecond: Long get() = bytes * 1000 / maxOf(millis, 1)
    val speedText: String
        get() = if (failed) "不可用" else String.format(Locale.ROOT, "%.0f KB/s", bytesPerSecond / 1024.0)
}

/**
 * 下载源测速：并发试读一小段，按实测速度排序。
 *
 * 为什么必须测：GitHub 直连在国内常被限到几十 KB/s，而镜像顺序又是写死的，
 * 固定顺序会让用户一直等最慢的那个。测速成本是每个源读 512KB，最多几秒。
 */
object SourceProbe {

    /** 试读长度：够区分快慢，又不会在小水管上太贵 */
    const val PROBE_BYTES = 512L * 1024

    /** 可用的排前面按速度降序，不可用的沉到最后（留着兜底） */
    fun rank(probes: List<Probe>): List<String> =
        probes.sortedWith(compareBy({ it.failed }, { -it.bytesPerSecond })).map { it.url }

    /** 所有源并发试读，谁快谁慢一次测完；一个源挂了不影响其他源 */
    suspend fun measureAll(transport: Transport, urls: List<String>, probeBytes: Long = PROBE_BYTES): List<Probe> =
        coroutineScope {
            urls.map { url -> async(Dispatchers.IO) { measureOne(transport, url, probeBytes) } }.awaitAll()
        }

    fun measureOne(transport: Transport, url: String, probeBytes: Long = PROBE_BYTES): Probe {
        val started = System.nanoTime()
        var read = 0L
        val ok = runCatching {
            transport.fetch(url, 0, probeBytes - 1) { _, n -> read += n }
        }.isSuccess
        val millis = (System.nanoTime() - started) / 1_000_000
        return Probe(url, millis = millis, bytes = read, failed = !ok || read <= 0)
    }
}
