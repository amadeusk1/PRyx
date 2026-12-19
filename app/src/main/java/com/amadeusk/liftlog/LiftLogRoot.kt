package com.amadeusk.liftlog

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
// Compose layouts + lists
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

// Icons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star

// Material UI
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import com.amadeusk.liftlog.util.InputRules
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// Data models + file storage for bodyweights
import com.amadeusk.liftlog.data.BodyWeightEntry
import com.amadeusk.liftlog.data.PR
import com.amadeusk.liftlog.data.DashboardSection
import com.amadeusk.liftlog.data.DashboardSectionItem
import com.amadeusk.liftlog.data.homeLiftsFromLayout
import com.amadeusk.liftlog.data.isCoreLift
import com.amadeusk.liftlog.data.loadDashboardLayout
import com.amadeusk.liftlog.data.loadHomeLiftLayout
import com.amadeusk.liftlog.data.mergeHomeLiftLayout
import com.amadeusk.liftlog.data.loadUseKg
import com.amadeusk.liftlog.data.saveUseKg
import com.amadeusk.liftlog.data.saveDashboardLayout
import com.amadeusk.liftlog.data.saveHomeLiftLayout
import com.amadeusk.liftlog.data.loadDarkTheme
import com.amadeusk.liftlog.data.loadAggressiveRemindersEnabled
import com.amadeusk.liftlog.data.loadAggressiveAgeConfirmed
import com.amadeusk.liftlog.data.loadReminderEnabled
import com.amadeusk.liftlog.data.saveAggressiveAgeConfirmed
import com.amadeusk.liftlog.data.saveAggressiveRemindersEnabled
import com.amadeusk.liftlog.data.saveDarkTheme
import com.amadeusk.liftlog.data.saveReminderEnabled
import com.amadeusk.liftlog.R
import com.amadeusk.liftlog.reminders.DailyReminderScheduler
import com.amadeusk.liftlog.ui.charts.BodyWeightGraph
import com.amadeusk.liftlog.ui.charts.ExerciseGraph
import com.amadeusk.liftlog.ui.components.BodyWeightDialog
import com.amadeusk.liftlog.ui.components.BodyWeightItem
import com.amadeusk.liftlog.ui.components.ExerciseSelector
import com.amadeusk.liftlog.ui.components.GraphRangeSelector
import com.amadeusk.liftlog.ui.components.PRItem
import com.amadeusk.liftlog.ui.components.CustomExercisesDialog
import com.amadeusk.liftlog.ui.components.HomeScreenSettingsDialog
import com.amadeusk.liftlog.ui.components.PrDialog
import com.amadeusk.liftlog.ui.components.RepRangeSelector
import com.amadeusk.liftlog.ui.screens.InfoScreen
import com.amadeusk.liftlog.ui.screens.LeaderboardScreen
import com.amadeusk.liftlog.ui.screens.SplashScreen
import com.amadeusk.liftlog.ui.screens.ToolsScreen
import com.amadeusk.liftlog.util.GraphRange
import com.amadeusk.liftlog.util.LiftLogTab
import com.amadeusk.liftlog.util.RepRange
import com.amadeusk.liftlog.util.StrengthTrend
import com.amadeusk.liftlog.util.ThisWeekSnapshot
import com.amadeusk.liftlog.util.computeThisWeekSnapshot
import com.amadeusk.liftlog.util.KG_TO_LB
import com.amadeusk.liftlog.util.estimatedOneRmFromLatestPr
import com.amadeusk.liftlog.util.currentActivityStreak
import com.amadeusk.liftlog.util.filterBodyWeightsByRange
import com.amadeusk.liftlog.util.filterPrsByRange
import com.amadeusk.liftlog.util.filterPrsByRepRange
import com.amadeusk.liftlog.util.formatVolume
import com.amadeusk.liftlog.util.formatWeight
import com.amadeusk.liftlog.util.fromDisplayWeight
import com.amadeusk.liftlog.util.DailyQuote
import com.amadeusk.liftlog.util.getDailyQuote
import com.amadeusk.liftlog.util.parsePrDateOrMin
import com.amadeusk.liftlog.util.toDisplayWeight
import java.time.LocalDate

// App theme
import com.amadeusk.liftlog.ui.theme.LiftLogTheme

