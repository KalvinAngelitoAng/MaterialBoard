package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.Context
import java.io.File

/**
 * Loads the Japanese conversion data once per process.
 * The two asset files are compressed inside the APK, so the first time Japanese is used they are copied
 * (about 22 MB, a second or two) into the app's private storage and memory-mapped from there. They are copied
 * again only after the app was updated. Nothing is downloaded.
 */
object JaEngine {
    @Volatile private var conv: JaConverter? = null
    @Volatile private var loading = false
    private val lock = Any()

    fun ready(): JaConverter? = conv

    /** Starts loading in the background (no-op if loaded or loading); [done] runs on the loader thread. */
    private val waiting = ArrayList<(JaConverter?) -> Unit>()

    @Volatile private var failedAt = 0L

    fun load(ctx: Context, done: (JaConverter?) -> Unit = {}) {
        conv?.let { done(it); return }
        if (failedAt > 0 && System.currentTimeMillis() - failedAt < 60_000) return   // do not retry on every key
        synchronized(lock) {
            waiting.add(done)
            if (loading) return
            loading = true
        }
        val app = ctx.applicationContext
        Thread({
            val c = try { open(app) } catch (e: Throwable) { null }
            conv = c
            failedAt = if (c == null) System.currentTimeMillis() else 0L
            val cbs = synchronized(lock) { loading = false; ArrayList(waiting).also { waiting.clear() } }
            for (cb in cbs) try { cb(c) } catch (e: Exception) { }
        }, "nekokeys-ja-load").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
    }

    private fun open(ctx: Context): JaConverter? {
        val dir = File(ctx.filesDir, "ja").apply { mkdirs() }
        val stamp = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        } catch (e: Exception) { 0L }
        val stampFile = File(dir, "stamp")
        val have = try { stampFile.readText().trim().toLong() } catch (e: Exception) { -1L }
        val dictF = File(dir, "ja_dict.bin")
        val connF = File(dir, "ja_conn.bin")
        if (have != stamp || !dictF.isFile || !connF.isFile) {
            stampFile.delete()
            if (!copy(ctx, "ja_dict.bin", dictF) || !copy(ctx, "ja_conn.bin", connF)) return null
            stampFile.writeText(stamp.toString())
        }
        val dict = JaDict.open(dictF, connF) ?: return null
        return JaConverter(dict, JaHistory(File(ctx.filesDir, "ja_history.tsv")))
    }

    private fun copy(ctx: Context, asset: String, to: File): Boolean = try {
        val tmp = File(to.path + ".part")
        ctx.assets.open(asset).use { inp -> tmp.outputStream().use { inp.copyTo(it, 1 shl 16) } }
        to.delete()
        tmp.renameTo(to)
    } catch (e: Exception) { false }

    fun save() { conv?.history?.save() }

    fun clearHistory(ctx: Context) {
        val c = conv
        if (c != null) c.history.clear() else File(ctx.filesDir, "ja_history.tsv").delete()
    }
}
