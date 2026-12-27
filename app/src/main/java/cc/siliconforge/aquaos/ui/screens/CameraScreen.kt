package cc.siliconforge.aquaos.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ConsoleMessage
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.graphics.Bitmap
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel
import cc.siliconforge.aquaos.BuildConfig
import java.util.Locale

private val CameraBgDark = Color(0xFF121212)
private val CameraCardDark = Color(0xFF1E1E1E)
private val CameraCyanAccent = Color(0xFF00BCD4)
private val CameraGreenSync = Color(0xFF4CAF50)

private enum class CameraSource {
    Local,
    YouTube
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: AquaViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cameraState by viewModel.cameraState.collectAsState()
    val cameraOnline by viewModel.cameraOnline.collectAsState()
    val isLocalConnected by viewModel.isConnected.collectAsState()
    val localUrl by viewModel.cameraLocalUrl.collectAsState()
    val youtubeUrl by viewModel.cameraYoutubeUrl.collectAsState()
    var showSettingsDialog by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var source by remember {
        mutableStateOf(if (isLocalConnected) CameraSource.Local else CameraSource.YouTube)
    }

    LaunchedEffect(Unit) {
        viewModel.ensureCameraMqttConnected()
        viewModel.refreshCameraUrls()
        viewModel.requestCameraSync()
    }

    LaunchedEffect(isLocalConnected, cameraOnline) {
        if (isLocalConnected) {
            source = CameraSource.Local
        } else if (cameraOnline) {
            source = CameraSource.YouTube
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Camera") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Camera settings"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(CameraBgDark)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        CameraSourceSelector(
            source = source,
            onSourceChange = { source = it }
        )

        val embedUrl = normalizeYouTubeUrl(youtubeUrl)
        val currentUrl = when (source) {
            CameraSource.Local -> localUrl.trim().takeIf(String::isNotBlank)
            CameraSource.YouTube -> embedUrl
        }
        val externalUrl = when (source) {
            CameraSource.Local -> localUrl.trim().takeIf(String::isNotBlank)
            CameraSource.YouTube -> youtubeExternalUrl(youtubeUrl)
        }

            CameraVideoBlock(
                currentUrl = currentUrl,
                externalUrl = externalUrl,
                sourceName = if (source == CameraSource.Local) "Local" else "YouTube",
                reloadKey = reloadKey
            )

        CameraOptics(
            afMode = cameraState.afMode,
            focus = cameraState.focus,
            onAfModeChange = { viewModel.sendCameraCommand("af_mode", it) },
            onAutofocus = viewModel::triggerCameraAutofocus,
            onFocusChange = { viewModel.sendCameraFloatCommandDebounced("focus", it) }
        )

        CameraStatus(
            isOnline = cameraOnline,
            width = cameraState.width,
            height = cameraState.height,
            fps = cameraState.fps,
            bitrate = cameraState.bitrate,
            actualFocus = cameraState.actualFocus,
            lux = cameraState.lux
        )

        CameraQuickControls(
            streaming = cameraState.streaming,
            overlay = cameraState.overlay,
            onStreamChange = { viewModel.sendCameraCommand("stream", it.toString()) },
            onOverlayChange = { viewModel.sendCameraCommand("overlay", it.toString()) }
        )

            CameraImageSettings(
            exposure = cameraState.exposure,
            ev = cameraState.ev,
            brightness = cameraState.brightness,
            contrast = cameraState.contrast,
            saturation = cameraState.saturation,
            sharpness = cameraState.sharpness,
            onExposureChange = { viewModel.sendCameraCommand("exposure", it) },
            onFloatChange = viewModel::sendCameraFloatCommandDebounced,
                onReset = viewModel::resetCameraImageSettings
            )
        }
    }

    if (showSettingsDialog) {
        CameraSettingsDialog(
            initialLocalUrl = localUrl,
            initialYoutubeUrl = youtubeUrl,
            onDismiss = { showSettingsDialog = false },
            onSave = { localUrlDraft, youtubeUrlDraft ->
                context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                    .edit()
                    .putString("camera_local_url", localUrlDraft.trim())
                    .putString("camera_youtube_url", youtubeUrlDraft.trim())
                    .apply()
                viewModel.refreshCameraUrls()
                reloadKey++
                showSettingsDialog = false
            }
        )
    }
}