// Top-level pages (separate from the tab row)
private enum class TopPage { DASHBOARD, INFO, LEADERBOARD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiftLogRoot(viewModel: PRViewModel) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    var useDarkTheme by remember(context, systemDark) {
        mutableStateOf(loadDarkTheme(context, systemDark))
    }
    var showSplash by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(2200)
            showSplash = false
        }
    }

    LiftLogTheme(darkTheme = useDarkTheme) {
        if (showSplash) {
            SplashScreen()
        } else {
            LiftLogRootContent(
                viewModel = viewModel,
                useDarkTheme = useDarkTheme,
                onDarkThemeChange = { enabled ->
                    useDarkTheme = enabled
                    saveDarkTheme(context, enabled)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiftLogRootContent(
    viewModel: PRViewModel,
    useDarkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit
) {
    // Android context (used for file I/O + dialogs)
    val context = LocalContext.current

    // UI state coming from ViewModel (PR list, etc.)
    val uiState by viewModel.uiState.collectAsState()

    // Current selected tab (PRS / BODYWEIGHT / TOOLS); home dashboard via top-bar icon
    var showHomeDashboard by rememberSaveable { mutableStateOf(true) }
    var currentTab by rememberSaveable { mutableStateOf(LiftLogTab.PRS) }

    // PR dialogs + editing state
    var showAddPrDialog by remember { mutableStateOf(false) }
    var prBeingEdited by remember { mutableStateOf<PR?>(null) }

    // Extract list of distinct exercise names from PRs
    val exercises = uiState.prs.map { it.exercise }.distinct()

    // Exercise suggestions shown in the PR dialog
    val coreLifts = listOf("Bench Press", "Squat", "Deadlift")
    val exerciseSuggestions = (coreLifts + exercises).distinct()

    // Selected exercise for the graph + list filter
    var selectedExercise by rememberSaveable(exercises) {
        mutableStateOf(exercises.firstOrNull())
    }

    // Currently selected point on PR graph
    var selectedGraphPr by remember { mutableStateOf<PR?>(null) }

    // Shared range selector for both graphs (month/year/all)
    var selectedRange by rememberSaveable { mutableStateOf(GraphRange.MONTH) }

    // Rep filter selector for PRs (1–8, 8+, all)
    var selectedRepRange by rememberSaveable { mutableStateOf(RepRange.ALL) }

    // Bodyweight entries (owned by the ViewModel)
    val bodyWeights = uiState.bodyWeights

    // Backup export / import launchers
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportTo(it) } }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importFrom(it) } }

    // Bodyweight dialogs + editing state
    var showAddBwDialog by remember { mutableStateOf(false) }
    var bwBeingEdited by remember { mutableStateOf<BodyWeightEntry?>(null) }

    // Currently selected point on bodyweight graph
    var selectedBwEntry by remember { mutableStateOf<BodyWeightEntry?>(null) }

    // Unit toggle (true = kg, false = lb)
    var useKg by remember(context) { mutableStateOf(loadUseKg(context, default = true)) }

    // Settings dialog flag
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHomeScreenSettings by remember { mutableStateOf(false) }
    var showCustomExercisesDialog by remember { mutableStateOf(false) }

    var dashboardLayout by remember(context) { mutableStateOf(loadDashboardLayout(context)) }
    var homeLiftLayout by remember(context) {
        mutableStateOf(loadHomeLiftLayout(context, emptyList()))
    }

    LaunchedEffect(exercises) {
        val merged = mergeHomeLiftLayout(homeLiftLayout, exercises)
        if (merged != homeLiftLayout) {
            homeLiftLayout = merged
            saveHomeLiftLayout(context, merged)
        }
    }

    val customExercises = remember(exercises) {
        exercises.filter { !isCoreLift(it) }.sorted()
    }

    val homeLifts = homeLiftsFromLayout(homeLiftLayout)

    var remindersEnabled by remember(context) { mutableStateOf(loadReminderEnabled(context)) }

    var aggressiveRemindersEnabled by remember(context) {
        mutableStateOf(loadAggressiveRemindersEnabled(context))
    }
    var aggressiveAgeConfirmed by remember(context) {
        mutableStateOf(loadAggressiveAgeConfirmed(context))
    }
    var showAggressiveAgeDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        if (remindersEnabled) {
            DailyReminderScheduler.scheduleAllIfEnabled(context.applicationContext)
        }
    }

    // Which top-level page we are currently showing
    var topPage by rememberSaveable { mutableStateOf(TopPage.DASHBOARD) }

    // System Back: return to the dashboard (same as the Home button); exit only from the dashboard
    BackHandler(enabled = topPage != TopPage.DASHBOARD || !showHomeDashboard) {
        topPage = TopPage.DASHBOARD
        showHomeDashboard = true
    }

    // Undo-on-delete snackbar
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val prDeletedMsg = stringResource(R.string.snackbar_pr_deleted)
    val bwDeletedMsg = stringResource(R.string.snackbar_bodyweight_deleted)
    val undoLabel = stringResource(R.string.snackbar_undo)
    val showUndo: (String, () -> Unit) -> Unit = { message, onUndo ->
        snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    // Main app layout structure (top bar + FAB + content)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PR", color = MaterialTheme.colorScheme.onSurface)
                        Text("yx", color = MaterialTheme.colorScheme.primary)
                    }
                },

                // Left side: Info / Back + Announcements icon
                navigationIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Toggle between dashboard and info screen
                        TextButton(
                            onClick = {
                                topPage = if (topPage == TopPage.INFO) {
                                    TopPage.DASHBOARD
                                } else {
                                    TopPage.INFO
                                }
                            }
                        ) {
                            Text(if (topPage == TopPage.INFO) "Back" else "Info")
                        }

                        // Home button (go back to dashboard)
                        IconButton(
                            onClick = {
                                topPage = TopPage.DASHBOARD
                                showHomeDashboard = true
                            },
                            enabled = topPage != TopPage.DASHBOARD || !showHomeDashboard
                        ) {
                            Icon(Icons.Filled.Home, contentDescription = "Home")
                        }
                    }
                },

                // Right side: Personal leaderboard (star) + Settings
                actions = {
                    // Personal leaderboard — star icon
                    IconButton(
                        onClick = { topPage = TopPage.LEADERBOARD },
                        enabled = topPage != TopPage.LEADERBOARD
                    ) {
                        Icon(Icons.Filled.Star, contentDescription = "Personal leaderboard")
                    }

                    // Open settings dialog
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },

        floatingActionButton = {
            if (topPage == TopPage.DASHBOARD &&
                !showHomeDashboard &&
                currentTab != LiftLogTab.TOOLS
            ) {
                FloatingActionButton(
                    onClick = {
                        if (uiState.isLoaded) {
                            when (currentTab) {
                                LiftLogTab.PRS -> showAddPrDialog = true
                                LiftLogTab.BODYWEIGHT -> showAddBwDialog = true
                                else -> {}
                            }
                        }
                    }
                ) {
                    Text("+")
                }
            }
        }
    ) { innerPadding ->

        // Main content container
        Column(
            modifier = Modifier
                .padding(innerPadding) // Padding provided by Scaffold
                .fillMaxSize()
        ) {

            when (topPage) {
                TopPage.INFO -> {
                    InfoScreen()
                    return@Column
                }
                TopPage.LEADERBOARD -> {
                    LeaderboardScreen(
                        prs = uiState.prs,
                        useKg = useKg,
                        modifier = Modifier.fillMaxSize()
                    )
                    return@Column
                }
                else -> {}
            }

            if (topPage == TopPage.DASHBOARD) {
                TabRow(
                    selectedTabIndex = currentTab.ordinal,
                    modifier = Modifier.fillMaxWidth(),
                    indicator = { tabPositions ->
                        if (!showHomeDashboard) {
                            TabRowDefaults.PrimaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[currentTab.ordinal])
                            )
                        }
                    }
                ) {
                    Tab(
                        selected = !showHomeDashboard && currentTab == LiftLogTab.PRS,
                        onClick = {
                            showHomeDashboard = false
                            currentTab = LiftLogTab.PRS
                        },
                        text = { Text("PRs") }
                    )
                    Tab(
                        selected = !showHomeDashboard && currentTab == LiftLogTab.BODYWEIGHT,
                        onClick = {
                            showHomeDashboard = false
                            currentTab = LiftLogTab.BODYWEIGHT
                        },
                        text = { Text("Bodyweight") }
                    )
                    Tab(
                        selected = !showHomeDashboard && currentTab == LiftLogTab.TOOLS,
                        onClick = {
                            showHomeDashboard = false
                            currentTab = LiftLogTab.TOOLS
                        },
                        text = { Text("Tools") }
                    )
                }

                if (showHomeDashboard) {
                    DashboardScreen(
                        prs = uiState.prs,
                        bodyWeights = bodyWeights,
                        useKg = useKg,
                        dashboardLayout = dashboardLayout,
                        homeLifts = homeLifts,
                        onOpenExercise = { exercise ->
                            selectedExercise = exercise
                            selectedGraphPr = null
                            selectedRange = GraphRange.MONTH
                            selectedRepRange = RepRange.ALL
                            showHomeDashboard = false
                            currentTab = LiftLogTab.PRS
                        },
                        onOpenBodyweight = {
                            selectedBwEntry = null
                            selectedRange = GraphRange.MONTH
                            showHomeDashboard = false
                            currentTab = LiftLogTab.BODYWEIGHT
                        },
                        onOpenTools = {
                            showHomeDashboard = false
                            currentTab = LiftLogTab.TOOLS
                        },
                        onOpenLeaderboard = { topPage = TopPage.LEADERBOARD },
                        onOpenLogDifferentExercise = {
                            showHomeDashboard = false
                            currentTab = LiftLogTab.PRS
                            if (uiState.isLoaded) showAddPrDialog = true
                        }
                    )
                } else when (currentTab) {
                    LiftLogTab.PRS -> {
                    // Only show selector + graph if we have exercises
                    if (exercises.isNotEmpty()) {
                        // Exercise dropdown
                        ExerciseSelector(
                            exercises = exercises,
                            selectedExercise = selectedExercise,
                            onExerciseSelected = { exercise ->
                                selectedExercise = exercise
                                selectedGraphPr = null // clear selected point
                            }
                        )

                        RepRangeSelector(
                            selectedRange = selectedRepRange,
                            onRangeSelected = { rr ->
                                selectedRepRange = rr
                                selectedGraphPr = null // clear selected point
                            }
                        )

                        // Range selector (month/year/all)
                        GraphRangeSelector(
                            selectedRange = selectedRange,
                            onRangeSelected = { range ->
                                selectedRange = range
                                selectedGraphPr = null // clear selected point
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Filter PRs to selected exercise + selected range
                        val prsForSelected = filterPrsByRange(
                            filterPrsByRepRange(
                                uiState.prs.filter { it.exercise == selectedExercise },
                                selectedRepRange
                            ),
                            selectedRange
                        ).sortedBy { parsePrDateOrMin(it.date) }

                        // PR graph
                        ExerciseGraph(
                            prs = prsForSelected,
                            selectedPr = selectedGraphPr,
                            onPointSelected = { pr -> selectedGraphPr = pr },
                            useKg = useKg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .padding(horizontal = 16.dp)
                        )

                        // If a graph point is selected, show a details card + edit/delete
                        selectedGraphPr?.let { pr ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(pr.exercise, style = MaterialTheme.typography.titleSmall)
                                    Text("Weight: ${formatWeight(pr.weight, useKg)}")
                                    Text("Reps: ${pr.reps}")
                                    Text("Date: ${pr.date}")

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        TextButton(onClick = { prBeingEdited = pr }) { Text("Edit") }
                                        TextButton(onClick = {
                                            viewModel.deletePr(pr)
                                            showUndo(prDeletedMsg) { viewModel.restorePr(pr) }
                                            selectedGraphPr = null
                                        }) { Text("Delete") }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }

                    // Global empty state (no PRs at all)
                    if (uiState.prs.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { Text("No PRs yet. Tap + to add your first one.") }
                    } else {
                        // PR history list for selected exercise + selected range
                        val history = if (selectedExercise != null) {
                            filterPrsByRange(
                                filterPrsByRepRange(
                                    uiState.prs.filter { it.exercise == selectedExercise },
                                    selectedRepRange
                                ),
                                selectedRange
                            ).sortedByDescending { parsePrDateOrMin(it.date) }
                        } else emptyList()

                        // Empty state for this exercise/range
                        if (history.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) { Text("No PRs yet for this exercise in this range.") }
                        } else {
                            // List of PR cards
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentPadding = PaddingValues(bottom = 88.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(history, key = { it.id }) { pr ->
                                    PRItem(
                                        pr = pr,
                                        useKg = useKg,
                                        onDelete = {
                                            viewModel.deletePr(pr)
                                            showUndo(prDeletedMsg) { viewModel.restorePr(pr) }
                                            // If we deleted the selected graph point, clear it
                                            if (selectedGraphPr?.id == pr.id) {
                                                selectedGraphPr = null
                                            }
                                        },
                                        onEdit = { prBeingEdited = pr }
                                    )
                                }
                            }
                        }
                    }
                    }

                    // ---------- BODYWEIGHT TAB ----------
                    LiftLogTab.BODYWEIGHT -> {
                    // Empty state (no entries)
                    if (bodyWeights.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { Text("No bodyweight entries yet. Tap + to add one.") }
                    } else {
                        // Range selector for bodyweight graph
                        GraphRangeSelector(
                            selectedRange = selectedRange,
                            onRangeSelected = { range ->
                                selectedRange = range
                                selectedBwEntry = null // clear selected point
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Filter bodyweights to selected range
                        val bwForRange = filterBodyWeightsByRange(bodyWeights, selectedRange)
                            .sortedBy { parsePrDateOrMin(it.date) }

                        // Bodyweight graph
                        BodyWeightGraph(
                            entries = bwForRange,
                            selectedEntry = selectedBwEntry,
                            onPointSelected = { selectedBwEntry = it },
                            useKg = useKg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .padding(horizontal = 16.dp)
                        )

                        // If graph point selected, show details + edit/delete
                        selectedBwEntry?.let { entry ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Bodyweight", style = MaterialTheme.typography.titleSmall)
                                    Text("Weight: ${formatWeight(entry.weight, useKg)}")
                                    Text("Date: ${entry.date}")

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        TextButton(onClick = { bwBeingEdited = entry }) { Text("Edit") }
                                        TextButton(onClick = {
                                            viewModel.deleteBodyWeight(entry)
                                            showUndo(bwDeletedMsg) { viewModel.restoreBodyWeight(entry) }
                                            selectedBwEntry = null
                                        }) { Text("Delete") }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        // History list in this range (newest first)
                        val history = bwForRange.sortedByDescending { parsePrDateOrMin(it.date) }

                        if (history.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) { Text("No bodyweight entries in this range.") }
                        } else {
                            // List of bodyweight cards
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentPadding = PaddingValues(bottom = 88.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(history, key = { it.id }) { entry ->
                                    BodyWeightItem(
                                        entry = entry,
                                        useKg = useKg,
                                        onEdit = { bwBeingEdited = entry },
                                        onDelete = {
                                            viewModel.deleteBodyWeight(entry)
                                            showUndo(bwDeletedMsg) { viewModel.restoreBodyWeight(entry) }

                                            // Clear selected point if it was deleted
                                            if (selectedBwEntry?.id == entry.id) selectedBwEntry = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }

                    // ---------- TOOLS TAB ----------
                    LiftLogTab.TOOLS -> ToolsScreen()
                }
            }
        }
    }

    // ------------------ SETTINGS DIALOG ------------------
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("Close") }
            },
            title = { Text("Settings") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = useKg,
                            onClick = {
                                useKg = true
                                saveUseKg(context, true)
                            }
                        )
                        Text("Kilograms (kg)")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = !useKg,
                            onClick = {
                                useKg = false
                                saveUseKg(context, false)
                            }
                        )
                        Text("Pounds (lb)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Appearance", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark mode", modifier = Modifier.weight(1f))
                        Switch(
                            checked = useDarkTheme,
                            onCheckedChange = { onDarkThemeChange(it) }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Home screen", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = {
                        showSettingsDialog = false
                        showHomeScreenSettings = true
                    }) {
                        Text("Customize layout and lifts")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.settings_custom_exercises_section),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = {
                        showSettingsDialog = false
                        showCustomExercisesDialog = true
                    }) {
                        Text(stringResource(R.string.settings_custom_exercises_button))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.settings_backup_section),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_backup_caption),
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = {
                        showSettingsDialog = false
                        exportLauncher.launch("pryx-backup-${LocalDate.now()}.json")
                    }) {
                        Text(stringResource(R.string.settings_backup_export))
                    }
                    TextButton(onClick = {
                        showSettingsDialog = false
                        importLauncher.launch(
                            arrayOf("application/json", "text/plain", "application/octet-stream")
                        )
                    }) {
                        Text(stringResource(R.string.settings_backup_import))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.settings_notifications_section),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.settings_notifications_enable),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = remindersEnabled,
                            onCheckedChange = { enabled ->
                                remindersEnabled = enabled
                                saveReminderEnabled(context, enabled)
                                if (enabled) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        when (
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        ) {
                                            PackageManager.PERMISSION_GRANTED ->
                                                DailyReminderScheduler.scheduleAllIfEnabled(context.applicationContext)
                                            else -> notificationPermissionLauncher.launch(
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        }
                                    } else {
                                        DailyReminderScheduler.scheduleAllIfEnabled(context.applicationContext)
                                    }
                                } else {
                                    DailyReminderScheduler.cancelAll(context.applicationContext)
                                }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.settings_aggressive_mode),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            enabled = remindersEnabled,
                            checked = aggressiveRemindersEnabled && remindersEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (aggressiveAgeConfirmed) {
                                        aggressiveRemindersEnabled = true
                                        saveAggressiveRemindersEnabled(context, true)
                                    } else {
                                        showAggressiveAgeDialog = true
                                    }
                                } else {
                                    aggressiveRemindersEnabled = false
                                    saveAggressiveRemindersEnabled(context, false)
                                }
                            }
                        )
                    }
                }
            }
        )
    }

    if (showCustomExercisesDialog) {
        CustomExercisesDialog(
            customExercises = customExercises,
            onDeleteExercise = { exercise ->
                viewModel.deleteExercise(exercise)
                val updatedLayout = homeLiftLayout.filter { it.name != exercise }
                if (updatedLayout.size != homeLiftLayout.size) {
                    homeLiftLayout = updatedLayout
                    saveHomeLiftLayout(context, updatedLayout)
                }
                if (selectedExercise == exercise) {
                    selectedExercise = exercises.filter { it != exercise }.firstOrNull()
                    selectedGraphPr = null
                }
            },
            onDismiss = { showCustomExercisesDialog = false }
        )
    }

    if (showHomeScreenSettings) {
        HomeScreenSettingsDialog(
            layout = dashboardLayout,
            homeLiftLayout = homeLiftLayout,
            onLayoutChange = { updated ->
                dashboardLayout = updated
                saveDashboardLayout(context, updated)
            },
            onHomeLiftLayoutChange = { updated ->
                homeLiftLayout = updated
                saveHomeLiftLayout(context, updated)
            },
            onDismiss = { showHomeScreenSettings = false }
        )
    }

    if (showAggressiveAgeDialog) {
        AlertDialog(
            onDismissRequest = { showAggressiveAgeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        aggressiveAgeConfirmed = true
                        saveAggressiveAgeConfirmed(context, true)
                        aggressiveRemindersEnabled = true
                        saveAggressiveRemindersEnabled(context, true)
                        showAggressiveAgeDialog = false
                    }
                ) { Text(stringResource(R.string.settings_aggressive_age_confirm_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showAggressiveAgeDialog = false }) {
                    Text(stringResource(R.string.settings_aggressive_age_cancel_button))
                }
            },
            title = { Text(stringResource(R.string.settings_aggressive_age_title)) },
            text = { Text(stringResource(R.string.settings_aggressive_age_message)) }
        )
    }

    // ------------------ ADD PR DIALOG ------------------
    if (showAddPrDialog) {
        PrDialog(
            title = "Add PR",
            confirmButtonText = "Save",
            initialExercise = "",
            initialWeight = "",
            initialReps = "",
            initialDate = "",
            useKg = useKg,
            exerciseSuggestions = exerciseSuggestions, // suggestions for the exercise field
            onDismiss = { showAddPrDialog = false },
            onConfirm = { exercise, weightStr, repsStr, date ->
                // Convert from display units (kg/lb) into stored kg value
                val raw = InputRules.parseDecimal(weightStr) ?: return@PrDialog
                val reps = InputRules.parseReps(repsStr) ?: return@PrDialog
                val weightKg = raw.fromDisplayWeight(useKg)

                // Add PR to ViewModel/store
                viewModel.addPr(
                    exercise = exercise,
                    weight = weightKg,
                    reps = reps,
                    date = date
                )
                showAddPrDialog = false
            }
        )
    }

    // ------------------ EDIT PR DIALOG ------------------
    prBeingEdited?.let { pr ->
        PrDialog(
            title = "Edit PR",
            confirmButtonText = "Update",
            initialExercise = pr.exercise,
            initialWeight = InputRules.editableWeight(pr.weight, useKg),
            initialReps = pr.reps.toString(),
            initialDate = pr.date,
            useKg = useKg,
            exerciseSuggestions = exerciseSuggestions,
            onDismiss = { prBeingEdited = null },
            onConfirm = { exercise, weightStr, repsStr, date ->
                // Convert from display units (kg/lb) back into stored kg
                val newWeightKg = InputRules.parseDecimal(weightStr)?.fromDisplayWeight(useKg)
                    ?: return@PrDialog
                val newReps = InputRules.parseReps(repsStr) ?: return@PrDialog

                // Update the PR in ViewModel/store
                viewModel.updatePr(
                    pr.copy(
                        exercise = exercise,
                        weight = newWeightKg,
                        reps = newReps,
                        date = date
                    )
                )
                prBeingEdited = null
            }
        )
    }

    // ------------------ ADD BODYWEIGHT DIALOG ------------------
    if (showAddBwDialog) {
        BodyWeightDialog(
            title = "Add bodyweight",
            confirmButtonText = "Save",
            initialWeight = "",
            initialDate = "",
            useKg = useKg,
            onDismiss = { showAddBwDialog = false },
            onConfirm = { weightStr, date ->
                // Convert from display units (kg/lb) into stored kg
                val raw = InputRules.parseDecimal(weightStr) ?: return@BodyWeightDialog
                val weightKg = raw.fromDisplayWeight(useKg)

                viewModel.addBodyWeight(date, weightKg)
                showAddBwDialog = false
            }
        )
    }

    // ------------------ EDIT BODYWEIGHT DIALOG ------------------
    bwBeingEdited?.let { entry ->
        BodyWeightDialog(
            title = "Edit bodyweight",
            confirmButtonText = "Update",
            initialWeight = InputRules.editableWeight(entry.weight, useKg),
            initialDate = entry.date,
            useKg = useKg,
            onDismiss = { bwBeingEdited = null },
            onConfirm = { weightStr, date ->
                // Convert from display units (kg/lb) back into stored kg
                val newWeightKg = InputRules.parseDecimal(weightStr)?.fromDisplayWeight(useKg)
                    ?: return@BodyWeightDialog

                viewModel.updateBodyWeight(entry.copy(weight = newWeightKg, date = date))
                bwBeingEdited = null
            }
        )
    }

    // ------------------ STORAGE NOTICE DIALOG ------------------
    uiState.notice?.let { notice ->
        val title: String
        val message: String
        when (notice) {
            is StorageNotice.LoadFailed -> {
                title = stringResource(R.string.notice_load_failed_title)
                val what = stringResource(
                    when {
                        notice.prs && notice.bodyWeights -> R.string.notice_what_both
                        notice.bodyWeights -> R.string.notice_what_bodyweights
                        else -> R.string.notice_what_prs
                    }
                )
                message = stringResource(R.string.notice_load_failed_message, what)
            }
            is StorageNotice.LinesSkipped -> {
                title = stringResource(R.string.notice_lines_skipped_title)
                message = stringResource(R.string.notice_lines_skipped_message, notice.count)
            }
            is StorageNotice.RestoredFromCopy -> {
                title = stringResource(R.string.notice_restored_title)
                message = stringResource(R.string.notice_restored_message)
            }
            is StorageNotice.SaveFailed -> {
                title = stringResource(R.string.notice_save_failed_title)
                message = stringResource(R.string.notice_save_failed_message)
            }
            is StorageNotice.ExportDone -> {
                title = stringResource(R.string.notice_export_done_title)
                message = stringResource(
                    R.string.notice_export_done_message,
                    pluralStringResource(R.plurals.count_prs, notice.prs, notice.prs),
                    pluralStringResource(R.plurals.count_bodyweights, notice.bodyWeights, notice.bodyWeights)
                )
            }
            is StorageNotice.ExportFailed -> {
                title = stringResource(R.string.notice_export_failed_title)
                message = stringResource(R.string.notice_export_failed_message)
            }
            is StorageNotice.ImportDone -> {
                title = stringResource(R.string.notice_import_done_title)
                val base = stringResource(
                    R.string.notice_import_done_message,
                    pluralStringResource(R.plurals.count_prs, notice.prsAdded, notice.prsAdded),
                    pluralStringResource(R.plurals.count_bodyweights, notice.bodyWeightsAdded, notice.bodyWeightsAdded)
                )
                message = if (notice.skipped > 0) {
                    base + " " + stringResource(R.string.notice_import_skipped_suffix, notice.skipped)
                } else base
            }
            is StorageNotice.ImportFailed -> {
                title = stringResource(R.string.notice_import_failed_title)
                message = stringResource(R.string.notice_import_failed_message)
            }
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissNotice() },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissNotice() }) {
                    Text(stringResource(R.string.notice_ok))
                }
            },
            title = { Text(title) },
            text = { Text(message) }
        )
    }
}

