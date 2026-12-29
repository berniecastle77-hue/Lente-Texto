package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ScanRecord
import com.example.ocr.ScanSource
import com.example.overlay.SelectedTextSheet
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.JetBrainsMonoFontFamily

private data class HistoryTagOption(
  val key: String,
  val labelRes: Int,
)

private val AVAILABLE_TAGS =
  listOf(
    HistoryTagOption("work", R.string.tag_work),
    HistoryTagOption("link", R.string.tag_link),
    HistoryTagOption("code", R.string.tag_code),
    HistoryTagOption("note", R.string.tag_note),
  )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
  records: List<ScanRecord>,
  totalCount: Int,
  searchQuery: String,
  pinnedOnly: Boolean,
  selectedTagFilter: String,
  onSearchChange: (String) -> Unit,
  onPinnedOnlyChange: (Boolean) -> Unit,
  onTagFilterChange: (String) -> Unit,
  onTogglePin: (ScanRecord) -> Unit,
  onUpdateTag: (Long, String) -> Unit,
  onDeleteRecord: (Long) -> Unit,
  onClearUnpinned: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var selectedRecord by remember { mutableStateOf<ScanRecord?>(null) }
  var taggingRecord by remember { mutableStateOf<ScanRecord?>(null) }
  var showClearDialog by remember { mutableStateOf(false) }

  fun copyToClipboard(text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Lente Texto", text))
    Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
  }

  fun shareText(text: String) {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
      }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).padding(horizontal = 16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.history_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        if (totalCount > 0) {
          TextButton(
            onClick = { showClearDialog = true },
            modifier = Modifier.testTag("history_clear_button"),
          ) {
            Text(
              text = stringResource(R.string.history_clear_all),
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
      }

      if (totalCount > 0) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = { Text(stringResource(R.string.history_search_hint)) },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        // Pin & Tag Filter Strip
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = !pinnedOnly && selectedTagFilter.isEmpty(),
            onClick = {
              onPinnedOnlyChange(false)
              if (selectedTagFilter.isNotEmpty()) onTagFilterChange(selectedTagFilter)
            },
            label = { Text(stringResource(R.string.filter_all)) },
            modifier = Modifier.testTag("filter_all_chip"),
          )
          FilterChip(
            selected = pinnedOnly,
            onClick = { onPinnedOnlyChange(!pinnedOnly) },
            leadingIcon = {
              Icon(
                imageVector = if (pinnedOnly) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text(stringResource(R.string.filter_pinned)) },
            modifier = Modifier.testTag("filter_pinned_chip"),
          )
          AVAILABLE_TAGS.forEach { tagOption ->
            FilterChip(
              selected = selectedTagFilter == tagOption.key,
              onClick = { onTagFilterChange(tagOption.key) },
              label = { Text(stringResource(tagOption.labelRes)) },
              modifier = Modifier.testTag("filter_tag_${tagOption.key}"),
            )
          }
        }

        Spacer(Modifier.height(8.dp))
      }

      if (records.isEmpty()) {
        EmptyHistoryState(modifier = Modifier.fillMaxWidth().weight(1f))
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(items = records, key = { it.id }) { record ->
            HistoryCard(
              record = record,
              onClick = { selectedRecord = record },
              onTogglePin = { onTogglePin(record) },
              onEditTag = { taggingRecord = record },
              onCopy = { copyToClipboard(record.text) },
              onDelete = { onDeleteRecord(record.id) },
            )
          }
        }
      }
    }
  }

  selectedRecord?.let { rec ->
    SelectedTextSheet(
      initialText = rec.text,
      isSelectionSubset = true,
      onDismiss = { selectedRecord = null },
      onCopy = {
        copyToClipboard(it)
        selectedRecord = null
      },
      onShare = { shareText(it) },
    )
  }

  taggingRecord?.let { rec ->
    AlertDialog(
      onDismissRequest = { taggingRecord = null },
      title = { Text(stringResource(R.string.history_tag_label)) },
      text = {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FilterChip(
            selected = rec.tag.isEmpty(),
            onClick = {
              onUpdateTag(rec.id, "")
              taggingRecord = null
            },
            label = { Text(stringResource(R.string.tag_none)) },
          )
          AVAILABLE_TAGS.forEach { tagOption ->
            FilterChip(
              selected = rec.tag == tagOption.key,
              onClick = {
                onUpdateTag(rec.id, tagOption.key)
                taggingRecord = null
              },
              label = { Text(stringResource(tagOption.labelRes)) },
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { taggingRecord = null }) {
          Text(stringResource(R.string.action_close))
        }
      },
    )
  }

  if (showClearDialog) {
    AlertDialog(
      onDismissRequest = { showClearDialog = false },
      title = { Text(stringResource(R.string.history_clear_unpinned_title)) },
      text = { Text(stringResource(R.string.history_clear_unpinned_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            showClearDialog = false
            onClearUnpinned()
          }
        ) {
          Text(
            stringResource(R.string.history_clear_unpinned_confirm),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearDialog = false }) {
          Text(stringResource(R.string.history_cancel))
        }
      },
    )
  }
}