@Composable
private fun CameraSettingsDialog(
    initialLocalUrl: String,
    initialYoutubeUrl: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var localUrlDraft by remember(initialLocalUrl) { mutableStateOf(initialLocalUrl) }
    var youtubeUrlDraft by remember(initialYoutubeUrl) { mutableStateOf(initialYoutubeUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Camera Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = localUrlDraft,
                    onValueChange = { localUrlDraft = it },
                    label = { Text("Local Stream URL (MediaMTX)") },
                    placeholder = { Text("http://192.168.x.x:8889/cam") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = youtubeUrlDraft,
                    onValueChange = { youtubeUrlDraft = it },
                    label = { Text("Remote Stream URL (YouTube)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(localUrlDraft, youtubeUrlDraft) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun CameraSourceSelector(
    source: CameraSource,
    onSourceChange: (CameraSource) -> Unit
) {
    TabRow(
        selectedTabIndex = if (source == CameraSource.Local) 0 else 1,
        containerColor = CameraCardDark,
        contentColor = CameraCyanAccent
    ) {
        Tab(
            selected = source == CameraSource.Local,
            onClick = { onSourceChange(CameraSource.Local) },
            text = { Text("Local (MediaMTX)") }
        )
        Tab(
            selected = source == CameraSource.YouTube,
            onClick = { onSourceChange(CameraSource.YouTube) },
            text = { Text("Remote (YouTube)") }
        )
    }
}

@Composable
private fun CameraVideoBlock(
    currentUrl: String?,
    externalUrl: String?,
    sourceName: String,
    reloadKey: Int
) {
    val context = LocalContext.current
    val isYouTube = sourceName == "YouTube"
    val targetUrl = currentUrl?.normalizeLocalMediaMtxUrl(isYouTube)
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val webView = webViewRef.value
    val exoPlayerRef = remember { mutableStateOf<ExoPlayer?>(null) }
    val exoPlayer = exoPlayerRef.value
    var webViewError by remember { mutableStateOf<String?>(null) }
    var webViewDiagnostic by remember { mutableStateOf<String?>(null) }
    var exoPlayerError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isYouTube, targetUrl) {
        webViewError = null
        webViewDiagnostic = null
        exoPlayerError = null
    }

    CameraCard {
        if (targetUrl == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Stream URL is not set.",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Configure it in Camera Settings.",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            }
        } else {
            val requestedUrl = checkNotNull(targetUrl)
            if (requestedUrl.startsWith("rtsp://", ignoreCase = true)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { androidContext ->
                        PlayerView(androidContext).apply {
                            useController = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                            val player = createRtspPlayer(
                                androidContext,
                                requestedUrl,
                                onError = { error -> exoPlayerError = error },
                                onReady = { exoPlayerError = null }
                            )
                            exoPlayerRef.value = player
                            tag = requestedUrl
                            this.player = player
                        }
                    },
                    update = { playerView ->
                        if (playerView.tag != requestedUrl) {
                            exoPlayerRef.value?.release()
                            val player = createRtspPlayer(
                                playerView.context,
                                requestedUrl,
                                onError = { error -> exoPlayerError = error },
                                onReady = { exoPlayerError = null }
                            )
                            exoPlayerRef.value = player
                            playerView.tag = requestedUrl
                            playerView.player = player
                            exoPlayerError = null
                        }
                    }
                )
            }
            } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { androidContext ->
                        WebView(androidContext).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            settings.userAgentString =
                                settings.userAgentString.replace("; wv", "")
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    webViewError = null
                                    webViewDiagnostic = null
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    webViewError = null
                                    webViewDiagnostic = null
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail
                                ): Boolean {
                                    webViewError =
                                        "WebView render process gone (crash=${detail.didCrash()})"
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError
                                ) {
                                    if (!request.isForMainFrame) return
                                    webViewDiagnostic =
                                        "WebView error ${error.errorCode}: ${error.description} " +
                                            "(${request.url})"
                                }

                                override fun onReceivedHttpError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    errorResponse: android.webkit.WebResourceResponse
                                ) {
                                    if (!request.isForMainFrame) return
                                    webViewDiagnostic =
                                        "HTTP error ${errorResponse.statusCode}: " +
                                            "${errorResponse.reasonPhrase} (${request.url})"
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun getDefaultVideoPoster(): Bitmap {
                                    return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                                }

                                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                                    Log.d(
                                        "CameraWebView",
                                        "${consoleMessage.messageLevel()} ${consoleMessage.message()} " +
                                            "(${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                                    )
                                    return true
                                }

                                override fun onPermissionRequest(request: PermissionRequest) {
                                    val allowedOrigin = Uri.parse(requestedUrl).host
                                    if (request.origin.host == allowedOrigin) {
                                        request.grant(request.resources)
                                    } else {
                                        request.deny()
                                    }
                                }
                            }
                            webViewRef.value = this
                            tag = requestedUrl
                            loadCameraUrl(
                                webView = this,
                                url = requestedUrl,
                                isYouTube = isYouTube,
                                packageName = context.packageName
                            )
                        }
                    },
                    update = { webViewInstance ->
                        if (webViewInstance.tag != requestedUrl) {
                            webViewInstance.tag = requestedUrl
                            webViewError = null
                            webViewDiagnostic = null
                            loadCameraUrl(
                                webView = webViewInstance,
                                url = requestedUrl,
                                isYouTube = isYouTube,
                                packageName = context.packageName
                            )
                        }
                    }
                )

            }
        }
        }

        (exoPlayerError ?: webViewError ?: webViewDiagnostic)?.let { status ->
            Text(
                text = status,
                color = if (webViewError != null) Color(0xFFFF5252) else Color.LightGray,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { webView?.reload() },
                enabled = webView != null && targetUrl != null,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = CameraCyanAccent)
            ) {
                Text("Refresh", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    externalUrl?.let { openExternalUrl(context, it) }
                },
                enabled = externalUrl != null,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = CameraCyanAccent)
            ) {
                Text("Open", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView?.stopLoading()
            webView?.loadUrl("about:blank")
            webView?.onPause()
            webView?.destroy()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer?.release()
        }
    }

    LaunchedEffect(reloadKey) {
        if (reloadKey > 0) {
            webViewError = null
            webViewDiagnostic = null
            exoPlayerError = null
            webView?.reload()
        }
    }
}

