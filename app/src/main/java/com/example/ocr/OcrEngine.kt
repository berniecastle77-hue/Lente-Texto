package com.example.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OcrEngine {
  private val recognizers = mutableMapOf<OcrScript, TextRecognizer>()
  private val barcodeScanner by lazy {
    val options =
      BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
          Barcode.FORMAT_QR_CODE,
          Barcode.FORMAT_AZTEC,
          Barcode.FORMAT_DATA_MATRIX,
          Barcode.FORMAT_PDF417,
          Barcode.FORMAT_EAN_13,
          Barcode.FORMAT_CODE_128,
        )
        .build()
    BarcodeScanning.getClient(options)
  }

  private fun getRecognizer(script: OcrScript): TextRecognizer =
    synchronized(recognizers) {
      recognizers.getOrPut(script) {
        when (script) {
          OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
          OcrScript.CHINESE ->
            TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
          OcrScript.JAPANESE ->
            TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
          OcrScript.KOREAN ->
            TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
          OcrScript.DEVANAGARI ->
            TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        }
      }
    }

  suspend fun recognize(
    sourceBitmap: Bitmap,
    script: OcrScript = OcrScript.LATIN,
  ): OcrResult = withContext(Dispatchers.Default) {
    val startMs = SystemClock.elapsedRealtime()
    val processed = downscaleIfNeeded(sourceBitmap, maxDimension = 2200)
    val width = processed.width.coerceAtLeast(1)
    val height = processed.height.coerceAtLeast(1)

    val inputImage = InputImage.fromBitmap(processed, 0)
    val recognizer = getRecognizer(script)

    val (visionText, barcodes) = coroutineScope {
      val textDeferred = async {
        suspendCancellableCoroutine<Text> { continuation ->
          recognizer
            .process(inputImage)
            .addOnSuccessListener { result ->
              if (continuation.isActive) continuation.resume(result)
            }
            .addOnFailureListener { error ->
              if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
      }

      val barcodeDeferred = async {
        suspendCancellableCoroutine<List<Barcode>> { continuation ->
          barcodeScanner
            .process(inputImage)
            .addOnSuccessListener { result ->
              if (continuation.isActive) continuation.resume(result)
            }
            .addOnFailureListener {
              // Barcode detection is best-effort; never fail text OCR if it errors
              if (continuation.isActive) continuation.resume(emptyList())
            }
        }
      }

      textDeferred.await() to barcodeDeferred.await()
    }

    val linesList = mutableListOf<OcrUnit>()
    val wordsList = mutableListOf<OcrUnit>()

    val rawLines =
      visionText.textBlocks
        .flatMap { it.lines }
        .filter { it.text.isNotBlank() && it.boundingBox != null }
        .sortedWith(
          compareBy<Text.Line> { (it.boundingBox?.top ?: 0) / 28 }
            .thenBy { it.boundingBox?.left ?: 0 }
        )

    var nextLineId = 1
    var nextWordId = 100_000
    rawLines.forEachIndexed { lineIdx, line ->
      val lineRect = line.boundingBox?.toNormalizedRectF(width, height) ?: return@forEachIndexed
      linesList.add(
        OcrUnit(
          id = nextLineId++,
          text = line.text.trim(),
          normalizedBox = lineRect,
          lineIndex = lineIdx,
          orderIndex = lineIdx,
        )
      )

      val elements =
        line.elements
          .filter { it.text.isNotBlank() && it.boundingBox != null }
          .sortedBy { it.boundingBox?.left ?: 0 }
      elements.forEachIndexed { elemIdx, element ->
        val elemRect = element.boundingBox?.toNormalizedRectF(width, height) ?: return@forEachIndexed
        wordsList.add(
          OcrUnit(
            id = nextWordId++,
            text = element.text.trim(),
            normalizedBox = elemRect,
            lineIndex = lineIdx,
            orderIndex = lineIdx * 1000 + elemIdx,
          )
        )
      }
    }

    val qrList =
      barcodes.mapIndexedNotNull { idx, barcode ->
        val raw = barcode.rawValue?.trim().orEmpty()
        val rect = barcode.boundingBox?.toNormalizedRectF(width, height)
        if (raw.isEmpty() || rect == null) null
        else DetectedQrCode(id = 900_000 + idx, rawValue = raw, normalizedBox = rect)
      }

    val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
    val fullText = linesList.joinToString("\n") { it.text }

    OcrResult(
      fullText = fullText,
      lines = linesList,
      words = wordsList,
      qrCodes = qrList,
      imageWidth = sourceBitmap.width,
      imageHeight = sourceBitmap.height,
      latencyMs = latency,
    )
  }

  private fun downscaleIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
    val maxSide = maxOf(bitmap.width, bitmap.height)
    if (maxSide <= maxDimension) return bitmap
    val scale = maxDimension.toFloat() / maxSide.toFloat()
    val newW = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val newH = (bitmap.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
  }

  private fun Rect.toNormalizedRectF(width: Int, height: Int): RectF {
    val w = width.toFloat()
    val h = height.toFloat()
    return RectF(
      (left / w).coerceIn(0f, 1f),
      (top / h).coerceIn(0f, 1f),
      (right / w).coerceIn(0f, 1f),
      (bottom / h).coerceIn(0f, 1f),
    )
  }

  fun close() {
    synchronized(recognizers) {
      recognizers.values.forEach {
        try {
          it.close()
        } catch (_: Throwable) {
        }
      }
      recognizers.clear()
    }
    try {
      barcodeScanner.close()
    } catch (_: Throwable) {
    }
  }
}
