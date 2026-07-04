package com.example.valtrack

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.valtrack.model.TrackedValue
import com.example.valtrack.model.TransactionLog
import com.example.valtrack.repository.ValtrackRepository
import com.example.valtrack.ui.theme.ValtrackTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.NumberFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private lateinit var repository: ValtrackRepository
    private val widgetTapId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = ValtrackRepository.getInstance(applicationContext)

        val targetId = intent?.getStringExtra("extra_value_id")
        if (targetId != null) {
            widgetTapId.value = targetId
            intent?.removeExtra("extra_value_id")
        }

        setContent {
            ValtrackTheme {
                val context = LocalContext.current
                var isNotificationEnabled by remember { mutableStateOf(isNotificationServiceEnabled(context)) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isNotificationEnabled = isNotificationServiceEnabled(context)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val widgetTapVal by widgetTapId

                ValtrackApp(
                    repository = repository,
                    isNotificationEnabled = isNotificationEnabled,
                    widgetTapId = widgetTapVal,
                    onWidgetTapProcessed = { widgetTapId.value = null },
                    onRequestPermission = {
                        context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val targetId = intent.getStringExtra("extra_value_id")
        if (targetId != null) {
            widgetTapId.value = targetId
            intent.removeExtra("extra_value_id")
        }
    }

    private fun isNotificationServiceEnabled(context: Context): Boolean {
        val pkgName = context.packageName
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        if (!flat.isNullOrEmpty()) {
            val names = flat.split(":")
            for (name in names) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && pkgName == cn.packageName) {
                    return true
                }
            }
        }
        return false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValtrackApp(
    repository: ValtrackRepository,
    isNotificationEnabled: Boolean,
    widgetTapId: String?,
    onWidgetTapProcessed: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val trackedValues by repository.trackedValues.collectAsState()
    val transactionLogs by repository.transactionLogs.collectAsState()

    var showAddScreen by remember { mutableStateOf(false) }
    var showSimulateDialog by remember { mutableStateOf(false) }

    var expandedValueId by remember { mutableStateOf<String?>(null) }
    var titleClickCount by remember { mutableStateOf(0) }
    var lastClickTime by remember { mutableStateOf(0L) }

    var updateValueTarget by remember { mutableStateOf<TrackedValue?>(null) }
    var settingsValueTarget by remember { mutableStateOf<TrackedValue?>(null) }
    var resetConfirmTarget by remember { mutableStateOf<TrackedValue?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<TrackedValue?>(null) }
    var deleteLogConfirmTarget by remember { mutableStateOf<TransactionLog?>(null) }

    val listState = rememberLazyListState()

    // Handle scroll/expansion intent from widget tap via passed state
    LaunchedEffect(widgetTapId, trackedValues) {
        if (widgetTapId != null && trackedValues.isNotEmpty()) {
            val index = trackedValues.indexOfFirst { it.id == widgetTapId }
            if (index != -1) {
                expandedValueId = widgetTapId
                listState.animateScrollToItem(index)
            }
            onWidgetTapProcessed()
        }
    }

    // Screen State Routing
    if (showAddScreen) {
        AddOrEditTrackedValueScreen(
            repository = repository,
            onDismiss = { showAddScreen = false },
            onSave = { name, targetPackage, targetAppName, initialValue, keywords, customRegex, currencySymbol ->
                repository.addTrackedValue(name, targetPackage, targetAppName, initialValue, keywords, customRegex, currencySymbol)
                showAddScreen = false
            }
        )
    } else if (settingsValueTarget != null) {
        val value = settingsValueTarget!!
        AddOrEditTrackedValueScreen(
            repository = repository,
            editingValue = value,
            onDismiss = { settingsValueTarget = null },
            onSave = { name, targetPackage, targetAppName, currentValue, keywords, customRegex, currencySymbol ->
                val updated = value.copy(
                    name = name,
                    currentValue = currentValue,
                    targetPackageName = targetPackage,
                    targetAppName = targetAppName,
                    keywords = keywords,
                    customRegex = customRegex,
                    currencySymbol = currencySymbol
                )
                repository.updateTrackedValue(updated)
                settingsValueTarget = null
            },
            onDelete = {
                deleteConfirmTarget = value
            }
        )
    } else {
        // Main Dashboard Screen
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Valtrack",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                val currentTime = System.currentTimeMillis()
                                if (currentTime - lastClickTime < 500) {
                                    titleClickCount++
                                    if (titleClickCount >= 5) {
                                        showSimulateDialog = true
                                        titleClickCount = 0
                                    }
                                } else {
                                    titleClickCount = 1
                                }
                                lastClickTime = currentTime
                            }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAddScreen = true },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.padding(16.dp).size(64.dp)
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add Tracked Value", modifier = Modifier.size(32.dp))
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Permission Banner
                if (!isNotificationEnabled) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(20.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Notification Access Required",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Required to monitor purchases in background.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = CircleShape
                            ) {
                                Text("Grant")
                            }
                        }
                    }
                }

                if (trackedValues.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Empty",
                                modifier = Modifier.size(72.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = "No values tracked yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Tap the + button to start tracking notifications from a specific app.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp)
                    ) {
                        items(trackedValues, key = { it.id }) { value ->
                            TrackedValueCard(
                                value = value,
                                logs = transactionLogs.filter { it.trackedValueId == value.id },
                                isExpanded = expandedValueId == value.id,
                                onExpandClick = {
                                    expandedValueId = if (expandedValueId == value.id) null else value.id
                                },
                                onUpdateValue = { updateValueTarget = value },
                                onSettingsClick = { settingsValueTarget = value },
                                onDeleteLog = { logId ->
                                    val log = transactionLogs.find { it.id == logId }
                                    if (log != null) {
                                        deleteLogConfirmTarget = log
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showSimulateDialog) {
        SimulateNotificationDialog(
            trackedValues = trackedValues,
            onDismiss = { showSimulateDialog = false }
        )
    }

    updateValueTarget?.let { value ->
        UpdateValueDialog(
            targetValue = value,
            onDismiss = { updateValueTarget = null },
            onConfirm = { mode, amount ->
                when (mode) {
                    UpdateMode.ADD -> repository.adjustValueManually(value.id, amount)
                    UpdateMode.SUBTRACT -> repository.adjustValueManually(value.id, -amount)
                    UpdateMode.OVERRIDE -> repository.overrideValue(value.id, amount)
                }
                updateValueTarget = null
            }
        )
    }

    resetConfirmTarget?.let { value ->
        AlertDialog(
            onDismissRequest = { resetConfirmTarget = null },
            title = { Text("Reset Total?") },
            text = { Text("Are you sure you want to reset the running total for '${value.name}' to $0.00? This action will log a reset adjustment.") },
            confirmButton = {
                Button(
                    onClick = {
                        repository.resetValue(value.id)
                        resetConfirmTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { resetConfirmTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    deleteConfirmTarget?.let { value ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            title = { Text("Delete Tracked Value?") },
            text = { Text("Are you sure you want to stop tracking '${value.name}'?") },
            confirmButton = {
                Button(
                    onClick = {
                        repository.deleteTrackedValue(value.id)
                        deleteConfirmTarget = null
                        settingsValueTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    deleteLogConfirmTarget?.let { log ->
        val associatedValue = trackedValues.find { it.id == log.trackedValueId }
        val symbol = associatedValue?.currencySymbol ?: "$"
        AlertDialog(
            onDismissRequest = { deleteLogConfirmTarget = null },
            title = { Text("Delete History Item") },
            text = { Text("This will reverse the adjustment of ${formatCurrency(log.amount, symbol)} from the running total.") },
            confirmButton = {
                Button(
                    onClick = {
                        repository.deleteLog(log.id)
                        deleteLogConfirmTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteLogConfirmTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun TrackedValueCard(
    value: TrackedValue,
    logs: List<TransactionLog>,
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
    onUpdateValue: () -> Unit,
    onSettingsClick: () -> Unit,
    onDeleteLog: (String) -> Unit
) {
    val currencyFormat = NumberFormat.getCurrencyInstance(Locale.getDefault())

    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandClick)
                    .padding(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = value.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatCurrency(value.currentValue, value.currencySymbol ?: "$"),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Monitoring: ${value.targetAppName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Expand details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp).graphicsLayer {
                        rotationZ = if (isExpanded) 180f else 0f
                    }
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                    Spacer(modifier = Modifier.height(16.dp))

                    // Action buttons row (Dimmer FilledTonalButton for Update value with Edit/Pencil icon + Settings gear)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = onUpdateValue,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update value")
                        }
                        IconButton(
                            onClick = onSettingsClick,
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.size(24.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (logs.isEmpty()) {
                        Text(
                            text = "No history recorded yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.maxHeightIn(max = 280.dp)
                        ) {
                            logs.take(5).forEach { log ->
                                LogItem(log = log, currencySymbol = value.currencySymbol ?: "$", onDelete = { onDeleteLog(log.id) })
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.maxHeightIn(max: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.heightIn(max = max)
)

@Composable
fun LogItem(log: TransactionLog, currencySymbol: String, onDelete: () -> Unit) {
    val date = Date(log.timestamp)
    val timeString = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(date)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = log.notificationTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = log.notificationText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
             Text(
                 text = timeString,
                 style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
             )
        }
        Text(
            text = (if (log.amount >= 0) "+" else "") + formatCurrency(log.amount, currencySymbol),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (log.amount >= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Undo log",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

data class AppItem(
    val packageName: String,
    val appName: String,
    val icon: Bitmap?
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddOrEditTrackedValueScreen(
    repository: ValtrackRepository,
    editingValue: TrackedValue? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Double, List<String>, String?, String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(editingValue?.name ?: "") }
    var initialValue by remember { mutableStateOf(editingValue?.currentValue?.toString() ?: "") }

    var selectedAppPackage by remember { mutableStateOf(editingValue?.targetPackageName ?: "") }
    var selectedAppName by remember { mutableStateOf(editingValue?.targetAppName ?: "") }

    var searchAppQuery by remember { mutableStateOf("") }
    var appList by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var isAppListLoading by remember { mutableStateOf(true) }

    var showAdvanced by remember { mutableStateOf(editingValue?.customRegex?.isNotEmpty() == true) }
    var customRegex by remember { mutableStateOf(editingValue?.customRegex ?: "") }
    var currencySymbol by remember { mutableStateOf(editingValue?.currencySymbol ?: "$") }

    // Keyword chips state
    val defaultKeywords = if (editingValue == null) listOf("spent") else editingValue.keywords
    var keywordChips by remember { mutableStateOf(defaultKeywords) }
    
    // Suggested keywords state: load persistent suggestions, filtering out active ones
    val initialSuggestions = remember {
        repository.getKeywordSuggestions().filter { it !in defaultKeywords }
    }
    var suggestedChips by remember { mutableStateOf(initialSuggestions) }
    
    var showNewKeywordDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(intent, 0)
            
            val testApp = AppItem(context.packageName, "Valtrack Simulator", null)

            val apps = resolveInfos.mapNotNull { resolveInfo ->
                try {
                    val packageName = resolveInfo.activityInfo.packageName
                    val appName = resolveInfo.loadLabel(pm).toString()
                    val drawableIcon = resolveInfo.loadIcon(pm)
                    val bitmapIcon = drawableToBitmap(drawableIcon)
                    AppItem(packageName, appName, bitmapIcon)
                } catch (e: Exception) {
                    null
                }
            }.sortedBy { it.appName.lowercase() }

            appList = listOf(testApp) + apps
            isAppListLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingValue == null) "Track New Value" else "Edit Value Settings",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            // Fixed bottom actions footer (blends with surface background)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (editingValue != null && onDelete != null) {
                        TextButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete")
                            Spacer(modifier = Modifier.width(4.dp))
                             Text("Delete", fontSize = 17.sp)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) {
                             Text("Cancel", fontSize = 17.sp)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Button(
                            onClick = {
                                val kwList = keywordChips
                                kwList.forEach { kw ->
                                    repository.addKeywordSuggestion(kw)
                                }
                                val regex = if (customRegex.isBlank()) null else customRegex
                                val total = initialValue.toDoubleOrNull() ?: 0.0
                                val symbol = if (currencySymbol.isBlank()) "$" else currencySymbol
                                onSave(name, selectedAppPackage, selectedAppName, total, kwList, regex, symbol)
                            },
                            enabled = name.isNotBlank() && selectedAppPackage.isNotEmpty(),
                            modifier = Modifier.height(48.dp),
                            shape = CircleShape
                        ) {
                             Text(if (editingValue == null) "Save" else "Update", fontSize = 17.sp)
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card 1: General Settings (uses surface background for lighter popup aesthetic)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("General Info", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name (e.g. Credit Card Debt)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = initialValue,
                        onValueChange = { initialValue = it },
                        label = { Text(if (editingValue == null) "Initial Value ($)" else "Current Value ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Card 2: App monitoring selection
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text("App to Monitor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(12.dp))

                    if (selectedAppPackage.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val selectedAppItem = appList.find { it.packageName == selectedAppPackage }
                            if (selectedAppItem?.icon != null) {
                                Image(
                                    bitmap = selectedAppItem.icon.asImageBitmap(),
                                    contentDescription = selectedAppName,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.secondary,
                                            shape = RoundedCornerShape(8.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = selectedAppName.firstOrNull()?.toString() ?: "",
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Selected app:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                     text = selectedAppName,
                                     style = MaterialTheme.typography.titleMedium,
                                     fontWeight = FontWeight.Bold,
                                     color = MaterialTheme.colorScheme.onSurface
                                 )
                                 Text(
                                     text = "($selectedAppPackage)",
                                     style = MaterialTheme.typography.bodyMedium,
                                     color = MaterialTheme.colorScheme.onSurfaceVariant
                                 )
                            }
                            IconButton(onClick = {
                                selectedAppPackage = ""
                                selectedAppName = ""
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear selected app",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = searchAppQuery,
                            onValueChange = { searchAppQuery = it },
                            placeholder = { Text("Search Installed Apps...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        if (isAppListLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        } else {
                            val filteredApps = appList.filter {
                                it.appName.contains(searchAppQuery, ignoreCase = true) ||
                                        it.packageName.contains(searchAppQuery, ignoreCase = true)
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp) // Generous height on full screen search
                                    .background(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .padding(6.dp)
                            ) {
                                items(filteredApps) { app ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedAppPackage = app.packageName
                                                selectedAppName = app.appName
                                                if (name.isBlank()) {
                                                    name = "${app.appName} Spend"
                                                }
                                            }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (app.icon != null) {
                                            Image(
                                                bitmap = app.icon.asImageBitmap(),
                                                contentDescription = app.appName,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .background(
                                                        color = MaterialTheme.colorScheme.secondary,
                                                        shape = RoundedCornerShape(8.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = app.appName.firstOrNull()?.toString() ?: "",
                                                    color = MaterialTheme.colorScheme.onSecondary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Column {
                                            Text(
                                                text = app.appName,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = app.packageName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: Keyword chip matches
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text("Keywords to Match", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Notifications must contain at least one of these words. If empty, the app will parse any dollar value.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    CompositionLocalProvider(
                        LocalMinimumInteractiveComponentSize provides Dp.Unspecified
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            keywordChips.forEach { keyword ->
                                InputChip(
                                    selected = true,
                                    onClick = {},
                                    label = { Text(keyword) },
                                    colors = InputChipDefaults.inputChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove keyword",
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable {
                                                    keywordChips = keywordChips.filter { it != keyword }
                                                    val kwLower = keyword.lowercase().trim()
                                                    if (kwLower !in suggestedChips) {
                                                        val updatedSuggestions = suggestedChips + kwLower
                                                        suggestedChips = if (updatedSuggestions.size > 12) updatedSuggestions.drop(updatedSuggestions.size - 12) else updatedSuggestions
                                                    }
                                                }
                                        )
                                    }
                                )
                            }

                            InputChip(
                                selected = false,
                                onClick = { showNewKeywordDialog = true },
                                label = { Text("Add") },
                                colors = InputChipDefaults.inputChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add Keyword",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }

                    // Diverted / persistent suggested keywords list
                    if (suggestedChips.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Suggestions (Tap to add)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CompositionLocalProvider(
                            LocalMinimumInteractiveComponentSize provides Dp.Unspecified
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                suggestedChips.forEach { suggestion ->
                                    AssistChip(
                                        onClick = {
                                            keywordChips = keywordChips + suggestion
                                            suggestedChips = suggestedChips - suggestion
                                        },
                                        label = { Text(suggestion) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card 4: Advanced settings ( expandable )
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(16.dp)
            ) {
                        Text(
                            "Advanced Options",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Toggle advanced settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer {
                                    rotationZ = if (showAdvanced) 180f else 0f
                                }
                        )
                    }

                    AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                            OutlinedTextField(
                                value = currencySymbol,
                                onValueChange = { currencySymbol = it },
                                label = { Text("Currency Symbol to Search For") },
                                placeholder = { Text("e.g. $, €, £") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = customRegex,
                                onValueChange = { customRegex = it },
                                label = { Text("Custom Extraction Regex (Optional)") },
                                placeholder = { Text("e.g. spent (\\d+\\.\\d{2})") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewKeywordDialog) {
        var keywordInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewKeywordDialog = false },
            title = { Text("Add Keyword") },
            text = {
                OutlinedTextField(
                    value = keywordInput,
                    onValueChange = { keywordInput = it },
                    label = { Text("Keyword") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = keywordInput.trim().lowercase()
                        if (trimmed.isNotEmpty()) {
                            if (trimmed !in keywordChips) {
                                keywordChips = keywordChips + trimmed
                            }
                            suggestedChips = suggestedChips - trimmed
                            repository.addKeywordSuggestion(trimmed)
                        }
                        showNewKeywordDialog = false
                    },
                    enabled = keywordInput.trim().isNotEmpty()
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewKeywordDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun OutlinedTextFieldWithHelper(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = false,
    helperText: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            keyboardOptions = keyboardOptions,
            singleLine = singleLine,
            modifier = Modifier.fillMaxWidth()
        )
        if (helperText != null) {
            Box(modifier = Modifier.padding(start = 12.dp, top = 4.dp)) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    LocalTextStyle provides MaterialTheme.typography.bodySmall
                ) {
                    helperText()
                }
            }
        }
    }
}

private fun formatCurrency(value: Double, symbol: String): String {
    val absValue = java.lang.Math.abs(value)
    val formattedAmount = String.format(Locale.getDefault(), "%.2f", absValue)
    val prefix = if (value < 0) "-" else ""
    return "$prefix$symbol$formattedAmount"
}

@Composable
fun UpdateValueDialog(
    targetValue: TrackedValue,
    onDismiss: () -> Unit,
    onConfirm: (UpdateMode, Double) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(UpdateMode.ADD) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        focusRequester.requestFocus()
    }

    val currentVal = targetValue.currentValue
    val inputVal = amountInput.toDoubleOrNull() ?: 0.0
    val targetVal = when (selectedMode) {
        UpdateMode.ADD -> currentVal + inputVal
        UpdateMode.SUBTRACT -> currentVal - inputVal
        UpdateMode.OVERRIDE -> inputVal
    }
    val previewText = when (selectedMode) {
        UpdateMode.ADD -> "Total will increase to ${formatCurrency(targetVal, targetValue.currencySymbol ?: "$")}"
        UpdateMode.SUBTRACT -> "Total will decrease to ${formatCurrency(targetVal, targetValue.currencySymbol ?: "$")}"
        UpdateMode.OVERRIDE -> "Total will be set to ${formatCurrency(targetVal, targetValue.currencySymbol ?: "$")}"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Update Balance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = targetValue.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                )

                // Premium Segmented-like pill Selector Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, shape = CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(UpdateMode.ADD, UpdateMode.SUBTRACT, UpdateMode.OVERRIDE).forEach { mode ->
                        val isSelected = selectedMode == mode
                        val text = when (mode) {
                            UpdateMode.ADD -> "Add"
                            UpdateMode.SUBTRACT -> "Subtract"
                            UpdateMode.OVERRIDE -> "Set Total"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .background(
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clip(CircleShape)
                                .clickable { selectedMode = mode }
                                .wrapContentSize(Alignment.Center)
                        ) {
                            Text(
                                text = text,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Gigantic Cash App / Venmo style Transaction Input (Left Aligned)
                BasicTextField(
                    value = amountInput,
                    onValueChange = { input ->
                        // Only allow numeric input with up to 2 decimal places
                        if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountInput = input
                        }
                    },
                    textStyle = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    singleLine = true,
                    decorationBox = { innerTextField ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = targetValue.currencySymbol ?: "$",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (amountInput.isEmpty()) {
                                    Text(
                                        text = "0.00",
                                        style = MaterialTheme.typography.displayMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                                        )
                                    )
                                }
                                innerTextField()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Real-time Preview Text
                Box(
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Symmetrical Sizable Actions Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    }

                    Button(
                        onClick = {
                            val value = amountInput.toDoubleOrNull()
                            if (value != null) {
                                onConfirm(selectedMode, value)
                            }
                        },
                        enabled = amountInput.toDoubleOrNull() != null,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Apply", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

enum class UpdateMode {
    ADD, SUBTRACT, OVERRIDE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulateNotificationDialog(
    trackedValues: List<TrackedValue>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var selectedValueIndex by remember { mutableStateOf(0) }
    var showDropdown by remember { mutableStateOf(false) }

    var testTitle by remember { mutableStateOf("Google Wallet") }
    var testText by remember { mutableStateOf("You spent $45.20 at Coles") }

    val hasTrackedValues = trackedValues.isNotEmpty()
    val currentSelectedValue = if (hasTrackedValues) trackedValues[selectedValueIndex] else null

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted && currentSelectedValue != null) {
            sendLocalNotification(context, testTitle, testText, currentSelectedValue.targetPackageName)
            onDismiss()
        } else {
            android.widget.Toast.makeText(context, "Permission required to post test notifications", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simulate Notification") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sends a real local notification to test your parsing. You must set a tracked card to monitor the 'Valtrack Simulator' app package or custom app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (!hasTrackedValues) {
                    Text(
                        "Please configure a tracked value first.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ExposedDropdownMenuBox(
                            expanded = showDropdown,
                            onExpandedChange = { showDropdown = !showDropdown }
                        ) {
                            OutlinedTextField(
                                value = currentSelectedValue?.name ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select Card to Simulate") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showDropdown) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = showDropdown,
                                onDismissRequest = { showDropdown = false }
                            ) {
                                trackedValues.forEachIndexed { index, value ->
                                    DropdownMenuItem(
                                        text = { Text("${value.name} (app: ${value.targetAppName})") },
                                        onClick = {
                                            selectedValueIndex = index
                                            showDropdown = false
                                            testTitle = value.targetAppName
                                            testText = "You spent $45.20 at Coles"
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = testTitle,
                        onValueChange = { testTitle = it },
                        label = { Text("Notification Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = testText,
                        onValueChange = { testText = it },
                        label = { Text("Notification Text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (currentSelectedValue != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
                                context,
                                android.Manifest.permission.POST_NOTIFICATIONS
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            
                            if (hasPermission) {
                                sendLocalNotification(context, testTitle, testText, currentSelectedValue.targetPackageName)
                                onDismiss()
                            } else {
                                permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            sendLocalNotification(context, testTitle, testText, currentSelectedValue.targetPackageName)
                            onDismiss()
                        }
                    }
                },
                enabled = hasTrackedValues && testTitle.isNotBlank() && testText.isNotBlank()
            ) {
                Text("Send Notification")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun sendLocalNotification(context: Context, title: String, text: String, targetPackageName: String) {
    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channelId = "valtrack_test_channel"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            channelId,
            "Valtrack Sim Notifications",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Channel for Valtrack test simulation notifications"
        }
        notificationManager.createNotificationChannel(channel)
    }

    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(text)
        .addExtras(android.os.Bundle().apply {
            putString("valtrack_sim_package", targetPackageName)
        })
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .build()

    notificationManager.notify(Random().nextInt(10000) + 1, notification)
}

fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable) {
        if (drawable.bitmap != null) {
            return drawable.bitmap
        }
    }
    
    val width = if (drawable.intrinsicWidth <= 0) 96 else drawable.intrinsicWidth
    val height = if (drawable.intrinsicHeight <= 0) 96 else drawable.intrinsicHeight
    
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}