@Composable
private fun HistoryCard(
  record: ScanRecord,
  onClick: () -> Unit,
  onTogglePin: () -> Unit,
  onEditTag: () -> Unit,
  onCopy: () -> Unit,
  onDelete: () -> Unit,
) {
  val sourceLabel =
    when (record.sourceName) {
      ScanSource.SCREEN.name -> stringResource(R.string.source_screen)
      ScanSource.IMAGE.name -> stringResource(R.string.source_image)
      else -> stringResource(R.string.source_local)
    }

  val tagLabelRes = AVAILABLE_TAGS.firstOrNull { it.key == record.tag }?.labelRes

  val relativeTime =
    remember(record.timestampMs) {
      DateUtils.getRelativeTimeSpanString(
          record.timestampMs,
          System.currentTimeMillis(),
          DateUtils.MINUTE_IN_MILLIS,
        )
        .toString()
    }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border =
      BorderStroke(
        1.dp,
        if (record.isPinned) AmberHighlight.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag("history_card_${record.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = sourceLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            )
          }
          if (tagLabelRes != null) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
              Text(
                text = stringResource(tagLabelRes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              )
            }
          }
          if (record.latencyMs > 0) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = "${record.latencyMs}ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Text(
          text = relativeTime,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(Modifier.height(10.dp))

      Text(
        text = record.text,
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "${record.wordCount} palabras",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row {
          IconButton(onClick = onTogglePin) {
            Icon(
              imageVector = if (record.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
              contentDescription =
                stringResource(
                  if (record.isPinned) R.string.history_unpin else R.string.history_pin
                ),
              tint =
                if (record.isPinned) AmberHighlight
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(onClick = onEditTag) {
            Icon(
              imageVector = Icons.Outlined.Label,
              contentDescription = stringResource(R.string.history_tag_label),
              tint =
                if (record.tag.isNotEmpty()) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(onClick = onCopy) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = stringResource(R.string.action_copy),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(onClick = onDelete) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = stringResource(R.string.history_delete),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyHistoryState(modifier: Modifier = Modifier) {
  val previewPainter =
    if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_history) else null

  Column(
    modifier = modifier.padding(horizontal = 24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    AsyncImage(
      model = R.drawable.img_empty_history,
      contentDescription = stringResource(R.string.history_empty_title),
      placeholder = previewPainter,
      error = previewPainter,
      contentScale = ContentScale.Crop,
      modifier =
        Modifier
          .widthIn(max = 260.dp)
          .fillMaxWidth(0.76f)
          .aspectRatio(4f / 3f)
          .clip(RoundedCornerShape(24.dp)),
    )
    Spacer(Modifier.height(18.dp))
    Text(
      text = stringResource(R.string.history_empty_title),
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.history_empty_sub),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