@Composable
private fun CameraStatus(
    isOnline: Boolean,
    width: Int,
    height: Int,
    fps: Int,
    bitrate: Int,
    actualFocus: Float?,
    lux: Float?
) {
    CameraCard {
        Text(
            if (isOnline) "Online" else "Offline",
            color = if (isOnline) CameraGreenSync else Color(0xFFF44336),
            fontWeight = FontWeight.Bold
        )
        val details = mutableListOf<String>()
        if (width > 0 && height > 0) details += "${width}x${height}"
        if (fps > 0) details += "$fps fps"
        if (bitrate > 0) details += formatBitrate(bitrate)
        actualFocus?.let {
            details += "AF: ${String.format(Locale.US, "%.2f", it)}"
        }
        lux?.let {
            details += "Lux: ${String.format(Locale.US, "%.1f", it)}"
        }
        if (details.isNotEmpty()) {
            Text(
                details.joinToString(" • "),
                color = Color.LightGray,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun CameraQuickControls(
    streaming: Boolean,
    overlay: Boolean,
    onStreamChange: (Boolean) -> Unit,
    onOverlayChange: (Boolean) -> Unit
) {
    CameraCard {
        Text("Quick Controls", color = Color.White, fontWeight = FontWeight.SemiBold)
        CameraSwitchRow("Stream", streaming, onStreamChange)
        CameraSwitchRow("Telemetry Overlay", overlay, onOverlayChange)
    }
}

@Composable
private fun CameraSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.LightGray)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CameraOptics(
    afMode: String,
    focus: Float,
    onAfModeChange: (String) -> Unit,
    onAutofocus: () -> Unit,
    onFocusChange: (Float) -> Unit
) {
    CameraCard {
        Text("Optics", color = Color.White, fontWeight = FontWeight.SemiBold)
        CameraSegmentedButtons(
            options = listOf("Manual", "Auto", "Continuous"),
            selected = afMode.replaceFirstChar(Char::uppercase),
            onSelected = { onAfModeChange(it.lowercase()) }
        )
        if (afMode == "auto") {
            Button(
                onClick = onAutofocus,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CameraCyanAccent)
            ) {
                Text("Trigger AF", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
        CameraStepperControl(
            label = "Focus",
            value = focus,
            min = 0f,
            max = 32f,
            step = 1f,
            decimals = 1,
            enabled = afMode == "manual",
            onValueCommit = onFocusChange
        )
    }
}

@Composable
private fun CameraImageSettings(
    exposure: String,
    ev: Float,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    sharpness: Float,
    onExposureChange: (String) -> Unit,
    onFloatChange: (String, Float) -> Unit,
    onReset: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    CameraCard {
        Button(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CameraCardDark)
        ) {
            Text(
                if (expanded) "Image ▲" else "Image ▼",
                color = CameraCyanAccent,
                fontWeight = FontWeight.Bold
            )
        }
        if (expanded) {
            Text("Exposure", color = Color.LightGray, fontSize = 13.sp)
            CameraSegmentedButtons(
                options = listOf("Normal", "Short", "Long", "Custom"),
                selected = exposure.replaceFirstChar(Char::uppercase),
                onSelected = { onExposureChange(it.lowercase()) }
            )
            CameraStepperControl(
                label = "EV",
                value = ev,
                min = -8f,
                max = 8f,
                step = 0.5f,
                decimals = 1,
                enabled = true,
                onValueCommit = { onFloatChange("ev", it) }
            )
            CameraStepperControl(
                label = "Brightness",
                value = brightness,
                min = -1f,
                max = 1f,
                step = 0.1f,
                decimals = 2,
                enabled = true,
                onValueCommit = { onFloatChange("brightness", it) }
            )
            CameraStepperControl(
                label = "Contrast",
                value = contrast,
                min = 0f,
                max = 16f,
                step = 0.2f,
                decimals = 1,
                enabled = true,
                onValueCommit = { onFloatChange("contrast", it) }
            )
            CameraStepperControl(
                label = "Saturation",
                value = saturation,
                min = 0f,
                max = 16f,
                step = 0.2f,
                decimals = 1,
                enabled = true,
                onValueCommit = { onFloatChange("saturation", it) }
            )
            CameraStepperControl(
                label = "Sharpness",
                value = sharpness,
                min = 0f,
                max = 16f,
                step = 0.2f,
                decimals = 1,
                enabled = true,
                onValueCommit = { onFloatChange("sharpness", it) }
            )
            Button(
                onClick = onReset,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CameraCyanAccent)
            ) {
                Text("Reset Defaults", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CameraSegmentedButtons(
    options: List<String>,
    selected: String,
    onSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val isSelected = selected == option
            Button(
                onClick = { onSelected(option) },
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSelected) CameraCyanAccent else CameraCardDark,
                    contentColor = if (isSelected) Color.Black else Color.White
                )
            ) {
                Text(
                    option,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun CameraStepperControl(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    decimals: Int,
    enabled: Boolean,
    onValueCommit: (Float) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var draftValue by remember { mutableStateOf(value) }
    var textValue by remember { mutableStateOf(formatCameraValue(value, decimals)) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (!isFocused) {
            draftValue = value
            textValue = formatCameraValue(value, decimals)
        }
    }

    fun commitValue(nextValue: Float) {
        val rounded = roundCameraValue(nextValue, decimals).coerceIn(min, max)
        draftValue = rounded
        textValue = formatCameraValue(rounded, decimals)
        onValueCommit(rounded)
    }

    fun commitText() {
        val parsed = textValue.replace(',', '.').toFloatOrNull()
        if (parsed == null) {
            textValue = formatCameraValue(draftValue, decimals)
        } else {
            commitValue(parsed)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            color = Color.LightGray,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        FilledIconButton(
            onClick = { commitValue(draftValue - step) },
            enabled = enabled && draftValue > min,
            modifier = Modifier.width(44.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = CameraCyanAccent,
                contentColor = Color.Black
            )
        ) {
            Text(
                "−",
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
        OutlinedTextField(
            value = textValue,
            onValueChange = { textValue = it.replace(',', '.') },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    commitText()
                    focusManager.clearFocus()
                }
            ),
            modifier = Modifier
                .width(82.dp)
                .onFocusChanged { focusState ->
                    if (isFocused && !focusState.isFocused) commitText()
                    isFocused = focusState.isFocused
                },
            singleLine = true
        )
        FilledIconButton(
            onClick = { commitValue(draftValue + step) },
            enabled = enabled && draftValue < max,
            modifier = Modifier.width(44.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = CameraCyanAccent,
                contentColor = Color.Black
            )
        ) {
            Text(
                "+",
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}

private fun roundCameraValue(value: Float, decimals: Int): Float =
    String.format(Locale.US, "%.${decimals}f", value).toFloat()

private fun formatCameraValue(value: Float, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)

@Composable
private fun CameraCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CameraCardDark),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

private fun normalizeYouTubeUrl(raw: String): String? {
    val videoId = youtubeVideoId(raw) ?: return null
    return "https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&origin=https://www.youtube.com"
}

private fun loadCameraUrl(
    webView: WebView,
    url: String,
    isYouTube: Boolean,
    packageName: String
) {
    if (isYouTube) {
        val videoId = youtubeVideoId(url) ?: return
        val html = """
            <!doctype html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <style>
                    html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}
                    iframe{position:fixed;inset:0;width:100%;height:100%;border:0;}
                </style>
            </head>
            <body>
                <iframe
                    src="https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&rel=0&enablejsapi=1"
                    allow="autoplay; encrypted-media; picture-in-picture; fullscreen; accelerometer; gyroscope"
                    allowfullscreen
                    referrerpolicy="strict-origin-when-cross-origin">
                </iframe>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(
            "https://$packageName",
            html,
            "text/html",
            "utf-8",
            null
        )
    } else {
        webView.loadUrl(url)
    }
}

private fun createRtspPlayer(
    context: Context,
    url: String,
    onError: (String) -> Unit,
    onReady: () -> Unit
): ExoPlayer {
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            500,
            1_500,
            250,
            500
        )
        .build()
    val player = ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .build()
    player.addListener(object : Player.Listener {
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            onError("RTSP playback error ${error.errorCode}: ${error.message.orEmpty()}")
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) onReady()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) onReady()
        }
    })
    val mediaSource = RtspMediaSource.Factory()
        .setForceUseRtpTcp(true)
        .createMediaSource(MediaItem.fromUri(url))
    player.setMediaSource(mediaSource)
    player.playWhenReady = true
    player.prepare()
    return player
}

private fun String.normalizeLocalMediaMtxUrl(isYouTube: Boolean): String {
    val value = trim()
    if (
        isYouTube ||
        value.isBlank() ||
        value.startsWith("rtsp://", ignoreCase = true) ||
        value.endsWith("/")
    ) {
        return value
    }
    return "$value/"
}

private fun youtubeExternalUrl(raw: String): String? {
    val videoId = youtubeVideoId(raw) ?: return null
    return "https://www.youtube.com/watch?v=$videoId"
}

private fun youtubeVideoId(raw: String): String? {
    val value = raw.trim()
    if (value.isBlank()) return null
    if (value.matches(Regex("[A-Za-z0-9_-]{11}"))) return value

    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
    val host = uri.host?.lowercase().orEmpty()
    val id = when {
        host == "youtu.be" -> uri.pathSegments.firstOrNull()
        host.contains("youtube.com") -> when (uri.pathSegments.firstOrNull()) {
            "watch" -> uri.getQueryParameter("v")
            "live", "embed", "shorts" -> uri.pathSegments.getOrNull(1)
            else -> null
        }
        else -> null
    }
    return id?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
}

private fun formatBitrate(bitrate: Int): String {
    return if (bitrate >= 1_000_000) {
        "${String.format(Locale.US, "%.1f", bitrate / 1_000_000f)} Mbps"
    } else {
        "${bitrate / 1_000} kbps"
    }
}

private fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
    }
}
