package com.bridge.rapidofinbox

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bridge.rapidofinbox.ui.theme.RapidoFinboxTheme
import com.rapido.ewa.EwaFactory
import com.rapido.ewa.EwaSDK
import com.rapido.ewa.delegate.EwaDelegate
import com.rapido.ewa.presentation.App
import com.rapido.ewa.presentation.model.AuthInfo
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
private const val CLIENT_ID = "finbox"
private const val CLIENT_SERVICE = "partner-lending"
private const val CLIENT_APP_ID = "finbox-android-1"
private const val LOADER_TEXT = "Get a personal loan of up to ₹10,000 instantly"
private val SUPPORTED_DEEPLINKS = listOf("upi://")

private val LOGIN_INFO = AuthInfo.LoginInfo(
    bannerUrl = "",
    bannerWidth = 0,
    bannerHeight = 0,
    title = "",
    name = "",
    number = "",
    subTitle = "",
    ctaText = "Apply",
    ctaRetryText = "Retry",
)
private data class PermissionRationale(val title: String, val description: String, val ctaText: String)

private val PERMISSION_RATIONALE = mapOf(
    Manifest.permission.CAMERA to PermissionRationale(
        title = "Camera Access",
        description = "Allow camera access to scan documents and complete your application.",
        ctaText = "Allow",
    ),
    Manifest.permission.RECORD_AUDIO to PermissionRationale(
        title = "Microphone Access",
        description = "Allow microphone access to continue with your application.",
        ctaText = "Allow",
    ),
)

class MainActivity : ComponentActivity() {

    private val ewaDelegate: EwaDelegate by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        EwaSDK.initialize(
            ewaFactory = EwaFactory(this),
            clearPrevSession = true,
            otaDelegateImpl = ewaDelegate,
        )

        setContent {
            RapidoFinboxTheme {
                MainScreen(modifier = Modifier.fillMaxSize())
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EwaSDK.deInitialize()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val logStore: EwaTrackEventLogStore = koinInject()
    val trackEvents by logStore.events.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> locationGranted = granted }

    var urlText by remember { mutableStateOf("") }
    var loadedUrl by remember { mutableStateOf<String?>(null) }
    var showLogSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    if (loadedUrl != null) {
                        TextButton(
                            onClick = {
                                urlText = loadedUrl.orEmpty()
                                loadedUrl = null
                            },
                        ) {
                            Text("Change URL")
                        }
                    }
                },
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Rapido Finbox",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Internal · EWA bridge",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!locationGranted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Location",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Grant location so the embedded flow can use geolocation when the page asks for it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Grant location permission")
                        }
                    }
                }
            } else {
                if (loadedUrl == null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = urlText,
                                onValueChange = { urlText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("PWA URL") },
                                placeholder = { Text("https://") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                            )
                            Button(
                                onClick = { loadedUrl = urlText.trim() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                enabled = urlText.isNotBlank(),
                            ) {
                                Text("Load")
                            }
                        }
                    }
                }

                if (loadedUrl != null) {
                    LoadedPwaDebugBar(
                        url = loadedUrl!!,
                        eventCount = trackEvents.size,
                        onOpenLogs = { showLogSheet = true },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        key(loadedUrl) {
                            App(
                                authInfo = AuthInfo(
                                    pwaUrl = loadedUrl!!,
                                    supportedDeeplinks = SUPPORTED_DEEPLINKS,
                                    clientId = CLIENT_ID,
                                    clientService = CLIENT_SERVICE,
                                    clientAppId = CLIENT_APP_ID,
                                    loaderText = LOADER_TEXT,
                                    loginInfo = LOGIN_INFO,
                                    showTopBar = true,
                                    handlePermissions = true,
                                    handleFilePicker = true,
                                ),
                                closeScreen = {
                                    urlText = loadedUrl.orEmpty()
                                    loadedUrl = null
                                },
                                permissionRationaleContent = { permission, onClickPositiveCta ->
                                    val rationale = PERMISSION_RATIONALE[permission]
                                    if (rationale != null) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 20.dp),
                                        ) {
                                            Text(
                                                text = rationale.title,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = rationale.description,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Button(
                                                onClick = onClickPositiveCta,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(rationale.ctaText)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLogSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            sheetState = sheetState,
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            TrackEventLogSheetContent(
                events = trackEvents,
                onClear = {
                    logStore.clear()
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        if (!sheetState.isVisible) showLogSheet = false
                    }
                },
                onClose = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        if (!sheetState.isVisible) showLogSheet = false
                    }
                },
            )
        }
    }
}

@Composable
private fun LoadedPwaDebugBar(
    url: String,
    eventCount: Int,
    onOpenLogs: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = url,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BadgedBox(
                badge = {
                    if (eventCount > 0) {
                        Badge {
                            Text(
                                text = if (eventCount > 99) "99+" else "$eventCount",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                },
            ) {
                TextButton(
                    onClick = onOpenLogs,
                    modifier = Modifier.height(40.dp),
                ) {
                    Text(
                        text = "Debug logs",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackEventLogSheetContent(
    events: List<EwaTrackEventLogEntry>,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val timeFormat = remember {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "EWA trackEvent",
                style = MaterialTheme.typography.titleMedium,
            )
            Row {
                TextButton(
                    onClick = onClear,
                    enabled = events.isNotEmpty(),
                ) {
                    Text("Clear")
                }
                TextButton(onClick = onClose) {
                    Text("Close")
                }
            }
        }
        Text(
            text = "${events.size} event(s) · newest first",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        if (events.isEmpty()) {
            Text(
                text = "No events yet. They appear when the SDK calls your delegate’s trackEvent (e.g. permissions, analytics).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(
                    items = events.asReversed(),
                    key = { it.timestampMs.toString() + it.eventName + it.properties.hashCode() },
                ) { entry ->
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = timeFormat.format(Date(entry.timestampMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = entry.eventName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.properties.isNotEmpty()) {
                                Text(
                                    text = entry.properties.entries.joinToString("\n") { (k, v) -> "$k = $v" },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