@Composable
private fun AnimatedDashboardSection(
    index: Int,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 55L)
        visible = true
    }
    val alpha by animateFloatAsState(
        if (visible) 1f else 0f,
        animationSpec = tween(280),
        label = "alpha"
    )
    val offsetY by animateFloatAsState(
        if (visible) 0f else 20f,
        animationSpec = tween(280),
        label = "offset"
    )
    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY
        }
    ) {
        content()
    }
}

@Composable
private fun DashboardScreen(
    prs: List<PR>,
    bodyWeights: List<BodyWeightEntry>,
    useKg: Boolean,
    dashboardLayout: List<DashboardSectionItem>,
    homeLifts: List<String>,
    onOpenExercise: (String) -> Unit,
    onOpenBodyweight: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenLogDifferentExercise: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val quote = remember { getDailyQuote() }
    val streak = remember(prs, bodyWeights) {
        currentActivityStreak(prs = prs, bodyWeights = bodyWeights)
    }
    val weekSnapshot = remember(prs, bodyWeights, useKg) {
        computeThisWeekSnapshot(prs, bodyWeights, useKg)
    }
    val enabledSections = dashboardLayout.filter { it.enabled }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        enabledSections.forEachIndexed { index, item ->
            AnimatedDashboardSection(index) {
                when (item.section) {
                    DashboardSection.DAILY_QUOTE -> DashboardDailyQuoteSection(quote = quote)
                    DashboardSection.STREAK -> DashboardStreakSection(streak = streak)
                    DashboardSection.LIFTS -> DashboardLiftsSection(
                        prs = prs,
                        homeLifts = homeLifts,
                        useKg = useKg,
                        onOpenExercise = onOpenExercise,
                        onOpenLogDifferentExercise = onOpenLogDifferentExercise
                    )
                    DashboardSection.BODYWEIGHT -> DashboardBodyweightSection(
                        bodyWeights = bodyWeights,
                        useKg = useKg,
                        onOpenBodyweight = onOpenBodyweight
                    )
                    DashboardSection.TOOLS -> DashboardToolsSection(onOpenTools = onOpenTools)
                    DashboardSection.THIS_WEEK -> DashboardThisWeekSection(
                        weekSnapshot = weekSnapshot,
                        useKg = useKg
                    )
                    DashboardSection.LEADERBOARD -> DashboardLeaderboardSection(
                        onOpenLeaderboard = onOpenLeaderboard
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardDailyQuoteSection(quote: DailyQuote) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.FormatQuote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 0.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Daily quote",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "\u201C${quote.text}\u201D",
                    style = MaterialTheme.typography.titleMedium,
                    lineHeight = MaterialTheme.typography.titleMedium.lineHeight,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "\u2014 ${quote.author}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun DashboardStreakSection(streak: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (streak > 0)
                MaterialTheme.colorScheme.tertiaryContainer
            else
                MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = if (streak > 0)
                    MaterialTheme.colorScheme.onTertiaryContainer
                else
                    MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Daily streak",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (streak > 0) {
                    Text(
                        text = "$streak day${if (streak == 1) "" else "s"}",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "logged in a row",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Log a PR or bodyweight today to start.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardLiftsSection(
    prs: List<PR>,
    homeLifts: List<String>,
    useKg: Boolean,
    onOpenExercise: (String) -> Unit,
    onOpenLogDifferentExercise: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val liftColors = listOf(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.tertiary,
                MaterialTheme.colorScheme.secondary
            )
            if (homeLifts.isEmpty()) {
                Text(
                    text = "No lifts selected. Customize in Settings.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                for ((index, lift) in homeLifts.withIndex()) {
                    val allLiftPrs = remember(prs, lift) {
                        prs.filter { it.exercise == lift }
                    }
                    val liftPrs = remember(allLiftPrs) {
                        allLiftPrs
                            .sortedByDescending { parsePrDateOrMin(it.date) }
                            .take(5)
                            .sortedBy { parsePrDateOrMin(it.date) }
                    }
                    val estOneRmKg = remember(allLiftPrs) {
                        if (isCoreLift(lift)) estimatedOneRmFromLatestPr(allLiftPrs) else null
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenExercise(lift) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .widthIn(min = 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(4.dp, 24.dp),
                                    shape = RoundedCornerShape(2.dp),
                                    color = liftColors.getOrNull(index)
                                        ?: MaterialTheme.colorScheme.primary
                                ) {}
                                Text(
                                    text = lift,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            val latest = liftPrs.lastOrNull()
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.padding(start = 8.dp)
                            ) {
                                if (latest != null) {
                                    Text(
                                        text = formatWeight(latest.weight, useKg),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                if (estOneRmKg != null) {
                                    Text(
                                        text = "1RM ${formatWeight(estOneRmKg, useKg)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (liftPrs.isNotEmpty()) {
                            ExerciseGraph(
                                prs = liftPrs,
                                selectedPr = null,
                                onPointSelected = {},
                                useKg = useKg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(152.dp)
                                    .padding(top = 8.dp),
                                showAxisLabels = false,
                                showTitle = false,
                                showGrid = false,
                                lineColor = liftColors.getOrNull(index),
                                interactive = false
                            )
                        } else {
                            Text(
                                text = "No PRs logged yet. Tap to add and view more.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (index != homeLifts.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenLogDifferentExercise() }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Log different exercise",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DashboardBodyweightSection(
    bodyWeights: List<BodyWeightEntry>,
    useKg: Boolean,
    onOpenBodyweight: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenBodyweight() },
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val bwPreview = remember(bodyWeights) {
                bodyWeights
                    .sortedByDescending { parsePrDateOrMin(it.date) }
                    .take(5)
                    .sortedBy { parsePrDateOrMin(it.date) }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(4.dp, 24.dp),
                        shape = RoundedCornerShape(2.dp),
                        color = MaterialTheme.colorScheme.tertiary
                    ) {}
                    Text(
                        text = "Bodyweight",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                val latest = bwPreview.lastOrNull()
                if (latest != null) {
                    Text(
                        text = formatWeight(latest.weight, useKg),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (bwPreview.isNotEmpty()) {
                BodyWeightGraph(
                    entries = bwPreview,
                    selectedEntry = null,
                    onPointSelected = {},
                    useKg = useKg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .padding(top = 8.dp),
                    showAxisLabels = false,
                    showTitle = false,
                    showGrid = false,
                    lineColor = MaterialTheme.colorScheme.tertiary,
                    interactive = false
                )
            } else {
                Text(
                    text = "No bodyweight entries yet. Tap to add your first entry.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun DashboardToolsSection(onOpenTools: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenTools() },
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Build,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tools",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "TDEE, 1RM, protein, body fat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DashboardThisWeekSection(
    weekSnapshot: ThisWeekSnapshot,
    useKg: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "This week",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "${weekSnapshot.weekRangeLabel} \u00b7 vs previous 7 days",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sessions", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${weekSnapshot.sessionsThisWeek} day${if (weekSnapshot.sessionsThisWeek == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sets logged", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${weekSnapshot.totalSetsThisWeek}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Exercises", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${weekSnapshot.exercisesTracked}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Volume", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = buildString {
                            append(formatVolume(weekSnapshot.volumeThisWeekKg, useKg))
                            weekSnapshot.volumeVsLastWeekPercent?.let { pct ->
                                append(" ")
                                append(if (pct >= 0) "+" else "")
                                append("%.0f%%".format(pct))
                                append(" vs last")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Avg reps \u00b7 intensity",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = if (weekSnapshot.totalSetsThisWeek > 0)
                            "~${"%.0f".format(weekSnapshot.avgReps)} \u00b7 ${weekSnapshot.avgIntensity}"
                        else "\u2014",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("BW change", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = weekSnapshot.bwChangeKg?.let { delta ->
                            val sign = if (delta >= 0) "+" else "\u2013"
                            val abs = kotlin.math.abs(delta)
                            val displayVal = if (useKg) abs else abs * KG_TO_LB
                            "$sign${"%.1f".format(displayVal)} ${if (useKg) "kg" else "lb"}"
                        } ?: "\u2014",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Strength trend", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = when (weekSnapshot.strengthTrend) {
                            StrengthTrend.UP -> "\u2191 Up"
                            StrengthTrend.DOWN -> "\u2193 Down"
                            StrengthTrend.STABLE -> "\u2192 Stable"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = when (weekSnapshot.strengthTrend) {
                            StrengthTrend.UP -> MaterialTheme.colorScheme.primary
                            StrengthTrend.DOWN -> MaterialTheme.colorScheme.error
                            StrengthTrend.STABLE -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Fatigue estimate",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = weekSnapshot.fatigueEstimate,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardLeaderboardSection(onOpenLeaderboard: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Leaderboard",
            style = MaterialTheme.typography.titleLarge
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenLeaderboard() },
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Leaderboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Leaderboard", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "See how your PRs stack up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
