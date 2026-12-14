package com.l7.player

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

private val Ink = Color(0xFF08090D)
private val Panel = Color(0xFF151821)
private val Accent = Color(0xFFC4A7FF)
private val Muted = Color(0xFF9CA3AF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent { L7App(intent?.data) }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun L7App(incoming: Uri?) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val prefs = remember { context.getSharedPreferences("l7_settings", 0) }
    var videoUri by remember { mutableStateOf(incoming) }
    var subtitleUri by remember { mutableStateOf<Uri?>(null) }
    var urlText by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf(if (incoming == null) "افتح ملفاً أو الصق رابط فيديو مباشر" else "جاري تجهيز الفيديو…") }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var brightness by rememberSaveable { mutableFloatStateOf(prefs.getFloat("video_brightness", 0f)) }
    var contrast by rememberSaveable { mutableFloatStateOf(prefs.getFloat("video_contrast", 0f)) }
    var saturation by rememberSaveable { mutableFloatStateOf(prefs.getFloat("video_saturation", 0f)) }
    var volume by rememberSaveable { mutableFloatStateOf(prefs.getFloat("volume", 1f)) }
    var speed by rememberSaveable { mutableFloatStateOf(prefs.getFloat("speed", 1f)) }
    var subtitleSize by rememberSaveable { mutableFloatStateOf(prefs.getFloat("subtitle_size", 22f)) }
    var fitMode by rememberSaveable { mutableIntStateOf(prefs.getInt("fit_mode", AspectRatioFrameLayout.RESIZE_MODE_FIT)) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setVideoEffects(listOf(Brightness(brightness), Contrast(contrast), HslAdjustment.Builder().build()))
            setSeekBackIncrementMs(10_000)
            setSeekForwardIncrementMs(10_000)
            volume = 1f
        }
    }

    fun applyPictureControls() {
        player.setVideoEffects(
            listOf(
                Brightness(brightness.coerceIn(-1f, 1f)),
                Contrast(contrast.coerceIn(-1f, 1f)),
                HslAdjustment.Builder().adjustSaturation(saturation.coerceIn(-100f, 100f)).build()
            )
        )
        prefs.edit().putFloat("video_brightness", brightness)
            .putFloat("video_contrast", contrast)
            .putFloat("video_saturation", saturation).apply()
    }

    fun playUri(uri: Uri, subtitle: Uri? = null) {
        runCatching {
            val builder = MediaItem.Builder().setUri(uri)
            if (subtitle != null) {
                val ext = subtitle.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
                val mime = when (ext) {
                    "ass", "ssa" -> MimeTypes.TEXT_SSA
                    "vtt" -> MimeTypes.TEXT_VTT
                    "ttml", "xml" -> MimeTypes.APPLICATION_TTML
                    else -> MimeTypes.APPLICATION_SUBRIP
                }
                builder.setSubtitleConfigurations(
                    listOf(MediaItem.SubtitleConfiguration.Builder(subtitle)
                        .setMimeType(mime).setLanguage("ara").setSelectionFlags(0).build())
                )
            }
            applyPictureControls()
            player.setMediaItem(builder.build())
            player.setPlaybackParameters(PlaybackParameters(speed))
            player.volume = volume
            player.prepare()
            player.playWhenReady = true
            videoUri = uri
            subtitleUri = subtitle
            message = if (subtitle != null) "تم تشغيل الفيديو مع الترجمة" else "يتم تشغيل الفيديو"
        }.onFailure { message = "تعذّر فتح الملف: ${it.localizedMessage ?: "صيغة غير مدعومة"}" }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            playUri(uri)
        }
    }
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val current = videoUri
            if (current == null) message = "افتح الفيديو أولاً ثم أضف الترجمة" else playUri(current, uri)
        }
    }

    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(videoUri) { if (videoUri != null && player.currentMediaItem == null) playUri(videoUri!!) }
    LaunchedEffect(brightness, contrast, saturation) { applyPictureControls() }
    LaunchedEffect(volume) { player.volume = volume; prefs.edit().putFloat("volume", volume).apply() }
    LaunchedEffect(speed) { player.setPlaybackParameters(PlaybackParameters(speed)); prefs.edit().putFloat("speed", speed).apply() }
    LaunchedEffect(subtitleSize) { prefs.edit().putFloat("subtitle_size", subtitleSize).apply() }
    LaunchedEffect(fullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        WindowCompat.setDecorFitsSystemWindows(window, !fullscreen)
        val bars = WindowInsetsControllerCompat(window, view)
        if (fullscreen) {
            bars.hide(WindowInsetsCompat.Type.systemBars())
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else bars.show(WindowInsetsCompat.Type.systemBars())
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent, onSurface = Color.White)) {
        Column(
            Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = if (fullscreen) 4.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!fullscreen) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("L7 PLAYER", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                        Text("CINEMA • ANDROID", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { settingsOpen = !settingsOpen }, shape = RoundedCornerShape(14.dp)) {
                            Text(if (settingsOpen) "إخفاء الإعدادات" else "الصورة والصوت")
                        }
                        Button(onClick = { fullscreen = true }, shape = RoundedCornerShape(14.dp)) { Text("ملء الشاشة") }
                    }
                }
            }
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(if (fullscreen) 0.dp else 22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black)) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply {
                        player = this@L7App.player
                        useController = true
                        controllerShowTimeoutMs = 3500
                        setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        resizeMode = fitMode
                        subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSize)
                    } },
                    update = { pv ->
                        pv.player = player
                        pv.resizeMode = fitMode
                        pv.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSize)
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 8.7f)
                )
            }
            Text(message, color = Muted, fontSize = 13.sp)
            if (fullscreen) {
                TextButton(onClick = { fullscreen = false }) { Text("إظهار القوائم", color = Accent) }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { videoPicker.launch(arrayOf("video/*", "audio/*")) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("فتح فيديو") }
                    OutlinedButton(onClick = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream")) },
                        Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("إضافة ترجمة") }
                }
                OutlinedTextField(urlText, { urlText = it }, Modifier.fillMaxWidth(), label = { Text("رابط مباشر للفيديو") },
                    singleLine = true, shape = RoundedCornerShape(14.dp))
                Button(onClick = {
                    val uri = runCatching { Uri.parse(urlText.trim()) }.getOrNull()
                    if (uri != null && (uri.scheme == "https" || uri.scheme == "http")) playUri(uri)
                    else message = "أدخل رابط HTTP أو HTTPS مباشر لملف فيديو أو بث متوافق"
                }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("تشغيل الرابط") }
            }
            if (settingsOpen && !fullscreen) {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ضبط الصورة", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("مؤثرات فعلية على إطارات الفيديو عبر Media3 OpenGL، وليست مجرد تغيير لسطوع واجهة التطبيق.", color = Muted, fontSize = 12.sp)
                        SettingSlider("سطوع الفيديو", brightness, -0.5f..0.5f, { brightness = it }, "${(brightness * 100).toInt()}")
                        SettingSlider("التباين", contrast, -0.5f..0.5f, { contrast = it }, "${(contrast * 100).toInt()}")
                        SettingSlider("التشبع", saturation, -100f..100f, { saturation = it }, "${saturation.toInt()}")
                        Text("الجاما وخرائط HDR المتقدمة تحتاج libmpv؛ لم أضع لها منزلقاً وهمياً.", color = Color(0xFFFFD18A), fontSize = 11.sp)
                        HorizontalDivider(color = Color.DarkGray)
                        Text("الصوت والتشغيل", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        SettingSlider("مستوى الصوت", volume, 0f..1f, { volume = it }, "${(volume * 100).toInt()}%")
                        SettingSlider("سرعة التشغيل", speed, 0.5f..2f, { speed = it }, "${"%.2f".format(speed)}×")
                        HorizontalDivider(color = Color.DarkGray)
                        Text("الترجمة", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        SettingSlider("حجم الترجمة", subtitleSize, 14f..38f, { subtitleSize = it }, "${subtitleSize.toInt()} sp")
                        Text(if (subtitleUri != null) "ملف ترجمة خارجي مرفق" else "يدعم اختيار SRT وVTT وASS/SSA وTTML", color = Muted, fontSize = 11.sp)
                        HorizontalDivider(color = Color.DarkGray)
                        Text("نسبة العرض", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("احتواء" to AspectRatioFrameLayout.RESIZE_MODE_FIT, "ملء" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                                "تمديد" to AspectRatioFrameLayout.RESIZE_MODE_FILL).forEach { (label, mode) ->
                                FilterChip(selected = fitMode == mode, onClick = { fitMode = mode; prefs.edit().putInt("fit_mode", mode).apply() },
                                    label = { Text(label) })
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = {
                                brightness = 0f; contrast = 0f; saturation = 0f; volume = 1f; speed = 1f; subtitleSize = 22f
                                fitMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                prefs.edit().clear().apply()
                            }) { Text("إعادة ضبط الكل") }
                            TextButton(onClick = { fullscreen = true }) { Text("مشاهدة سينمائية", color = Accent) }
                        }
                    }
                }
            }
            if (!fullscreen) Text("L7 • HDR/SDR يحتاج التحقق على الجهاز ومصدر الفيديو.", color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SettingSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>,
                          onChange: (Float) -> Unit, valueText: String) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 13.sp)
            Text(valueText, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
