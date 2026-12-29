package com.example.ocr

import android.graphics.RectF
import android.util.Patterns

enum class SelectionMode {
  LINES,
  WORDS,
  LASSO,
}

enum class OcrScript {
  LATIN,
  CHINESE,
  JAPANESE,
  KOREAN,
  DEVANAGARI,
}

enum class ScanSource {
  SCREEN,
  IMAGE,
  LOCAL_TEST,
}

enum class BubbleSize(val dpValue: Int) {
  SMALL(48),
  MEDIUM(56),
  LARGE(64),
}

enum class EntityType {
  URL,
  EMAIL,
  PHONE,
  CODE_OR_NUMBER,
  QR_CODE,
}

data class SmartEntity(
  val type: EntityType,
  val value: String,
)

data class DetectedQrCode(
  val id: Int,
  val rawValue: String,
  val normalizedBox: RectF,
)

/**
 * Single selectable OCR unit with bounding box normalized in [0f..1f] relative to the image.
 */
data class OcrUnit(
  val id: Int,
  val text: String,
  val normalizedBox: RectF,
  val lineIndex: Int,
  val orderIndex: Int,
)

data class OcrResult(
  val fullText: String,
  val lines: List<OcrUnit>,
  val words: List<OcrUnit>,
  val qrCodes: List<DetectedQrCode> = emptyList(),
  val imageWidth: Int,
  val imageHeight: Int,
  val latencyMs: Long,
) {
  val wordCount: Int
    get() = words.size

  val isEmpty: Boolean
    get() = lines.isEmpty() && words.isEmpty() && qrCodes.isEmpty()
}

private val EMAIL_REGEX = Regex("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}")
private val URL_REGEX =
  Regex("(?i)(?:https?://|www\\.)[a-zA-Z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+")
private val PHONE_REGEX = Regex("(?:\\+?\\d{1,3}[\\s\\-.]?)?(?:\\(?\\d{2,4}\\)?[\\s\\-.]?)\\d{3,4}[\\s\\-.]?\\d{3,4}")
private val LONG_NUMBER_REGEX = Regex("\\b\\d{5,}\\b")

fun extractSmartEntities(
  text: String,
  qrValues: List<String> = emptyList(),
): List<SmartEntity> {
  val seen = LinkedHashSet<String>()
  val result = mutableListOf<SmartEntity>()

  fun addUnique(type: EntityType, raw: String) {
    val cleaned = raw.trim().trimEnd('.', ',', ';', ')', ']')
    if (cleaned.isNotEmpty() && seen.add("${type.name}:$cleaned")) {
      result.add(SmartEntity(type, cleaned))
    }
  }

  qrValues.forEach { qr ->
    if (qr.isNotBlank()) addUnique(EntityType.QR_CODE, qr)
  }

  if (text.isBlank()) return result.take(14)

  URL_REGEX.findAll(text).forEach { addUnique(EntityType.URL, it.value) }
  EMAIL_REGEX.findAll(text).forEach { addUnique(EntityType.EMAIL, it.value) }

  // Fallback to Android Patterns safely (Patterns may be null in bare JVM unit tests)
  try {
    val phoneMatcher = Patterns.PHONE.matcher(text)
    while (phoneMatcher.find()) {
      val candidate = phoneMatcher.group() ?: continue
      val digits = candidate.count { it.isDigit() }
      if (digits in 7..15) addUnique(EntityType.PHONE, candidate)
    }
  } catch (_: Throwable) {
    PHONE_REGEX.findAll(text).forEach {
      val digits = it.value.count { ch -> ch.isDigit() }
      if (digits in 7..15) addUnique(EntityType.PHONE, it.value)
    }
  }

  LONG_NUMBER_REGEX.findAll(text).forEach { match ->
    val value = match.value
    val alreadyPhone =
      result.any { it.type == EntityType.PHONE && it.value.filter(Char::isDigit).contains(value) }
    if (!alreadyPhone) {
      addUnique(EntityType.CODE_OR_NUMBER, value)
    }
  }

  return result.take(14)
}

fun formatSelectedUnits(
  units: List<OcrUnit>,
  selectedIds: Set<Int>,
  joinWithNewline: Boolean,
): String {
  if (selectedIds.isEmpty()) return ""
  val ordered = units.filter { it.id in selectedIds }.sortedBy { it.orderIndex }
  if (ordered.isEmpty()) return ""

  if (!joinWithNewline) {
    return ordered.joinToString(" ") { it.text }.trim()
  }

  val grouped = ordered.groupBy { it.lineIndex }.toSortedMap()
  return grouped.values.joinToString("\n") { lineUnits ->
    lineUnits.joinToString(" ") { it.text }.trim()
  }.trim()
}
