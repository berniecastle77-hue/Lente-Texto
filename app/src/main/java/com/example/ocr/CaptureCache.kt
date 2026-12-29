package com.example.ocr

import android.graphics.Bitmap
import java.util.concurrent.atomic.AtomicReference

data class PendingCapture(
  val bitmap: Bitmap,
  val source: ScanSource,
  val capturedAtMs: Long = System.currentTimeMillis(),
)

/**
 * In-memory handoff avoiding Binder transaction limits and temporary disk writes
 * when passing a freshly captured screenshot to [com.example.overlay.SelectionOverlayActivity].
 */
object CaptureCache {
  private val pendingRef = AtomicReference<PendingCapture?>(null)

  fun put(bitmap: Bitmap, source: ScanSource) {
    pendingRef.set(PendingCapture(bitmap = bitmap, source = source))
  }

  fun take(): PendingCapture? = pendingRef.getAndSet(null)

  fun peek(): PendingCapture? = pendingRef.get()

  fun clear() {
    pendingRef.set(null)
  }
}
