package com.example.overlay

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ocr.EntityType
import com.example.ocr.SmartEntity
import com.example.ocr.extractSmartEntities
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessTeal

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SelectedTextSheet(
  initialText: String,
  isSelectionSubset: Boolean,
  qrValues: List<String> = emptyList(),
  onDismiss: () -> Unit,
  onCopy: (String) -> Unit,
  onShare: (String) -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var editableText by remember(initialText) { mutableStateOf(initialText) }
  val entities = remember(editableText, qrValues) { extractSmartEntities(editableText, qrValues) }

  fun launchEntityAction(entity: SmartEntity) {
    val started =
      runCatching {
          when (entity.type) {
            EntityType.URL -> {
              val url =
                if (entity.value.startsWith("http://", ignoreCase = true) ||
                  entity.value.startsWith("https://", ignoreCase = true)
                ) {
                  entity.value
                } else {
                  "https://${entity.value}"
                }
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
            EntityType.EMAIL -> {
              context.startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${entity.value}"))
              )
            }
            EntityType.PHONE -> {
              context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${entity.value}"))
              )
            }
            EntityType.QR_CODE -> {
              if (entity.value.startsWith("http://", ignoreCase = true) ||
                entity.value.startsWith("https://", ignoreCase = true)
              ) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entity.value)))
              } else {
                onCopy(entity.value)
              }
            }
            EntityType.CODE_OR_NUMBER -> onCopy(entity.value)
          }
        }
        .isSuccess

    if (!started) {
      onCopy(entity.value)
      Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
    }
  }

  fun searchWeb(query: String) {
    val clean = query.trim()
    if (clean.isEmpty()) return
    val launched =
      runCatching {
          val searchIntent =
            Intent(Intent.ACTION_WEB_SEARCH).apply {
              putExtra(SearchManager.QUERY, clean)
            }
          context.startActivity(searchIntent)
        }
        .isSuccess
    if (!launched) {
      runCatching {
        val url = "https://www.google.com/search?q=${Uri.encode(clean)}"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
    ) {
      Text(
        text =
          if (isSelectionSubset) stringResource(R.string.sheet_title_selected)
          else stringResource(R.string.sheet_title_all),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = "${editableText.length} caracteres · ${editableText.split(Regex("\\s+")).count { it.isNotBlank() }} palabras",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (entities.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text(
          text = stringResource(R.string.sheet_smart_chips),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          entities.forEach { entity ->
            EntityChip(
              entity = entity,
              onClick = { launchEntityAction(entity) },
            )
          }
        }
      }

      Spacer(Modifier.height(16.dp))
      OutlinedTextField(
        value = editableText,
        onValueChange = { editableText = it },
        label = { Text(stringResource(R.string.sheet_edit_label)) },
        textStyle =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface,
          ),
        modifier = Modifier.fillMaxWidth().testTag("sheet_editable_text"),
        minLines = 4,
        maxLines = 10,
      )

      Spacer(Modifier.height(18.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = { searchWeb(editableText) },
          modifier = Modifier.weight(1f).testTag("sheet_search_button"),
          enabled = editableText.isNotBlank(),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.action_search_web),
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.action_search_web),
            maxLines = 1,
          )
        }

        FilledTonalButton(
          onClick = { onShare(editableText) },
          modifier = Modifier.weight(1f).testTag("sheet_share_button"),
          enabled = editableText.isNotBlank(),
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = stringResource(R.string.action_share),
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.action_share),
            maxLines = 1,
          )
        }
      }

      Spacer(Modifier.height(10.dp))
      Button(
        onClick = { onCopy(editableText) },
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sheet_copy_button"),
        enabled = editableText.isNotBlank(),
      ) {
        Icon(
          imageVector = Icons.Rounded.ContentCopy,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.action_copy))
      }
    }
  }
}

@Composable
private fun EntityChip(
  entity: SmartEntity,
  onClick: () -> Unit,
) {
  val isActionableLink =
    entity.type == EntityType.URL ||
      entity.type == EntityType.EMAIL ||
      entity.type == EntityType.PHONE ||
      (entity.type == EntityType.QR_CODE &&
        (entity.value.startsWith("http://", true) || entity.value.startsWith("https://", true)))

  val icon =
    when (entity.type) {
      EntityType.URL -> Icons.Outlined.Link
      EntityType.EMAIL -> Icons.Outlined.Email
      EntityType.PHONE -> Icons.Outlined.Phone
      EntityType.CODE_OR_NUMBER -> Icons.Outlined.Pin
      EntityType.QR_CODE -> Icons.Outlined.QrCode2
    }

  val iconTint =
    if (entity.type == EntityType.QR_CODE) SuccessTeal else MaterialTheme.colorScheme.secondary

  AssistChip(
    onClick = onClick,
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = iconTint,
      )
    },
    trailingIcon = {
      if (isActionableLink) {
        Icon(
          imageVector = Icons.Rounded.OpenInNew,
          contentDescription = stringResource(R.string.action_open_link),
          modifier = Modifier.size(14.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    label = {
      Text(
        text = entity.value,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelSmall,
      )
    },
  )
}
