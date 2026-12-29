package com.example.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppPreferences
import com.example.data.UserSettings
import com.example.ocr.CaptureCache
import com.example.ocr.ScanSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOcrService : Service() {

  companion object {
    const val ACTION_START = "com.example.overlay.ACTION_START"
    const val ACTION_CAPTURE_NOW = "com.example.overlay.ACTION_CAPTURE_NOW"
    const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_RESULT_DATA = "extra_result_data"

    private const val CHANNEL_ID = "lente_texto_overlay_channel"
    private const val NOTIFICATION_ID = 4102

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context, resultCode: Int, data: Intent) {
      val intent =
        Intent(context, FloatingOcrService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_RESULT_CODE, resultCode)
          putExtra(EXTRA_RESULT_DATA, data)
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun triggerCapture(context: Context) {
      val intent =
        Intent(context, FloatingOcrService::class.java).apply { action = ACTION_CAPTURE_NOW }
      context.startService(intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, FloatingOcrService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var windowManager: WindowManager
  private lateinit var preferences: AppPreferences
  private var currentSettings = UserSettings()

  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var imageReader: ImageReader? = null
  private var captureWidth = 0
  private var captureHeight = 0
  private var captureDensity = DisplayMetrics.DENSITY_DEFAULT

  private var bubbleContainer: LinearLayout? = null
  private var bubbleButton: FrameLayout? = null
  private var quickMenuContainer: LinearLayout? = null
  private var bubbleLayoutParams: WindowManager.LayoutParams? = null
  private var dismissTargetView: FrameLayout? = null
  private var dismissCircle: FrameLayout? = null
  private var isDismissAttached = false
  private var isOverDismissTarget = false
  private var isBubbleAttached = false
  private var isCapturing = false
  private var isMenuExpanded = false
  private var isSnappedLeft = false

  private val projectionCallback =
    object : MediaProjection.Callback() {
      override fun onStop() {
        mainHandler.post { shutdownService() }
      }

      override fun onCapturedContentResize(width: Int, height: Int) {
        if (width > 0 && height > 0 && (width != captureWidth || height != captureHeight)) {
          captureWidth = width
          captureHeight = height
          mainHandler.post { recreateVirtualDisplaySurface() }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    windowManager = getSystemService(WindowManager::class.java)
    preferences = AppPreferences(applicationContext)
    createNotificationChannel()

    serviceScope.launch {
      preferences.settingsFlow.collectLatest { settings ->
        currentSettings = settings
        applyBubbleAppearance(settings)
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START -> {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
          } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_RESULT_DATA)
          }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
          stopSelf()
          return START_NOT_STICKY
        }

        // Foreground service MUST be started with mediaProjection type BEFORE getMediaProjection()
        startAsForeground()

        try {
          initMediaProjection(resultCode, resultData)
          _isRunning.value = true
          if (Settings.canDrawOverlays(this)) {
            showFloatingBubble()
          }
        } catch (e: Throwable) {
          Toast.makeText(this, getString(R.string.bubble_error_capture), Toast.LENGTH_LONG).show()
          shutdownService()
        }
      }

      ACTION_CAPTURE_NOW -> {
        if (_isRunning.value) {
          captureCurrentScreen()
        }
      }

      ACTION_STOP -> {
        shutdownService()
      }
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun startAsForeground() {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java)
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
          }
      manager.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(): Notification {
    val openAppIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val scanPending =
      PendingIntent.getService(
        this,
        1,
        Intent(this, FloatingOcrService::class.java).apply { action = ACTION_CAPTURE_NOW },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val stopPending =
      PendingIntent.getService(
        this,
        2,
        Intent(this, FloatingOcrService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notification_scan)
      .setContentTitle(getString(R.string.notif_title))
      .setContentText(getString(R.string.notif_text))
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(openAppIntent)
      .addAction(0, getString(R.string.notif_action_scan), scanPending)
      .addAction(0, getString(R.string.notif_action_stop), stopPending)
      .build()
  }

  private fun getDisplayBoundsAndDensity(): Triple<Int, Int, Int> {
    val densityDpi = resources.displayMetrics.densityDpi
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = windowManager.maximumWindowMetrics.bounds
      Triple(bounds.width().coerceAtLeast(1), bounds.height().coerceAtLeast(1), densityDpi)
    } else {
      val dm = resources.displayMetrics
      Triple(dm.widthPixels.coerceAtLeast(1), dm.heightPixels.coerceAtLeast(1), densityDpi)
    }
  }

  private fun initMediaProjection(resultCode: Int, data: Intent) {
    releaseMediaProjection()
    val manager = getSystemService(MediaProjectionManager::class.java)
    val projection = manager.getMediaProjection(resultCode, data)
      ?: error("MediaProjection returned null")
    projection.registerCallback(projectionCallback, mainHandler)
    mediaProjection = projection

    val (w, h, dpi) = getDisplayBoundsAndDensity()
    captureWidth = w
    captureHeight = h
    captureDensity = dpi
    recreateVirtualDisplaySurface()
  }

  private fun recreateVirtualDisplaySurface() {
    val projection = mediaProjection ?: return
    val w = captureWidth.coerceAtLeast(1)
    val h = captureHeight.coerceAtLeast(1)
    val dpi = captureDensity.coerceAtLeast(DisplayMetrics.DENSITY_LOW)

    imageReader?.close()
    val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
    imageReader = reader

    val existing = virtualDisplay
    if (existing != null) {
      existing.resize(w, h, dpi)
      existing.surface = reader.surface
    } else {
      virtualDisplay =
        projection.createVirtualDisplay(
          "LenteTextoVirtualDisplay",
          w,
          h,
          dpi,
          DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
          reader.surface,
          null,
          mainHandler,
        )
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun showFloatingBubble() {
    if (isBubbleAttached) return
    val (screenW, screenH, _) = getDisplayBoundsAndDensity()
    val sizePx = dpToPx(currentSettings.bubbleSize.dpValue)

    val container =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }

    val button =
      FrameLayout(this).apply {
        contentDescription = getString(R.string.bubble_cd_scan)
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E60F172A"))
            setStroke(dpToPx(2), Color.parseColor("#26DFC8"))
          }
        elevation = dpToPx(10).toFloat()
        alpha = currentSettings.bubbleOpacity

        val icon =
          ImageView(context).apply {
            setImageResource(R.drawable.ic_bubble_scan)
            scaleType = ImageView.ScaleType.FIT_CENTER
          }
        val iconSize = (sizePx * 0.56f).toInt()
        addView(icon, FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
      }

    val menu = createQuickMenu()
    menu.visibility = View.GONE

    container.addView(button, LinearLayout.LayoutParams(sizePx, sizePx))
    container.addView(
      menu,
      LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply { marginStart = dpToPx(8) },
    )

    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
          @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        },
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = screenW - sizePx - dpToPx(12)
        y = (screenH * 0.42f).toInt()
      }

    var startX = 0
    var startY = 0
    var touchStartX = 0f
    var touchStartY = 0f
    var dragged = false
    var longPressTriggered = false

    val longPressRunnable = Runnable {
      longPressTriggered = true
      if (currentSettings.hapticsEnabled) {
        button.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      }
      toggleQuickMenu()
    }

    button.setOnTouchListener { view, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          startX = params.x
          startY = params.y
          touchStartX = event.rawX
          touchStartY = event.rawY
          dragged = false
          longPressTriggered = false
          view.animate().alpha(1f).scaleX(0.94f).scaleY(0.94f).setDuration(100).start()
          mainHandler.postDelayed(longPressRunnable, 480L)
          true
        }

        MotionEvent.ACTION_MOVE -> {
          val dx = event.rawX - touchStartX
          val dy = event.rawY - touchStartY
          if (abs(dx) > dpToPx(6) || abs(dy) > dpToPx(6)) {
            if (!dragged) {
              showDismissTarget()
            }
            dragged = true
            mainHandler.removeCallbacks(longPressRunnable)
            if (isMenuExpanded) {
              isMenuExpanded = false
              menu.visibility = View.GONE
            }
            val (curW, curH, _) = getDisplayBoundsAndDensity()
            val curSize = button.width.coerceAtLeast(sizePx)
            params.x = (startX + dx.toInt()).coerceIn(0, (curW - curSize).coerceAtLeast(0))
            params.y =
              (startY + dy.toInt()).coerceIn(dpToPx(24), (curH - curSize - dpToPx(48)).coerceAtLeast(0))
            try {
              windowManager.updateViewLayout(container, params)
            } catch (_: IllegalArgumentException) {
            }
            updateDismissHoverState(
              bubbleCenterX = params.x + curSize / 2f,
              bubbleCenterY = params.y + curSize / 2f,
              screenW = curW,
              screenH = curH,
            )
          }
          true
        }

        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          mainHandler.removeCallbacks(longPressRunnable)
          view
            .animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(if (isMenuExpanded) 1f else currentSettings.bubbleOpacity)
            .setDuration(140)
            .start()
          if (dragged) {
            val shouldClose = isOverDismissTarget && event.actionMasked == MotionEvent.ACTION_UP
            hideDismissTarget()
            if (shouldClose) {
              if (currentSettings.hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              }
              shutdownService()
              return@setOnTouchListener true
            }
            snapBubbleToNearestEdge()
          } else if (!longPressTriggered && event.actionMasked == MotionEvent.ACTION_UP) {
            if (isMenuExpanded) {
              toggleQuickMenu()
            } else {
              if (currentSettings.hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
              }
              captureCurrentScreen()
            }
          }
          true
        }

        else -> false
      }
    }

    bubbleContainer = container
    bubbleButton = button
    quickMenuContainer = menu
    bubbleLayoutParams = params

    try {
      windowManager.addView(container, params)
      isBubbleAttached = true
    } catch (_: Throwable) {
      isBubbleAttached = false
    }
  }

  private fun createQuickMenu(): LinearLayout {
    val menu =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpToPx(6), dpToPx(4), dpToPx(6), dpToPx(4))
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(24).toFloat()
            setColor(Color.parseColor("#F00F172A"))
            setStroke(dpToPx(1), Color.parseColor("#334155"))
          }
        elevation = dpToPx(8).toFloat()
      }

    val homeBtn =
      createMiniActionButton(
        iconRes = android.R.drawable.ic_menu_compass,
        tint = Color.parseColor("#26DFC8"),
        cd = getString(R.string.bubble_cd_home),
      ) {
        toggleQuickMenu()
        val intent =
          Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
          }
        startActivity(intent)
      }

    val closeBtn =
      createMiniActionButton(
        iconRes = android.R.drawable.ic_menu_close_clear_cancel,
        tint = Color.parseColor("#F87171"),
        cd = getString(R.string.bubble_cd_close),
      ) {
        shutdownService()
      }

    menu.addView(homeBtn)
    menu.addView(closeBtn)
    return menu
  }

  private fun createMiniActionButton(
    iconRes: Int,
    tint: Int,
    cd: String,
    onClick: () -> Unit,
  ): ImageView {
    val size = dpToPx(40)
    return ImageView(this).apply {
      layoutParams =
        LinearLayout.LayoutParams(size, size).apply {
          marginStart = dpToPx(2)
          marginEnd = dpToPx(2)
        }
      setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
      setImageResource(iconRes)
      setColorFilter(tint)
      contentDescription = cd
      setOnClickListener { onClick() }
    }
  }

  private fun toggleQuickMenu() {
    val menu = quickMenuContainer ?: return
    val container = bubbleContainer ?: return
    val params = bubbleLayoutParams ?: return
    isMenuExpanded = !isMenuExpanded
    menu.visibility = if (isMenuExpanded) View.VISIBLE else View.GONE
    // Keep menu on the inside of whichever edge the bubble is snapped to
    container.removeAllViews()
    val button = bubbleButton ?: return
    if (isSnappedLeft) {
      container.addView(button)
      container.addView(menu)
    } else {
      container.addView(menu)
      container.addView(button)
    }
    try {
      windowManager.updateViewLayout(container, params)
    } catch (_: IllegalArgumentException) {
    }
  }

  private fun snapBubbleToNearestEdge() {
    val container = bubbleContainer ?: return
    val params = bubbleLayoutParams ?: return
    val button = bubbleButton ?: return
    val (screenW, _, _) = getDisplayBoundsAndDensity()
    val width = button.width.coerceAtLeast(dpToPx(currentSettings.bubbleSize.dpValue))
    val margin = dpToPx(10)
    val midX = params.x + width / 2
    val targetX =
      if (midX < screenW / 2) {
        isSnappedLeft = true
        margin
      } else {
        isSnappedLeft = false
        (screenW - width - margin).coerceAtLeast(0)
      }

    ValueAnimator.ofInt(params.x, targetX).apply {
      duration = 200L
      interpolator = DecelerateInterpolator()
      addUpdateListener { anim ->
        params.x = anim.animatedValue as Int
        try {
          if (isBubbleAttached) windowManager.updateViewLayout(container, params)
        } catch (_: IllegalArgumentException) {
        }
      }
      start()
    }
  }

  private fun applyBubbleAppearance(settings: UserSettings) {
    val button = bubbleButton ?: return
    val container = bubbleContainer ?: return
    val params = bubbleLayoutParams ?: return
    val sizePx = dpToPx(settings.bubbleSize.dpValue)
    button.layoutParams =
      (button.layoutParams as LinearLayout.LayoutParams).apply {
        width = sizePx
        height = sizePx
      }
    button.alpha = if (isMenuExpanded) 1f else settings.bubbleOpacity
    val icon = button.getChildAt(0) as? ImageView
    val iconSize = (sizePx * 0.56f).toInt()
    icon?.layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
    try {
      if (isBubbleAttached) windowManager.updateViewLayout(container, params)
    } catch (_: IllegalArgumentException) {
    }
  }

  private fun captureCurrentScreen() {
    if (isCapturing) return
    val reader = imageReader ?: return
    isCapturing = true

    // Hide bubble momentarily so it does not obstruct text in the screenshot
    bubbleContainer?.visibility = View.INVISIBLE

    mainHandler.postDelayed({ grabFrameWithRetry(reader, attempt = 0) }, 160L)
  }

  private fun grabFrameWithRetry(reader: ImageReader, attempt: Int) {
    val image =
      try {
        reader.acquireLatestImage()
      } catch (_: Throwable) {
        null
      }

    if (image == null) {
      if (attempt < 5) {
        mainHandler.postDelayed({ grabFrameWithRetry(reader, attempt + 1) }, 70L)
      } else {
        restoreBubbleAfterCapture()
        Toast.makeText(this, getString(R.string.bubble_error_capture), Toast.LENGTH_SHORT).show()
      }
      return
    }

    val bitmap =
      try {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val paddedBitmap =
          Bitmap.createBitmap(
            image.width + rowPadding / pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888,
          )
        paddedBitmap.copyPixelsFromBuffer(buffer)
        if (rowPadding == 0) {
          paddedBitmap
        } else {
          val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height)
          paddedBitmap.recycle()
          cropped
        }
      } catch (_: Throwable) {
        null
      } finally {
        image.close()
      }

    restoreBubbleAfterCapture()

    if (bitmap == null) {
      Toast.makeText(this, getString(R.string.bubble_error_capture), Toast.LENGTH_SHORT).show()
      return
    }

    CaptureCache.put(bitmap, ScanSource.SCREEN)
    val overlayIntent =
      Intent(this, SelectionOverlayActivity::class.java).apply {
        flags =
          Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    startActivity(overlayIntent)
  }

  private fun restoreBubbleAfterCapture() {
    isCapturing = false
    bubbleContainer?.visibility = View.VISIBLE
  }

  private fun showDismissTarget() {
    if (isDismissAttached) return
    val size = dpToPx(62)
    val wrapper =
      FrameLayout(this).apply {
        alpha = 0f
        translationY = dpToPx(32).toFloat()
      }

    val circle =
      FrameLayout(this).apply {
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E60F172A"))
            setStroke(dpToPx(2), Color.parseColor("#94A3B8"))
          }
        elevation = dpToPx(12).toFloat()
        val closeIcon =
          ImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#F1F5F9"))
            contentDescription = getString(R.string.bubble_drop_to_close)
          }
        addView(closeIcon, FrameLayout.LayoutParams(dpToPx(26), dpToPx(26), Gravity.CENTER))
      }

    wrapper.addView(circle, FrameLayout.LayoutParams(size, size, Gravity.CENTER))

    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
          @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        },
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        y = dpToPx(56)
      }

    dismissTargetView = wrapper
    dismissCircle = circle
    isOverDismissTarget = false

    try {
      windowManager.addView(wrapper, params)
      isDismissAttached = true
      wrapper.animate().alpha(1f).translationY(0f).setDuration(180).start()
    } catch (_: Throwable) {
      isDismissAttached = false
    }
  }

  private fun updateDismissHoverState(
    bubbleCenterX: Float,
    bubbleCenterY: Float,
    screenW: Int,
    screenH: Int,
  ) {
    val circle = dismissCircle ?: return
    val targetCenterX = screenW / 2f
    val targetCenterY = screenH - dpToPx(56 + 31).toFloat()
    val dx = bubbleCenterX - targetCenterX
    val dy = bubbleCenterY - targetCenterY
    val inside = kotlin.math.sqrt(dx * dx + dy * dy) < dpToPx(82)

    if (inside != isOverDismissTarget) {
      isOverDismissTarget = inside
      if (inside && currentSettings.hapticsEnabled) {
        circle.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
      }
      circle.background =
        GradientDrawable().apply {
          shape = GradientDrawable.OVAL
          setColor(Color.parseColor(if (inside) "#E6DC2626" else "#E60F172A"))
          setStroke(dpToPx(2), Color.parseColor(if (inside) "#FCA5A5" else "#94A3B8"))
        }
      circle
        .animate()
        .scaleX(if (inside) 1.2f else 1f)
        .scaleY(if (inside) 1.2f else 1f)
        .setDuration(120)
        .start()
    }
  }

  private fun hideDismissTarget() {
    isOverDismissTarget = false
    val view = dismissTargetView
    if (isDismissAttached && view != null) {
      try {
        windowManager.removeView(view)
      } catch (_: Throwable) {
      }
    }
    isDismissAttached = false
    dismissTargetView = null
    dismissCircle = null
  }

  private fun removeFloatingBubble() {
    hideDismissTarget()
    if (isBubbleAttached) {
      try {
        bubbleContainer?.let { windowManager.removeView(it) }
      } catch (_: Throwable) {
      }
      isBubbleAttached = false
    }
    bubbleContainer = null
    bubbleButton = null
    quickMenuContainer = null
  }

  private fun releaseMediaProjection() {
    try {
      virtualDisplay?.release()
    } catch (_: Throwable) {
    }
    virtualDisplay = null

    try {
      imageReader?.close()
    } catch (_: Throwable) {
    }
    imageReader = null

    try {
      mediaProjection?.unregisterCallback(projectionCallback)
      mediaProjection?.stop()
    } catch (_: Throwable) {
    }
    mediaProjection = null
  }

  private fun shutdownService() {
    _isRunning.value = false
    removeFloatingBubble()
    releaseMediaProjection()
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    _isRunning.value = false
    serviceScope.cancel()
    mainHandler.removeCallbacksAndMessages(null)
    removeFloatingBubble()
    releaseMediaProjection()
    super.onDestroy()
  }

  private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}
