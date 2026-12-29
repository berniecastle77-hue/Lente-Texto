package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UserSettings
import com.example.ocr.BubbleSize
import com.example.ocr.SelectionMode
import com.example.ui.theme.Slate900
import com.example.ui.theme.TealGlow
import com.example.ui.theme.ThemeMode
import kotlin.math.roundToInt

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  settings: UserSettings,
  onDefaultModeChange: (SelectionMode) -> Unit,
  onOcrScriptChange: (com.example.ocr.OcrScript) -> Unit,
  onJoinWithNewlineChange: (Boolean) -> Unit,
  onAutoCloseChange: (Boolean) -> Unit,
  onSaveHistoryChange: (Boolean) -> Unit,
  onBubbleSizeChange: (BubbleSize) -> Unit,
  onBubbleOpacityChange: (Float) -> Unit,
  onHapticsChange: (Boolean) -> Unit,
  onThemeModeChange: (ThemeMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Text(
          text = stringResource(R.string.settings_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      // OCR & Selection section
      item {
        SectionHeader(stringResource(R.string.settings_section_ocr))
        Spacer(Modifier.height(8.dp))
        SettingsGroupCard {
          Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
              text = stringResource(R.string.settings_default_mode),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = settings.defaultMode == SelectionMode.LINES,
                onClick = { onDefaultModeChange(SelectionMode.LINES) },
                label = { Text(stringResource(R.string.mode_lines)) },
              )
              FilterChip(
                selected = settings.defaultMode == SelectionMode.WORDS,
                onClick = { onDefaultModeChange(SelectionMode.WORDS) },
                label = { Text(stringResource(R.string.mode_words)) },
              )
              FilterChip(
                selected = settings.defaultMode == SelectionMode.LASSO,
                onClick = { onDefaultModeChange(SelectionMode.LASSO) },
                label = { Text(stringResource(R.string.mode_lasso)) },
              )
            }
          }

          SettingsDivider()
          Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
              text = stringResource(R.string.settings_ocr_script),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              listOf(
                com.example.ocr.OcrScript.LATIN to R.string.script_latin,
                com.example.ocr.OcrScript.CHINESE to R.string.script_chinese,
                com.example.ocr.OcrScript.JAPANESE to R.string.script_japanese,
                com.example.ocr.OcrScript.KOREAN to R.string.script_korean,
                com.example.ocr.OcrScript.DEVANAGARI to R.string.script_devanagari,
              ).forEach { (script, labelRes) ->
                FilterChip(
                  selected = settings.ocrScript == script,
                  onClick = { onOcrScriptChange(script) },
                  label = { Text(stringResource(labelRes)) },
                  modifier = Modifier.testTag("script_chip_${script.name.lowercase()}"),
                )
              }
            }
          }

          SettingsDivider()
          SwitchSettingRow(
            title = stringResource(R.string.settings_join_newline),
            subtitle = stringResource(R.string.settings_join_newline_sub),
            checked = settings.joinWithNewline,
            onCheckedChange = onJoinWithNewlineChange,
            testTag = "switch_join_newline",
          )
          SettingsDivider()
          SwitchSettingRow(
            title = stringResource(R.string.settings_auto_close),
            subtitle = stringResource(R.string.settings_auto_close_sub),
            checked = settings.autoCloseOnCopy,
            onCheckedChange = onAutoCloseChange,
            testTag = "switch_auto_close",
          )
          SettingsDivider()
          SwitchSettingRow(
            title = stringResource(R.string.settings_save_history),
            subtitle = stringResource(R.string.settings_save_history_sub),
            checked = settings.saveToHistory,
            onCheckedChange = onSaveHistoryChange,
            testTag = "switch_save_history",
          )
        }
      }

      // Floating bubble section
      item {
        SectionHeader(stringResource(R.string.settings_section_bubble))
        Spacer(Modifier.height(8.dp))
        SettingsGroupCard {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_bubble_size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                  selected = settings.bubbleSize == BubbleSize.SMALL,
                  onClick = { onBubbleSizeChange(BubbleSize.SMALL) },
                  label = { Text(stringResource(R.string.size_small)) },
                )
                FilterChip(
                  selected = settings.bubbleSize == BubbleSize.MEDIUM,
                  onClick = { onBubbleSizeChange(BubbleSize.MEDIUM) },
                  label = { Text(stringResource(R.string.size_medium)) },
                )
                FilterChip(
                  selected = settings.bubbleSize == BubbleSize.LARGE,
                  onClick = { onBubbleSizeChange(BubbleSize.LARGE) },
                  label = { Text(stringResource(R.string.size_large)) },
                )
              }
            }
          }

          // Live preview of the floating bubble appearance
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(settings.bubbleSize.dpValue.dp)
                  .alpha(settings.bubbleOpacity)
                  .clip(CircleShape)
                  .background(Slate900)
                  .border(2.dp, TealGlow, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_bubble_scan),
                contentDescription = null,
                tint = androidx.compose.ui.graphics.Color.Unspecified,
                modifier = Modifier.size((settings.bubbleSize.dpValue * 0.56f).dp),
              )
            }
          }

          SettingsDivider()
          Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.settings_bubble_opacity),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${(settings.bubbleOpacity * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = settings.bubbleOpacity,
              onValueChange = onBubbleOpacityChange,
              valueRange = 0.45f..1.0f,
              modifier = Modifier.testTag("slider_bubble_opacity"),
            )
          }

          SettingsDivider()
          SwitchSettingRow(
            title = stringResource(R.string.settings_haptics),
            subtitle = stringResource(R.string.settings_haptics_sub),
            checked = settings.hapticsEnabled,
            onCheckedChange = onHapticsChange,
            testTag = "switch_haptics",
          )
        }
      }

      // Appearance section
      item {
        SectionHeader(stringResource(R.string.settings_section_appearance))
        Spacer(Modifier.height(8.dp))
        SettingsGroupCard {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = settings.themeMode == ThemeMode.DARK,
              onClick = { onThemeModeChange(ThemeMode.DARK) },
              label = { Text(stringResource(R.string.theme_dark)) },
            )
            FilterChip(
              selected = settings.themeMode == ThemeMode.LIGHT,
              onClick = { onThemeModeChange(ThemeMode.LIGHT) },
              label = { Text(stringResource(R.string.theme_light)) },
            )
            FilterChip(
              selected = settings.themeMode == ThemeMode.SYSTEM,
              onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
              label = { Text(stringResource(R.string.theme_system)) },
            )
          }
        }
      }

      // Privacy card
      item {
        SectionHeader(stringResource(R.string.settings_section_privacy))
        Spacer(Modifier.height(8.dp))
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Rounded.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(24.dp),
            )
            Column {
              Text(
                text = stringResource(R.string.privacy_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = stringResource(R.string.privacy_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.onBackground,
  )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
      content()
    }
  }
}

@Composable
private fun SettingsDivider() {
  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(1.dp)
        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
  )
}

@Composable
private fun SwitchSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}
