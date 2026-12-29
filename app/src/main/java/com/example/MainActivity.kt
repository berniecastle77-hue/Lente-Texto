package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.drawToBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ocr.CaptureCache
import com.example.ocr.ScanSource
import com.example.overlay.FloatingOcrService
import com.example.overlay.SelectionOverlayActivity
import com.example.ui.HistoryScreen
import com.example.ui.MainViewModel
import com.example.ui.ScannerScreen
import com.example.ui.SettingsScreen
import com.example.ui.theme.LenteTextoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  SCANNER(
    labelRes = R.string.nav_scanner,
    selectedIcon = Icons.Rounded.CenterFocusStrong,
    unselectedIcon = Icons.Outlined.CenterFocusWeak,
    testTag = "nav_scanner_tab",
  ),
  HISTORY(
    labelRes = R.string.nav_history,
    selectedIcon = Icons.Rounded.History,
    unselectedIcon = Icons.Outlined.History,
    testTag = "nav_history_tab",
  ),
  SETTINGS(
    labelRes = R.string.nav_settings,
    selectedIcon = Icons.Rounded.Settings,
    unselectedIcon = Icons.Outlined.Settings,
    testTag = "nav_settings_tab",
  ),
}

class MainActivity : ComponentActivity() {
  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val settings by viewModel.settings.collectAsStateWithLifecycle()
      LenteTextoTheme(themeMode = settings.themeMode) {
        LenteTextoApp(viewModel = viewModel)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LenteTextoApp(viewModel: MainViewModel) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()

  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val isServiceRunning by viewModel.isServiceRunning.collectAsStateWithLifecycle()
  val allRecords by viewModel.allRecords.collectAsStateWithLifecycle()
  val filteredRecords by viewModel.filteredRecords.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val pinnedOnly by viewModel.pinnedOnly.collectAsStateWithLifecycle()
  val selectedTagFilter by viewModel.selectedTagFilter.collectAsStateWithLifecycle()

  var currentTab by remember { mutableStateOf(MainTab.SCANNER) }
  var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
  var hasNotifPermission by remember { mutableStateOf(checkNotificationPermission(context)) }

  if (currentTab != MainTab.SCANNER) {
    BackHandler { currentTab = MainTab.SCANNER }
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        hasNotifPermission = checkNotificationPermission(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  fun launchOverlayActivity(bitmap: Bitmap, source: ScanSource) {
    CaptureCache.put(bitmap, source)
    val intent =
      Intent(context, SelectionOverlayActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    context.startActivity(intent)
  }

  // MediaProjection consent launcher
  val mediaProjectionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val data = result.data
      if (result.resultCode == Activity.RESULT_OK && data != null) {
        FloatingOcrService.start(context, result.resultCode, data)
      }
    }

  fun requestMediaProjection() {
    val manager = context.getSystemService(MediaProjectionManager::class.java)
    mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
  }

  // Overlay settings launcher
  val overlaySettingsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      hasOverlayPermission = Settings.canDrawOverlays(context)
    }

  fun openOverlaySettings() {
    val intent =
      Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      )
    overlaySettingsLauncher.launch(intent)
  }

  // Notification permission launcher (Android 13+)
  var launchProjectionAfterNotif by remember { mutableStateOf(false) }
  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPermission = granted || checkNotificationPermission(context)
      if (launchProjectionAfterNotif) {
        launchProjectionAfterNotif = false
        requestMediaProjection()
      }
    }

