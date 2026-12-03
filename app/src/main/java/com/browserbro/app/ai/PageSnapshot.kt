package com.browserbro.app.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff

/**
 * A page thumbnail captured after the AI visits a page, shown inside the chat as
 * a tappable page card. Kept small so a long conversation stays cheap.
 */
data class PageSnapshot(
    val url: String,
    val title: String,
    val bitmap: Bitmap?,
    val capturedAt: Long
) {
    /** Bounded, letterboxed copy sized for the page card. */
    companion object {
        private const val TARGET_WIDTH = 320
        private const val TARGET_HEIGHT = 200

        fun capture(
            source: Bitmap,
            url: String,
            title: String,
            now: Long = System.currentTimeMillis()
        ): PageSnapshot {
            val out = Bitmap.createBitmap(TARGET_WIDTH, TARGET_HEIGHT, Bitmap.Config.RGB_565)
            val canvas = Canvas(out)
            canvas.drawColor(0xFF191A1A.toInt())
            val scale = minOf(
                TARGET_WIDTH.toFloat() / source.width,
                TARGET_HEIGHT.toFloat() / source.height
            )
            val drawW = source.width * scale
            val drawH = source.height * scale
            val left = (TARGET_WIDTH - drawW) / 2f
            val top = (TARGET_HEIGHT - drawH) / 2f
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                source,
                null,
                android.graphics.RectF(left, top, left + drawW, top + drawH),
                paint
            )
            return PageSnapshot(
                url = url,
                title = title.ifBlank { url },
                bitmap = out,
                capturedAt = now
            )
        }
    }
}

/** Ring buffer of recent snapshots so memory never grows with a long chat. */
class PageSnapshotStore(private val max: Int = 12) {
    private val items = ArrayDeque<PageSnapshot>()

    fun add(snapshot: PageSnapshot) {
        // One card per URL: replace the older capture of the same page.
        items.removeAll { it.url == snapshot.url }
        items.addLast(snapshot)
        while (items.size > max) items.removeFirst()
    }

    fun all(): List<PageSnapshot> = items.toList()

    fun latest(): PageSnapshot? = items.lastOrNull()

    fun clear() = items.clear()
}
