package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.SuccessTeal
import com.example.ui.theme.TealGlow

@Composable
fun ScannerScreen(
  isServiceRunning: Boolean,
  hasOverlayPermission: Boolean,
  hasNotificationPermission: Boolean,
  historyCount: Int,
  onStartBubble: () -> Unit,
  onStopBubble: () -> Unit,
  onScanNow: () -> Unit,
  onPickImage: () -> Unit,
  onScanCurrentApp: () -> Unit,
  onRequestOverlayPermission: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val previewHero =
    if (LocalInspectionMode.current) painterResource(R.drawable.img_hero_scanner) else null

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Hero Banner Card
      item {
        Card(
          shape = RoundedCornerShape(26.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border =
            BorderStroke(
              1.dp,
              if (isServiceRunning) TealGlow.copy(alpha = 0.55f)
              else MaterialTheme.colorScheme.outlineVariant,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column {
            Box(
              modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            ) {
              AsyncImage(
                model = R.drawable.img_hero_scanner,
                contentDescription = stringResource(R.string.hero_title),
                placeholder = previewHero,
                error = previewHero,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )

              // Readability gradient overlay
              Box(
                modifier =
                  Modifier
                    .fillMaxSize()
                    .background(
                      Brush.verticalGradient(
                        colors =
                          listOf(
                            Color(0x330A101D),
                            Color(0xB80A101D),
                            Color(0xF50F172A),
                          )
                      )
                    ),
              )

              // Live status chip top-left
              val dotColor by
                animateColorAsState(
                  targetValue = if (isServiceRunning) SuccessTeal else AmberHighlight,
                  label = "status_dot",
                )
              Surface(
                shape = CircleShape,
                color = Color(0xCC0A101D),
                border = BorderStroke(1.dp, dotColor.copy(alpha = 0.5f)),
                modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                  Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                  Text(
                    text =
                      if (isServiceRunning) stringResource(R.string.status_active)
                      else stringResource(R.string.status_ready),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                  )
                }
              }

              // Subtle history counter badge top-right
              Surface(
                shape = CircleShape,
                color = Color(0xAA0A101D),
                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = TealGlow,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = "ML Kit · $historyCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                  )
                }
              }

              Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp, vertical = 14.dp),
              ) {
                Text(
                  text = stringResource(R.string.hero_title),
                  style = MaterialTheme.typography.headlineSmall,
                  color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = stringResource(R.string.hero_subtitle),
                  style = MaterialTheme.typography.bodyMedium,
                  color = Color(0xFFD5E1EE),
                )
              }
            }

            // Primary Action Footer
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (isServiceRunning) {
                FilledTonalButton(
                  onClick = onStopBubble,
                  modifier = Modifier.weight(1f).height(50.dp).testTag("stop_bubble_button"),
                  colors =
                    ButtonDefaults.filledTonalButtonColors(
                      containerColor = MaterialTheme.colorScheme.errorContainer,
                      contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                  Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.btn_stop_bubble))
                }
                Button(
                  onClick = onScanNow,
                  modifier = Modifier.weight(1f).height(50.dp).testTag("scan_now_button"),
                ) {
                  Icon(
                    Icons.Rounded.CenterFocusStrong,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.btn_scan_now))
                }
              } else {
                Button(
                  onClick = onStartBubble,
                  modifier = Modifier.fillMaxWidth().height(52.dp).testTag("start_bubble_button"),
                  shape = RoundedCornerShape(16.dp),
                ) {
                  Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = stringResource(R.string.btn_start_bubble),
                    style = MaterialTheme.typography.labelLarge,
                  )
                }
              }
            }
          }
        }
      }

      // Quick actions section
      item {
        Text(
          text = stringResource(R.string.section_quick_actions),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          QuickActionCard(
            title = stringResource(R.string.action_pick_image_title),
            subtitle = stringResource(R.string.action_pick_image_sub),
            icon = Icons.Rounded.PhotoLibrary,
            accentColor = MaterialTheme.colorScheme.primary,
            onClick = onPickImage,
            modifier = Modifier.weight(1f).testTag("pick_image_card"),
          )
          QuickActionCard(
            title = stringResource(R.string.action_scan_current_title),
            subtitle = stringResource(R.string.action_scan_current_sub),
            icon = Icons.Rounded.TouchApp,
            accentColor = MaterialTheme.colorScheme.secondary,
            onClick = onScanCurrentApp,
            modifier = Modifier.weight(1f).testTag("scan_current_card"),
          )
        }
      }

      // Permissions status card
      item {
        Text(
          text = stringResource(R.string.section_permissions),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            PermissionRow(
              icon = Icons.Rounded.Layers,
              title = stringResource(R.string.perm_overlay_title),
              subtitle = stringResource(R.string.perm_overlay_sub),
              granted = hasOverlayPermission,
              onGrantClick = onRequestOverlayPermission,
              testTag = "perm_overlay_button",
            )
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp)
                  .height(1.dp)
                  .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            )
            PermissionRow(
              icon = Icons.Rounded.NotificationsActive,
              title = stringResource(R.string.perm_notif_title),
              subtitle = stringResource(R.string.perm_notif_sub),
              granted = hasNotificationPermission,
              onGrantClick = onRequestNotificationPermission,
              testTag = "perm_notif_button",
            )
          }
        }
      }

      // How it works steps
      item {
        Text(
          text = stringResource(R.string.section_how_it_works),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            StepRow("1", stringResource(R.string.step_one_title), stringResource(R.string.step_one_desc))
            StepRow("2", stringResource(R.string.step_two_title), stringResource(R.string.step_two_desc))
            StepRow("3", stringResource(R.string.step_three_title), stringResource(R.string.step_three_desc))
          }
        }
      }
    }
  }
}

@Composable
private fun QuickActionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Box(
        modifier =
          Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accentColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(Modifier.height(12.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun PermissionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  granted: Boolean,
  onGrantClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(
            if (granted) SuccessTeal.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.surfaceContainerHigh
          ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (granted) SuccessTeal else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }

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

    if (granted) {
      Surface(
        shape = CircleShape,
        color = SuccessTeal.copy(alpha = 0.14f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = stringResource(R.string.perm_granted),
            tint = SuccessTeal,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(R.string.perm_granted),
            style = MaterialTheme.typography.labelSmall,
            color = SuccessTeal,
          )
        }
      }
    } else {
      TextButton(
        onClick = onGrantClick,
        modifier = Modifier.testTag(testTag),
      ) {
        Text(stringResource(R.string.perm_grant))
      }
    }
  }
}

@Composable
private fun StepRow(
  number: String,
  title: String,
  description: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = number,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
