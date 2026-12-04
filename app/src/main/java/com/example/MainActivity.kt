package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

enum class FlashPattern(val label: String) {
  SLOW_BLINK("Kedip Pelan (1x / 2s)"),
  FAST_BLINK("Kedip Cepat (2x / 1s)"),
  ALWAYS_ON("Nyala Terus")
}

enum class ScreenState {
  SETTINGS,
  PRANK
}

class MainActivity : ComponentActivity() {

  private var currentScreen by mutableStateOf(ScreenState.SETTINGS)
  private var selectedWallpaper by mutableStateOf("hantu") // "hantu", "mantan", "polisi"
  private var customText by mutableStateOf("HP TERKUNCI")
  private var flashlightEnabled by mutableStateOf(true)
  private var flashlightPattern by mutableStateOf(FlashPattern.SLOW_BLINK)
  private var autoUnlockSeconds by mutableStateOf(60)
  private var bannerMessage by mutableStateOf<String?>(null)

  private var cameraManager: CameraManager? = nullptr_compat()
  private var cameraId: String? = null
  private var flashlightJob: Job? = null
  private val volumeUpTimestamps = mutableListOf<Long>()
  private var autoUnlockJob: Job? = null

  private val cameraPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
      if (isGranted) {
        startFlashlight()
      }
    }

  private fun nullptr_compat(): CameraManager? {
    return getSystemService(Context.CAMERA_SERVICE) as? CameraManager
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    cameraManager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    try {
      cameraId = cameraManager?.cameraIdList?.firstOrNull()
    } catch (e: Exception) {
      e.printStackTrace()
    }

    setContent {
      MyApplicationTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          if (currentScreen == ScreenState.SETTINGS) {
            SettingsScreen(
              wallpaper = selectedWallpaper,
              onWallpaperChange = { selectedWallpaper = it },
              customText = customText,
              onCustomTextChange = { customText = it },
              flashlightEnabled = flashlightEnabled,
              onFlashlightToggle = { flashlightEnabled = it },
              flashlightPattern = flashlightPattern,
              onPatternChange = { flashlightPattern = it },
              autoUnlockSeconds = autoUnlockSeconds,
              onAutoUnlockChange = { autoUnlockSeconds = it },
              bannerMessage = bannerMessage,
              onStartPrank = {
                bannerMessage = null
                triggerPrankStart()
              }
            )
          } else {
            PrankLockScreen(
              wallpaper = selectedWallpaper,
              customText = customText,
              flashlightEnabled = flashlightEnabled,
              autoUnlockSeconds = autoUnlockSeconds,
              onExitPrank = { reason ->
                stopFlashlight()
                autoUnlockJob?.cancel()
                currentScreen = ScreenState.SETTINGS
                bannerMessage = reason
                vibrate(300)
              },
              onBackBlocked = {
                triggerBackBlockedFeedback()
              }
            )
          }
        }
      }
    }
  }

  private fun triggerPrankStart() {
    currentScreen = ScreenState.PRANK
    // Check camera permission if flashlight enabled
    if (flashlightEnabled) {
      if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
        startFlashlight()
      } else {
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
      }
    }
    startAutoTimer()
  }

  private fun startAutoTimer() {
    autoUnlockJob?.cancel()
    autoUnlockJob = CoroutineScope(Dispatchers.Main).launch {
      delay(autoUnlockSeconds * 1000L)
      if (currentScreen == ScreenState.PRANK) {
        stopFlashlight()
        currentScreen = ScreenState.SETTINGS
        bannerMessage = "WAKTU HABIS - PRANK SELESAI"
        vibrate(400)
      }
    }
  }

  private fun startFlashlight() {
    if (cameraId == null || cameraManager == null) return
    flashlightJob?.cancel()
    flashlightJob = CoroutineScope(Dispatchers.IO).launch {
      try {
        when (flashlightPattern) {
          FlashPattern.SLOW_BLINK -> {
            while (true) {
              setTorch(true)
              delay(500)
              setTorch(false)
              delay(1500)
            }
          }
          FlashPattern.FAST_BLINK -> {
            while (true) {
              setTorch(true)
              delay(200)
              setTorch(false)
              delay(300)
              setTorch(true)
              delay(200)
              setTorch(false)
              delay(800)
            }
          }
          FlashPattern.ALWAYS_ON -> {
            setTorch(true)
            delay(Long.MAX_VALUE)
          }
        }
      } catch (e: Exception) {
        e.printStackTrace()
      } finally {
        setTorch(false)
      }
    }
  }

  private fun stopFlashlight() {
    flashlightJob?.cancel()
    flashlightJob = null
    try {
      if (cameraId != null && cameraManager != null) {
        cameraManager?.setTorchMode(cameraId!!, false)
      }
    } catch (e: Exception) {
      e.printStackTrace()
    }
  }

  private fun setTorch(on: Boolean) {
    try {
      if (cameraId != null && cameraManager != null) {
        cameraManager?.setTorchMode(cameraId!!, on)
      }
    } catch (e: Exception) {
      e.printStackTrace()
    }
  }

  private fun vibrate(durationMillis: Long) {
    try {
      val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vibratorManager?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator?.vibrate(VibrationEffect.createOneShot(durationMillis, VibrationEffect.DEFAULT_AMPLITUDE))
      } else {
        @Suppress("DEPRECATION")
        vibrator?.vibrate(durationMillis)
      }
    } catch (e: Exception) {
      e.printStackTrace()
    }
  }

  private fun triggerBackBlockedFeedback() {
    vibrate(200)
    Toast.makeText(this, "TOMBOL BACK DINONAKTIFKAN", Toast.LENGTH_SHORT).show()
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (currentScreen == ScreenState.PRANK) {
      if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
        val now = System.currentTimeMillis()
        volumeUpTimestamps.removeAll { now - it > 2000 }
        volumeUpTimestamps.add(now)
        if (volumeUpTimestamps.size >= 3) {
          volumeUpTimestamps.clear()
          stopFlashlight()
          autoUnlockJob?.cancel()
          currentScreen = ScreenState.SETTINGS
          bannerMessage = "PRANK BERHASIL! Kena Lu"
          vibrate(300)
        }
        return true // Consume volume up so it doesn't change ring volume during prank
      }
      if (keyCode == KeyEvent.KEYCODE_BACK) {
        triggerBackBlockedFeedback()
        return true
      }
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onPause() {
    super.onPause()
    if (currentScreen == ScreenState.PRANK) {
      stopFlashlight()
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    stopFlashlight()
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  wallpaper: String,
  onWallpaperChange: (String) -> Unit,
  customText: String,
  onCustomTextChange: (String) -> Unit,
  flashlightEnabled: Boolean,
  onFlashlightToggle: (Boolean) -> Unit,
  flashlightPattern: FlashPattern,
  onPatternChange: (FlashPattern) -> Unit,
  autoUnlockSeconds: Int,
  onAutoUnlockChange: (Int) -> Unit,
  bannerMessage: String?,
  onStartPrank: () -> Unit
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("FAKE LOCK", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("PRANKBOX - Offline Edition", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
      )
    }
  ) { paddingValues ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      if (bannerMessage != null) {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = if (bannerMessage.contains("BERHASIL")) Color(0xFF2E7D32) else Color(0xFFC62828)
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = bannerMessage,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(16.dp),
            textAlign = TextAlign.Center
          )
        }
      }

      // Wallpaper Selection
      Text("Pilih Tema Wallpaper", fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        WallpaperOptionCard(
          title = "Hantu",
          isSelected = wallpaper == "hantu",
          drawableRes = R.drawable.wallpaper_hantu,
          modifier = Modifier.weight(1.8f),
          onClick = { onWallpaperChange("hantu") }
        )
        WallpaperOptionCard(
          title = "Mantan",
          isSelected = wallpaper == "mantan",
          drawableRes = R.drawable.wallpaper_mantan,
          modifier = Modifier.weight(1.8f),
          onClick = { onWallpaperChange("mantan") }
        )
        WallpaperOptionCard(
          title = "Polisi",
          isSelected = wallpaper == "polisi",
          drawableRes = R.drawable.wallpaper_polisi,
          modifier = Modifier.weight(1.8f),
          onClick = { onWallpaperChange("polisi") }
        )
      }

      // Custom Text Input
      OutlinedTextField(
        value = customText,
        onValueChange = onCustomTextChange,
        label = { Text("Teks Layar Terkunci") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
      )

      // Flashlight Toggle & Pattern
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.FlashOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text("Senter Belakang Kedip", fontWeight = FontWeight.Medium)
            }
            Switch(checked = flashlightEnabled, onCheckedChange = onFlashlightToggle)
          }

          if (flashlightEnabled) {
            Text("Pola Senter:", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              FlashPattern.values().forEach { pattern ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPatternChange(pattern) }
                    .padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  RadioButton(
                    selected = flashlightPattern == pattern,
                    onClick = { onPatternChange(pattern) }
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(pattern.label, fontSize = 14.sp)
                }
              }
            }
          }
        }
      }

      // Auto Unlock Timer
      Text("Pilih Auto-Unlock", fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(30, 60, 120).forEach { secs ->
          Button(
            onClick = { onAutoUnlockChange(secs) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(
              containerColor = if (autoUnlockSeconds == secs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            )
          ) {
            Text("${secs} Detik", color = if (autoUnlockSeconds == secs) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }

      Spacer(modifier = Modifier.weight(1f))

      // Big Red Button
      Button(
        onClick = onStartPrank,
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
      ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White)
        Spacer(modifier = Modifier.width(8.dp))
        Text("MULAI PRANK", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
      }
    }
  }
}

@Composable
fun WallpaperOptionCard(
  title: String,
  isSelected: Boolean,
  drawableRes: Int,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Card(
    modifier = modifier
      .height(100.dp)
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Image(
        painter = painterResource(id = drawableRes),
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.35f))
      )
      Text(
        text = title,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(4.dp),
        fontSize = 14.sp
      )
    }
  }
}

