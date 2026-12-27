package cc.siliconforge.aquaos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cc.siliconforge.aquaos.data.network.AquaApiService
import cc.siliconforge.aquaos.data.network.HostSelectionInterceptor
import cc.siliconforge.aquaos.data.network.MqttAquaApiService
import cc.siliconforge.aquaos.data.network.MqttSettings
import cc.siliconforge.aquaos.data.network.MqttTransport
import cc.siliconforge.aquaos.ui.screens.DoserScreen
import cc.siliconforge.aquaos.ui.screens.CameraScreen
import cc.siliconforge.aquaos.ui.screens.FeederScreen
import cc.siliconforge.aquaos.ui.screens.MainDashboardScreen
import cc.siliconforge.aquaos.ui.screens.ScheduleScreen
import cc.siliconforge.aquaos.ui.screens.SystemSettingsSection
import cc.siliconforge.aquaos.ui.screens.SystemScreen
import cc.siliconforge.aquaos.ui.viewmodel.AquaViewModel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private val hostInterceptor = HostSelectionInterceptor()
    private val fallbackHostUrl = "http://192.168.4.1/"
    private val mdnsHostUrl = "http://aquaos.local/"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var showAccessPointButton by mutableStateOf(false)
    private var isDemoMode by mutableStateOf(false)
    private var hasResolvedMdns = false
    private var wifiNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private lateinit var mqttTransport: MqttTransport
    private var mqttDeviceOnline = false
    private var hasMdnsTimedOut = false
    private lateinit var nsdManager: NsdManager
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val showFallbackButtonRunnable = Runnable {
        if (!hasResolvedMdns) {
            hasMdnsTimedOut = true
            refreshAccessPointFallback()
        }
    }
    private val showAccessPointAfterMqttRunnable = Runnable {
        if (hasMdnsTimedOut && !hasResolvedMdns && !mqttDeviceOnline) {
            showAccessPointButton = true
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isDemoMode = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .getBoolean("demo_mode", false)
        mqttTransport = MqttTransport(this)
        if (!isDemoMode) mqttTransport.start()

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(hostInterceptor)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()

        val localApi = Retrofit.Builder()
            .baseUrl(fallbackHostUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AquaApiService::class.java)
        val api = MqttAquaApiService(
            local = localApi,
            transport = mqttTransport,
            shouldUseMqtt = {
                !hasResolvedMdns && hostInterceptor.currentHostUrl != fallbackHostUrl
            },
            isDemoMode = { isDemoMode }
        )

        if (!isDemoMode) startAquariumDiscovery()

        setContent {
            val viewModel = remember {
                AquaViewModel(api, mqttTransport, applicationContext)
            }
            val mqttBrokerConnected by mqttTransport.brokerConnected.collectAsState()
            val mqttDeviceOnlineState by mqttTransport.deviceOnline.collectAsState()
            val mqttDeviceId by mqttTransport.activeDeviceId.collectAsState()
            var currentTab by remember { mutableIntStateOf(0) }
            var isCameraScreen by remember { mutableStateOf(false) }
            var systemSection by remember { mutableStateOf(SystemSettingsSection.System) }
            var areDaySlidersLocked by remember { mutableStateOf(true) }
            var areMoonSlidersLocked by remember { mutableStateOf(true) }
            val snackbarHostState = remember { SnackbarHostState() }
            BackHandler(enabled = currentTab != 0 || isCameraScreen) {
                if (isCameraScreen) {
                    isCameraScreen = false
                } else {
                    currentTab = 0
                }
            }
            val accessPointPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    connectToAccessPoint()
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Wi-Fi permission is required to connect to AquaOS.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            LaunchedEffect(currentTab, systemSection) {
                if (currentTab != 4 || systemSection != SystemSettingsSection.Lighting) {
                    areDaySlidersLocked = true
                    areMoonSlidersLocked = true
                }
            }

            LaunchedEffect(mqttDeviceOnlineState) {
                mqttDeviceOnline = mqttDeviceOnlineState
                if (mqttDeviceOnlineState) {
                    showAccessPointButton = false
                    mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
                } else if (hasMdnsTimedOut && !hasResolvedMdns) {
                    refreshAccessPointFallback()
                }
            }

            LaunchedEffect(Unit) {
                viewModel.toastMessage.collect { msg ->
                    launch {
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                Scaffold(
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            val isError = data.visuals.message.startsWith("Failed", ignoreCase = true) ||
                                data.visuals.message.contains("error", ignoreCase = true)
                            Snackbar(
                                snackbarData = data,
                                containerColor = if (isError) Color(0xFF616161) else Color(0xFF2E7D32),
                                contentColor = if (isError) Color(0xFFFF5252) else Color.White
                            )
                        }
                    },
                    bottomBar = {
                        if (!isCameraScreen) NavigationBar(containerColor = Color(0xFF1E1E1E)) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
                                icon = { Text("📊") },
                                label = { Text("Home") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1 },
                                icon = { Text("🧪") },
                                label = { Text("Doser") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Text("🕒") },
                                label = { Text("Socket") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 3,
                                onClick = { currentTab = 3 },
                                icon = { Text("🐟") },
                                label = { Text("Feeding") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 4,
                                onClick = {
                                    currentTab = 4
                                    systemSection = SystemSettingsSection.System
                                },
                                icon = { Text("⚙️") },
                                label = { Text("System") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                        if (isDemoMode) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF5D4037)
                            ) {
                                Text(
                                    "DEMO MODE • Sample data only; no device commands are sent",
                                    color = Color.White,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (isCameraScreen) {
                                CameraScreen(
                                    viewModel = viewModel,
                                    onBack = { isCameraScreen = false }
                                )
                            } else when (currentTab) {
                                0 -> MainDashboardScreen(
                                    viewModel = viewModel,
                                    showAccessPointButton = showAccessPointButton,
                                    isDemoMode = isDemoMode,
                                    onConnectToAccessPoint = {
                                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Direct Wi-Fi connection requires Android 10 or later.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                Manifest.permission.NEARBY_WIFI_DEVICES
                                            } else {
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            }
                                            if (ContextCompat.checkSelfPermission(
                                                    this@MainActivity,
                                                    permission
                                                ) == PackageManager.PERMISSION_GRANTED
                                            ) {
                                                connectToAccessPoint()
                                            } else {
                                                accessPointPermissionLauncher.launch(permission)
                                            }
                                        }
                                    },
                                    onOpenCamera = { isCameraScreen = true },
                                    onOpenSocketSettings = { currentTab = 2 },
                                    onOpenSettings = { section ->
                                        systemSection = section
                                        currentTab = 4
                                    }
                                )
                                1 -> DoserScreen(viewModel = viewModel)
                                2 -> ScheduleScreen(viewModel = viewModel)
                                3 -> FeederScreen(viewModel = viewModel)
                                4 -> SystemScreen(
                                    viewModel = viewModel,
                                    section = systemSection,
                                    areDaySlidersLocked = areDaySlidersLocked,
                                    areMoonSlidersLocked = areMoonSlidersLocked,
                                    onToggleDaySlidersLock = {
                                        areDaySlidersLocked = !areDaySlidersLocked
                                    },
                                    onToggleMoonSlidersLock = {
                                        areMoonSlidersLocked = !areMoonSlidersLocked
                                    },
                                    onSectionChange = { systemSection = it },
                                    firmwareBaseUrl = hostInterceptor.currentHostUrl,
                                    onNetworkSettingsSaved = {
                                        if (!isDemoMode) returnToMdnsNetwork()
                                    },
                                    mqttSettings = mqttTransport.currentSettings(),
                                    mqttBrokerConnected = mqttBrokerConnected,
                                    mqttDeviceOnline = mqttDeviceOnlineState,
                                    mqttDeviceId = mqttDeviceId,
                                    onSaveMqttSettings = { settings ->
                                        if (!isDemoMode) {
                                            mqttTransport.saveSettings(settings)
                                            refreshAccessPointFallback()
                                            viewModel.saveMqttSettings(
                                                enabled = settings.enabled,
                                                host = settings.host,
                                                port = settings.port,
                                                username = settings.username,
                                                password = settings.password,
                                                useTls = settings.useTls,
                                                caCertificate = settings.caCertificate
                                            )
                                        }
                                    },
                                    isDemoMode = isDemoMode,
                                    onDemoModeChange = ::changeDemoMode
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startAquariumDiscovery() {
        stopAquariumDiscovery()
        nsdManager = getSystemService(Context.NSD_SERVICE) as NsdManager

        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceName.contains("aquaos", ignoreCase = true)) {
                    nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                            val host = resolvedInfo.host?.hostAddress
                            val port = resolvedInfo.port
                            if (!isDemoMode && host != null) {
                                runOnUiThread {
                                    if (isDemoMode) return@runOnUiThread
                                    hasResolvedMdns = true
                                    hasMdnsTimedOut = false
                                    mainHandler.removeCallbacks(showFallbackButtonRunnable)
                                    mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
                                    showAccessPointButton = false
                                    hostInterceptor.currentHostUrl = "http://$host:$port/"
                                }
                            }
                        }
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    })
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                runOnUiThread {
                    hasResolvedMdns = false
                    hasMdnsTimedOut = false
                    showAccessPointButton = false
                    mainHandler.removeCallbacks(showFallbackButtonRunnable)
                    mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
                    if (!isDemoMode) mainHandler.postDelayed(showFallbackButtonRunnable, 10_000L)
                }
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }
        }

        runCatching {
            nsdManager.discoverServices("_http._tcp.", NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }
        mainHandler.postDelayed(showFallbackButtonRunnable, 10_000L)
    }

    private fun stopAquariumDiscovery() {
        mainHandler.removeCallbacks(showFallbackButtonRunnable)
        mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
        discoveryListener?.let { listener ->
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    private fun changeDemoMode(enabled: Boolean) {
        if (isDemoMode == enabled) return
        isDemoMode = enabled
        getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("demo_mode", enabled)
            .apply()

        if (enabled) {
            mqttTransport.stop()
            stopAquariumDiscovery()
            returnToMdnsNetwork()
            showAccessPointButton = false
        } else {
            mqttTransport.start()
            startAquariumDiscovery()
        }
    }

    private fun connectToAccessPoint() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || wifiNetworkCallback != null) return

        val connectivityManager = getSystemService(ConnectivityManager::class.java)
        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid("AquaOS")
            .setWpa2Passphrase("siliconforge.cc")
            .build()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (wifiNetworkCallback !== this) return
                if (!connectivityManager.bindProcessToNetwork(network)) {
                    runOnUiThread {
                        wifiNetworkCallback?.let { activeCallback ->
                            runCatching { connectivityManager.unregisterNetworkCallback(activeCallback) }
                        }
                        wifiNetworkCallback = null
                        Toast.makeText(
                            this@MainActivity,
                            "Could not route AquaOS traffic over Wi-Fi.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return
                }

                hostInterceptor.currentHostUrl = fallbackHostUrl
                runOnUiThread {
                    showAccessPointButton = false
                    Toast.makeText(
                        this@MainActivity,
                        "Connected to AquaOS access point.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onUnavailable() {
                if (wifiNetworkCallback !== this) return
                runOnUiThread {
                    wifiNetworkCallback = null
                    Toast.makeText(
                        this@MainActivity,
                        "Aquarium not found. Check the power.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            override fun onLost(network: Network) {
                if (wifiNetworkCallback !== this) return
                wifiNetworkCallback = null
                connectivityManager.bindProcessToNetwork(null)
                runCatching { connectivityManager.unregisterNetworkCallback(this) }
                hostInterceptor.currentHostUrl = mdnsHostUrl
                runOnUiThread {
                    hasResolvedMdns = false
                    hasMdnsTimedOut = false
                    showAccessPointButton = false
                    mainHandler.removeCallbacks(showFallbackButtonRunnable)
                    mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
                    if (!isDemoMode) mainHandler.postDelayed(showFallbackButtonRunnable, 10_000L)
                    Toast.makeText(
                        this@MainActivity,
                        "AquaOS access point disconnected. Searching for the device on Wi-Fi.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        wifiNetworkCallback = callback
        try {
            connectivityManager.requestNetwork(request, callback)
        } catch (error: SecurityException) {
            wifiNetworkCallback = null
            Toast.makeText(
                this,
                "Wi-Fi permission is required to connect to AquaOS.",
                Toast.LENGTH_LONG
            ).show()
        } catch (error: RuntimeException) {
            wifiNetworkCallback = null
            Toast.makeText(
                this,
                "Could not start the AquaOS Wi-Fi connection request.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun returnToMdnsNetwork() {
        wifiNetworkCallback?.let { callback ->
            wifiNetworkCallback = null
            val connectivityManager = getSystemService(ConnectivityManager::class.java)
            connectivityManager.bindProcessToNetwork(null)
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }

        hostInterceptor.currentHostUrl = mdnsHostUrl
        hasResolvedMdns = false
        hasMdnsTimedOut = false
        showAccessPointButton = false
        mainHandler.removeCallbacks(showFallbackButtonRunnable)
        mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
        if (!isDemoMode) mainHandler.postDelayed(showFallbackButtonRunnable, 10_000L)
    }

    private fun refreshAccessPointFallback() {
        if (hasResolvedMdns || !hasMdnsTimedOut) return
        mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
        if (mqttTransport.currentSettings().enabled) {
            showAccessPointButton = false
            if (!mqttDeviceOnline) {
                mainHandler.postDelayed(showAccessPointAfterMqttRunnable, 10_000L)
            }
        } else {
            showAccessPointButton = true
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mqttTransport.close()
        mainHandler.removeCallbacks(showFallbackButtonRunnable)
        mainHandler.removeCallbacks(showAccessPointAfterMqttRunnable)
        discoveryListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
        wifiNetworkCallback?.let { callback ->
            val connectivityManager = getSystemService(ConnectivityManager::class.java)
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
            connectivityManager.bindProcessToNetwork(null)
        }
        wifiNetworkCallback = null
    }
}