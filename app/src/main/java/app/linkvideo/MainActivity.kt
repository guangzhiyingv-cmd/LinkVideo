package app.linkvideo

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var sharedText by mutableStateOf<String?>(null)
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receiveShare(intent)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) {
                DownloadScreen(
                    sharedText = sharedText,
                    onShareConsumed = { sharedText = null },
                    paste = {
                        val clipboard = getSystemService(ClipboardManager::class.java)
                        clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                    },
                    start = { link, quality ->
                        DownloadService.start(this, link, quality)
                        requestProgressNotifications()
                    },
                    cancel = { DownloadService.cancel(this) },
                    open = { video ->
                        startActivity(
                            Intent(Intent.ACTION_VIEW).setDataAndType(video.uri, video.mimeType)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShare(intent)
    }

    private fun receiveShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        sharedText = (intent.getCharSequenceExtra(Intent.EXTRA_TEXT) ?: intent.clipData?.getItemAt(0)?.text)
            ?.take(LinkInput.MAX_TEXT)?.toString()
    }

    private fun requestProgressNotifications() {
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        val settings = getPreferences(MODE_PRIVATE)
        if (!settings.getBoolean("asked_notifications", false)) {
            settings.edit().putBoolean("asked_notifications", true).apply()
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private val Light = lightColorScheme(
    primary = Color(0xFF1A5BC7), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF), onPrimaryContainer = Color(0xFF123D82),
    background = Color(0xFFF7F9FC), onBackground = Color(0xFF191C20),
    surface = Color.White, onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE7EBF2), onSurfaceVariant = Color(0xFF454B55),
    outline = Color(0xFF757B86), secondaryContainer = Color(0xFFE3EDFF), onSecondaryContainer = Color(0xFF19407B)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9C7FF), onPrimary = Color(0xFF002E6D),
    primaryContainer = Color(0xFF14468F), onPrimaryContainer = Color(0xFFDCE8FF),
    background = Color(0xFF14171B), onBackground = Color(0xFFE3E7ED),
    surface = Color(0xFF1D2127), onSurface = Color(0xFFE3E7ED),
    surfaceVariant = Color(0xFF303640), onSurfaceVariant = Color(0xFFC1C8D3),
    outline = Color(0xFF9199A5), secondaryContainer = Color(0xFF273D61), onSecondaryContainer = Color(0xFFDCE8FF)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadScreen(
    sharedText: String?,
    onShareConsumed: () -> Unit,
    paste: () -> String?,
    start: (VideoLink, Quality) -> Unit,
    cancel: () -> Unit,
    open: (SavedVideo) -> Unit
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val owner = LocalLifecycleOwner.current
    val state by DownloadService.state.collectAsStateWithLifecycle()
    val busy = state is DownloadState.Working
    val lastSaved = (state as? DownloadState.Done)?.video?.uri
    var text by rememberSaveable { mutableStateOf("") }
    var quality by rememberSaveable { mutableStateOf(Quality.BALANCED) }
    var inputError by rememberSaveable { mutableStateOf<Int?>(null) }
    var openError by rememberSaveable { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<SavedVideo>>(emptyList()) }
    var historyError by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val library = remember(context) { MediaLibrary(context) }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(lastSaved, refresh) {
        try {
            history = withContext(Dispatchers.IO) { library.recent() }
            historyError = false
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            historyError = true
        }
    }
    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            text = LinkInput.parse(sharedText)?.url ?: sharedText
            inputError = null
            onShareConsumed()
        }
    }

    val submit: () -> Unit = {
        if (!busy) {
            val link = LinkInput.parse(text)
            if (link == null) {
                inputError = R.string.link_invalid
            } else {
                focus.clearFocus()
                text = link.url
                inputError = null
                runCatching { start(link, quality) }.onFailure { inputError = R.string.start_error }
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 28.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.ArrowDownward, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        stringResource(R.string.headline), style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.intro), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(18.dp))
                }

                item {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it.take(LinkInput.MAX_TEXT); inputError = null },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.link_label)) },
                                minLines = 1,
                                maxLines = 3,
                                isError = inputError != null,
                                supportingText = inputError?.let { message -> { Text(stringResource(message)) } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { submit() }),
                                trailingIcon = if (text.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { text = ""; inputError = null }) {
                                            Icon(Icons.Outlined.Close, stringResource(R.string.clear))
                                        }
                                    }
                                } else null
                            )
                            Text(
                                stringResource(R.string.platforms), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(stringResource(R.string.quality), style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Quality.entries.forEach { option ->
                                    FilterChip(
                                        selected = quality == option,
                                        onClick = { quality = option },
                                        label = { Text(stringResource(option.label)) }
                                    )
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                TextButton(onClick = {
                                    val value = paste()?.take(LinkInput.MAX_TEXT)
                                    if (value.isNullOrBlank()) {
                                        inputError = R.string.clipboard_empty
                                    } else {
                                        text = LinkInput.parse(value)?.url ?: value
                                        inputError = null
                                    }
                                }) {
                                    Icon(Icons.Outlined.ContentPaste, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.paste))
                                }
                                Button(onClick = submit, enabled = !busy && text.isNotBlank()) {
                                    Icon(Icons.Outlined.ArrowDownward, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.download))
                                }
                            }
                        }
                    }
                    DownloadStatus(state, cancel)
                    Spacer(Modifier.height(24.dp))
                    Text(stringResource(R.string.history), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.destination), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    if (historyError || openError) {
                        Text(
                            stringResource(if (openError) R.string.open_error else R.string.history_error),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium
                        )
                    } else if (history.isEmpty()) {
                        Text(
                            stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(history, key = { it.uri.toString() }) { video ->
                    Surface(
                        onClick = { openError = runCatching { open(video) }.isFailure },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        ListItem(
                            headlineContent = { Text(video.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(Formatter.formatFileSize(context, video.bytes)) },
                            leadingContent = { Icon(Icons.Outlined.PlayCircle, null, tint = MaterialTheme.colorScheme.primary) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                }
                item {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        stringResource(R.string.permission_note), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadStatus(state: DownloadState, cancel: () -> Unit) {
    if (state is DownloadState.Idle) return
    val context = LocalContext.current
    val error = state is DownloadState.Message && state.error
    val color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(20.dp), color = color, contentColor = contentColor
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val message = when (state) {
                is DownloadState.Working -> "${state.platform.label} · ${state.description(context)}"
                is DownloadState.Done -> stringResource(R.string.saved, state.video.name)
                is DownloadState.Message -> stringResource(state.text)
                DownloadState.Idle -> ""
            }
            val announce = state !is DownloadState.Working || state.percent == null
            Text(
                message, style = MaterialTheme.typography.bodyMedium,
                modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
            )
            if (state is DownloadState.Working) {
                val percent = state.percent
                if (percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                if (state.phase == Phase.PREPARING || state.phase == Phase.DOWNLOADING) {
                    TextButton(onClick = cancel, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        }
    }
}