@Composable
fun PrankLockScreen(
  wallpaper: String,
  customText: String,
  flashlightEnabled: Boolean,
  autoUnlockSeconds: Int,
  onExitPrank: (String) -> Unit,
  onBackBlocked: () -> Unit
) {
  val context = LocalContext.current
  val wallpaperRes = when (wallpaper) {
    "mantan" -> R.drawable.wallpaper_mantan
    "polisi" -> R.drawable.wallpaper_polisi
    else -> R.drawable.wallpaper_hantu
  }

  // Fullscreen and Hide System Bars
  val view = androidx.compose.ui.platform.LocalView.current
  DisposableEffect(Unit) {
    val window = (view.context as? android.app.Activity)?.window
    window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    if (window != null) {
      WindowCompat.setDecorFitsSystemWindows(window, false)
      val controller = WindowInsetsControllerCompat(window, view)
      controller.hide(WindowInsetsCompat.Type.systemBars())
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      if (window != null) {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val controller = WindowInsetsControllerCompat(window, view)
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  // Intercept Back Button
  BackHandler {
    onBackBlocked()
  }

  // Real-time clock state
  var currentTime by remember { mutableStateOf("") }
  var currentDate by remember { mutableStateOf("") }
  LaunchedEffect(Unit) {
    while (true) {
      val now = Calendar.getInstance().time
      currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
      currentDate = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("id", "ID")).format(now)
      delay(1000)
    }
  }

  // PIN Error Shake & State
  var pinErrorText by remember { mutableStateOf(false) }
  val shakeOffset = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()

  Box(modifier = Modifier.fillMaxSize()) {
    // Wallpaper background
    Image(
      painter = painterResource(id = wallpaperRes),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    // Dark overlay for readability
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color.Black.copy(alpha = 0.5f), Color.Black.copy(alpha = 0.85f))
          )
        )
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // Top Clock & Date
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = 48.dp)
      ) {
        Icon(
          Icons.Default.Lock,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.8f),
          modifier = Modifier.size(32.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = currentTime.ifEmpty { "23:59" },
          fontSize = 64.sp,
          fontWeight = FontWeight.Bold,
          color = Color.White
        )
        Text(
          text = currentDate,
          fontSize = 16.sp,
          color = Color.White.copy(alpha = 0.8f)
        )
      }

      // Middle Status & PIN Prompt
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Text(
          text = customText,
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          color = Color(0xFFFF5252),
          textAlign = TextAlign.Center
        )
        Text(
          text = "Masukkan Kode Rahasia",
          fontSize = 14.sp,
          color = Color.White.copy(alpha = 0.7f)
        )

        // 4 PIN Dots
        Row(
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          modifier = Modifier.offset(x = shakeOffset.value.dp)
        ) {
          repeat(4) {
            Box(
              modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.4f))
            )
          }
        }

        if (pinErrorText) {
          Text(
            text = "PIN SALAH",
            color = Color(0xFFFF5252),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
          )
        }
      }

      // Fake Number Pad
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        val rows = listOf(
          listOf("1", "2", "3"),
          listOf("4", "5", "6"),
          listOf("7", "8", "9"),
          listOf("", "0", "")
        )
        rows.forEach { row ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            row.forEach { digit ->
              if (digit.isNotEmpty()) {
                Button(
                  onClick = {
                    // Trigger shake and error on any pin tap
                    scope.launch {
                      pinErrorText = true
                      shakeOffset.animateTo(
                        targetValue = 10f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessHigh)
                      )
                      shakeOffset.animateTo(-10f)
                      shakeOffset.animateTo(0f)
                      delay(1000)
                      pinErrorText = false
                    }
                  },
                  modifier = Modifier
                    .weight(1f)
                    .height(64.dp),
                  shape = CircleShape,
                  colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f))
                ) {
                  Text(digit, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
              } else {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }

      // Bottom info text
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 16.dp)) {
        if (flashlightEnabled) {
          Text(
            text = "Senter Aktif",
            fontSize = 12.sp,
            color = Color(0xFFFFD54F),
            fontWeight = FontWeight.Medium
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Tekan Volume Naik (▲) 3x untuk keluar",
          fontSize = 11.sp,
          color = Color.White.copy(alpha = 0.5f),
          textAlign = TextAlign.Center
        )
      }
    }
  }
}
