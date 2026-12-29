package com.example.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.ScanHistoryRepository
import com.example.data.UserSettings
import com.example.ocr.CaptureCache
import com.example.ocr.OcrEngine
import com.example.ocr.OcrResult
import com.example.ocr.ScanSource
import com.example.ocr.SelectionMode
import com.example.ocr.formatSelectedUnits
import com.example.ui.theme.LenteTextoTheme
import com.example.ui.theme.Slate950
import com.example.ui.theme.SuccessTeal
import com.example.ui.theme.TealGlow
import kotlinx.coroutines.launch

class SelectionOverlayActivity : ComponentActivity() {
  private val ocrEngine = OcrEngine()
  private val captureState = mutableStateOf<Pair<Bitmap, ScanSource>?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    loadPendingCapture()

    val preferences = AppPreferences(applicationContext)
    val repository = ScanHistoryRepository(AppDatabase.get(applicationContext).scanRecordDao())

    setContent {
      val settings by preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
      val capture = captureState.value

      LenteTextoTheme(themeMode = settings.themeMode) {
        if (capture == null) {
          LaunchedEffect(Unit) { finish() }
        } else {
          SelectionOverlayScreen(
            bitmap = capture.first,
            source = capture.second,
            settings = settings,
            ocrEngine = ocrEngine,
            repository = repository,
            onFinish = { finish() },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    loadPendingCapture()
  }

  private fun loadPendingCapture() {
    val pending = CaptureCache.take()
    if (pending != null) {
      captureState.value = pending.bitmap to pending.source
    }
  }

  override fun onDestroy() {
    ocrEngine.close()
    super.onDestroy()
  }
}

@Composable
private fun SelectionOverlayScreen(
  bitmap: Bitmap,
  source: ScanSource,
  settings: UserSettings,
  ocrEngine: OcrEngine,
  repository: ScanHistoryRepository,
  onFinish: () -> Unit,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val scope = rememberCoroutineScope()

  var isScanning by remember(bitmap) { mutableStateOf(true) }
  var ocrResult by remember(bitmap) { mutableStateOf<OcrResult?>(null) }
  var errorMessage by remember(bitmap) { mutableStateOf<String?>(null) }
  var mode by remember(settings.defaultMode) { mutableStateOf(settings.defaultMode) }
  var selectedIds by remember(bitmap) { mutableStateOf<Set<Int>>(emptySet()) }
  var zoomScale by remember(bitmap) { mutableFloatStateOf(1f) }
  var panOffset by remember(bitmap) { mutableStateOf(Offset.Zero) }
  var showTextSheet by remember { mutableStateOf(false) }
  var sheetCustomText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(bitmap, settings.ocrScript) {
    isScanning = true
    errorMessage = null
    selectedIds = emptySet()
    zoomScale = 1f
    panOffset = Offset.Zero
    runCatching { ocrEngine.recognize(bitmap, settings.ocrScript) }
      .onSuccess { result ->
        ocrResult = result
        isScanning = false
      }
      .onFailure {
        errorMessage = context.getString(R.string.bubble_error_capture)
        isScanning = false
      }
  }

  val activeUnits =
    remember(ocrResult, mode) {
      val result = ocrResult ?: return@remember emptyList()
      when (mode) {
        SelectionMode.LINES, SelectionMode.LASSO -> result.lines
        SelectionMode.WORDS -> result.words
      }
    }

  val selectedText =
    remember(activeUnits, selectedIds, settings.joinWithNewline) {
      formatSelectedUnits(activeUnits, selectedIds, settings.joinWithNewline)
    }

  val qrValues = remember(ocrResult) { ocrResult?.qrCodes?.map { it.rawValue }.orEmpty() }
  val allSelected = activeUnits.isNotEmpty() && selectedIds.size == activeUnits.size

  fun copyText(raw: String, closeIfEnabled: Boolean) {
    val clean = raw.trim()
    if (clean.isEmpty()) {
      Toast.makeText(context, R.string.toast_copied_empty, Toast.LENGTH_SHORT).show()
      return
    }
    if (settings.hapticsEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Lente Texto", clean))
    Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()

    if (settings.saveToHistory) {
      val words = clean.split(Regex("\\s+")).count { it.isNotBlank() }
      val latency = ocrResult?.latencyMs ?: 0L
      scope.launch {
        repository.save(
          text = clean,
          sourceName = source.name,
          wordCount = words,
          latencyMs = latency,
        )
      }
    }

    if (closeIfEnabled && settings.autoCloseOnCopy) {
      onFinish()
    }
  }

  fun shareText(raw: String) {
    val clean = raw.trim()
    if (clean.isEmpty()) return
    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, clean)
      }
    context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.action_share)))
  }

  Box(
    modifier = Modifier.fillMaxSize().background(Slate950),
  ) {
    InteractiveOcrCanvas(
      bitmap = bitmap,
      units = activeUnits,
      qrCodes = ocrResult?.qrCodes.orEmpty(),
      selectedIds = selectedIds,
      mode = mode,
      isScanning = isScanning,
      zoomScale = zoomScale,
      panOffset = panOffset,
      onTransformChange = { nextScale, nextPan ->
        zoomScale = nextScale
        panOffset = nextPan
      },
      onToggleUnit = { id ->
        if (settings.hapticsEnabled) {
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
      },
      onSelectUnits = { ids -> selectedIds = ids },
      onQrClick = { qr ->
        if (settings.hapticsEnabled) {
          view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
        sheetCustomText = qr.rawValue
        showTextSheet = true
      },
      modifier = Modifier.fillMaxSize(),
    )

    // Floating Top Toolbar
    Column(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = CircleShape,
          color = Color(0xD90F172A),
          border = BorderStroke(1.dp, Color(0x40FFFFFF)),
        ) {
          IconButton(
            onClick = onFinish,
            modifier = Modifier.testTag("overlay_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.action_close),
              tint = Color.White,
            )
          }
        }

        // Mode switcher pill
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = Color(0xE60F172A),
          border = BorderStroke(1.dp, Color(0x40334155)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            ModeChip(
              label = stringResource(R.string.mode_lines),
              icon = Icons.Rounded.ShortText,
              selected = mode == SelectionMode.LINES,
              onClick = {
                mode = SelectionMode.LINES
                selectedIds = emptySet()
              },
              testTag = "mode_lines_chip",
            )
            ModeChip(
              label = stringResource(R.string.mode_words),
              icon = Icons.Rounded.TextFields,
              selected = mode == SelectionMode.WORDS,
              onClick = {
                mode = SelectionMode.WORDS
                selectedIds = emptySet()
              },
              testTag = "mode_words_chip",
            )
            ModeChip(
              label = stringResource(R.string.mode_lasso),
              icon = Icons.Rounded.CropFree,
              selected = mode == SelectionMode.LASSO,
              onClick = {
                mode = SelectionMode.LASSO
                selectedIds = emptySet()
              },
              testTag = "mode_lasso_chip",
            )
          }
        }

        // Latency pill
        val latency = ocrResult?.latencyMs
        if (latency != null && !isScanning) {
          Surface(
            shape = CircleShape,
            color = Color(0xD90A3D36),
            border = BorderStroke(1.dp, TealGlow.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = TealGlow,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "${latency}ms",
                style = MaterialTheme.typography.labelSmall,
                color = TealGlow,
              )
            }
          }
        } else {
          Spacer(Modifier.width(48.dp))
        }
      }

      // QR detected badge if any QR/barcodes found
      if (!isScanning && qrValues.isNotEmpty()) {
        val qrLabel =
          if (qrValues.size == 1) stringResource(R.string.qr_banner_singular)
          else stringResource(R.string.qr_banner_plural, qrValues.size)
        Surface(
          shape = CircleShape,
          color = Color(0xE6064E3B),
          border = BorderStroke(1.dp, SuccessTeal.copy(alpha = 0.7f)),
          modifier =
            Modifier
              .clip(CircleShape)
              .clickable {
                sheetCustomText = qrValues.joinToString("\n")
                showTextSheet = true
              }
              .testTag("overlay_qr_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.QrCode2,
              contentDescription = null,
              tint = SuccessTeal,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = qrLabel,
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
            )
          }
        }
      }
    }

    // Side Zoom Controls (accessible one-hand zoom + reset)
    if (!isScanning) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC0F172A),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier =
          Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 10.dp),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          IconButton(
            onClick = { zoomScale = (zoomScale + 0.5f).coerceAtMost(4f) },
            modifier = Modifier.testTag("overlay_zoom_in"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = stringResource(R.string.action_zoom_in),
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
          Text(
            text = String.format("%.1f×", zoomScale),
            style = MaterialTheme.typography.labelSmall,
            color = if (zoomScale > 1.05f) TealGlow else Color.White.copy(alpha = 0.75f),
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                  zoomScale = 1f
                  panOffset = Offset.Zero
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
          )
          IconButton(
            onClick = {
              val next = (zoomScale - 0.5f).coerceAtLeast(1f)
              zoomScale = next
              if (next <= 1.01f) panOffset = Offset.Zero
            },
            modifier = Modifier.testTag("overlay_zoom_out"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Remove,
              contentDescription = stringResource(R.string.action_zoom_out),
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    // Center scanning / empty status badge
    AnimatedVisibility(
      visible = isScanning || errorMessage != null || (ocrResult?.isEmpty == true),
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center),
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xEC0F172A),
        border = BorderStroke(1.dp, TealGlow.copy(alpha = 0.4f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (isScanning) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.5.dp,
              color = TealGlow,
            )
            Text(
              text = stringResource(R.string.overlay_scanning),
              style = MaterialTheme.typography.titleSmall,
              color = Color.White,
            )
          } else {
            Text(
              text = errorMessage ?: stringResource(R.string.overlay_no_text),
              style = MaterialTheme.typography.titleSmall,
              color = Color.White,
            )
          }
        }
      }
    }

    // Floating Bottom Action Bar
    Column(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 14.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (!isScanning && (ocrResult?.isEmpty == false)) {
        val hintText =
          when {
            selectedIds.isNotEmpty() ->
              "${selectedIds.size} sel. · ${selectedText.length} caracteres"
            mode == SelectionMode.LINES -> stringResource(R.string.overlay_hint_lines)
            mode == SelectionMode.WORDS -> stringResource(R.string.overlay_hint_words)
            else -> stringResource(R.string.overlay_hint_lasso)
          }
        Surface(
          shape = CircleShape,
          color = Color(0xDC0F172A),
          border =
            BorderStroke(
              1.dp,
              if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
              else Color(0x33FFFFFF),
            ),
        ) {
          Text(
            text = hintText,
            style = MaterialTheme.typography.labelMedium,
            color =
              if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.secondary
              else Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color(0xF00F172A),
        border = BorderStroke(1.dp, Color(0x40334155)),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            OverlayDockIconButton(
              icon = if (allSelected) Icons.Rounded.DeleteSweep else Icons.Rounded.SelectAll,
              label =
                if (allSelected) stringResource(R.string.action_clear)
                else stringResource(R.string.action_select_all),
              enabled = activeUnits.isNotEmpty(),
              onClick = {
                selectedIds =
                  if (allSelected) emptySet()
                  else activeUnits.map { it.id }.toSet()
              },
              testTag = "overlay_select_all_button",
            )

            OverlayDockIconButton(
              icon = Icons.Rounded.Description,
              label = stringResource(R.string.action_text_sheet),
              enabled = ocrResult?.isEmpty == false,
              onClick = {
                sheetCustomText = null
                showTextSheet = true
              },
              testTag = "overlay_view_text_button",
            )
          }

          Button(
            onClick = {
              val fallback =
                ocrResult?.fullText?.takeIf { it.isNotBlank() } ?: qrValues.joinToString("\n")
              val toCopy = selectedText.ifBlank { fallback }
              copyText(toCopy, closeIfEnabled = true)
            },
            enabled = !isScanning && (ocrResult?.isEmpty == false),
            shape = RoundedCornerShape(20.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = TealGlow,
                contentColor = Color(0xFF00201B),
              ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            modifier = Modifier.testTag("overlay_copy_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text =
                if (selectedIds.isNotEmpty()) stringResource(R.string.action_copy)
                else stringResource(R.string.sheet_copy_all),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }

    if (showTextSheet && ocrResult != null) {
      val custom = sheetCustomText
      val hasSubset = custom != null || selectedText.isNotBlank()
      val content =
        custom
          ?: if (selectedText.isNotBlank()) selectedText
          else ocrResult?.fullText?.takeIf { it.isNotBlank() } ?: qrValues.joinToString("\n")
      SelectedTextSheet(
        initialText = content,
        isSelectionSubset = hasSubset,
        qrValues = qrValues,
        onDismiss = {
          showTextSheet = false
          sheetCustomText = null
        },
        onCopy = { edited ->
          showTextSheet = false
          sheetCustomText = null
          copyText(edited, closeIfEnabled = true)
        },
        onShare = { edited -> shareText(edited) },
      )
    }
  }
}

@Composable
private fun ModeChip(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val bg = if (selected) TealGlow else Color.Transparent
  val fg = if (selected) Color(0xFF00201B) else Color.White.copy(alpha = 0.85f)

  Row(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(22.dp))
        .background(bg)
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = fg,
      modifier = Modifier.size(16.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = fg,
      maxLines = 1,
    )
  }
}

@Composable
private fun OverlayDockIconButton(
  icon: ImageVector,
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f)
  Column(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = tint,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = tint,
      maxLines = 1,
    )
  }
}