  // Zero-permission Photo Picker launcher
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        scope.launch {
          val bitmap = decodeUriToBitmap(context, uri)
          if (bitmap != null) {
            launchOverlayActivity(bitmap, ScanSource.IMAGE)
          } else {
            Toast.makeText(context, R.string.bubble_error_capture, Toast.LENGTH_SHORT).show()
          }
        }
      }
    }

  fun handleStartBubble() {
    if (!Settings.canDrawOverlays(context)) {
      openOverlaySettings()
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkNotificationPermission(context)) {
      launchProjectionAfterNotif = true
      notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      return
    }
    requestMediaProjection()
  }

  fun handleScanCurrentScreen() {
    runCatching {
        val targetView = (context as? Activity)?.window?.decorView ?: view
        val snapshot = targetView.drawToBitmap(Bitmap.Config.ARGB_8888)
        launchOverlayActivity(snapshot, ScanSource.LOCAL_TEST)
      }
      .onFailure {
        Toast.makeText(context, R.string.bubble_error_capture, Toast.LENGTH_SHORT).show()
      }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                painter = painterResource(R.drawable.ic_bubble_scan),
                contentDescription = null,
                tint = androidx.compose.ui.graphics.Color.Unspecified,
              )
              Spacer(Modifier.width(10.dp))
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
              titleContentColor = MaterialTheme.colorScheme.onBackground,
            ),
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            MainTab.entries.forEach { tab ->
              val selected = currentTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { currentTab = tab },
                modifier = Modifier.testTag(tab.testTag),
                icon = {
                  TabIconWithBadge(
                    tab = tab,
                    selected = selected,
                    historyCount = allRecords.size,
                  )
                },
                label = { Text(stringResource(tab.labelRes)) },
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            MainTab.entries.forEach { tab ->
              val selected = currentTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { currentTab = tab },
                modifier = Modifier.testTag(tab.testTag),
                icon = {
                  TabIconWithBadge(
                    tab = tab,
                    selected = selected,
                    historyCount = allRecords.size,
                  )
                },
                label = { Text(stringResource(tab.labelRes)) },
              )
            }
          }
        }

        when (currentTab) {
          MainTab.SCANNER ->
            ScannerScreen(
              isServiceRunning = isServiceRunning,
              hasOverlayPermission = hasOverlayPermission,
              hasNotificationPermission = hasNotifPermission,
              historyCount = allRecords.size,
              onStartBubble = ::handleStartBubble,
              onStopBubble = { FloatingOcrService.stop(context) },
              onScanNow = { FloatingOcrService.triggerCapture(context) },
              onPickImage = {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              onScanCurrentApp = ::handleScanCurrentScreen,
              onRequestOverlayPermission = ::openOverlaySettings,
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              modifier = Modifier.weight(1f),
            )

          MainTab.HISTORY ->
            HistoryScreen(
              records = filteredRecords,
              totalCount = allRecords.size,
              searchQuery = searchQuery,
              pinnedOnly = pinnedOnly,
              selectedTagFilter = selectedTagFilter,
              onSearchChange = viewModel::updateSearchQuery,
              onPinnedOnlyChange = viewModel::setPinnedOnly,
              onTagFilterChange = viewModel::setTagFilter,
              onTogglePin = viewModel::togglePin,
              onUpdateTag = viewModel::updateTag,
              onDeleteRecord = viewModel::deleteRecord,
              onClearUnpinned = viewModel::clearUnpinnedHistory,
              modifier = Modifier.weight(1f),
            )

          MainTab.SETTINGS ->
            SettingsScreen(
              settings = settings,
              onDefaultModeChange = viewModel::setDefaultMode,
              onOcrScriptChange = viewModel::setOcrScript,
              onJoinWithNewlineChange = viewModel::setJoinWithNewline,
              onAutoCloseChange = viewModel::setAutoCloseOnCopy,
              onSaveHistoryChange = viewModel::setSaveToHistory,
              onBubbleSizeChange = viewModel::setBubbleSize,
              onBubbleOpacityChange = viewModel::setBubbleOpacity,
              onHapticsChange = viewModel::setHapticsEnabled,
              onThemeModeChange = viewModel::setThemeMode,
              modifier = Modifier.weight(1f),
            )
        }
      }
    }
  }
}

@Composable
private fun TabIconWithBadge(
  tab: MainTab,
  selected: Boolean,
  historyCount: Int,
) {
  val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
  val desc = stringResource(tab.labelRes)
  if (tab == MainTab.HISTORY && historyCount > 0) {
    BadgedBox(
      badge = {
        Badge { Text(if (historyCount > 99) "99+" else historyCount.toString()) }
      }
    ) {
      Icon(imageVector = icon, contentDescription = desc)
    }
  } else {
    Icon(imageVector = icon, contentDescription = desc)
  }
}

private fun checkNotificationPermission(context: android.content.Context): Boolean {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  } else {
    true
  }
}

private suspend fun decodeUriToBitmap(context: android.content.Context, uri: Uri): Bitmap? =
  withContext(Dispatchers.IO) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val source = ImageDecoder.createSource(context.contentResolver, uri)
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxSide = maxOf(info.size.width, info.size.height)
            if (maxSide > 2400) {
              val scale = 2400f / maxSide
              decoder.setTargetSize(
                (info.size.width * scale).toInt().coerceAtLeast(1),
                (info.size.height * scale).toInt().coerceAtLeast(1),
              )
            }
          }
        } else {
          context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
          }
        }
      }
      .getOrNull()
  }
