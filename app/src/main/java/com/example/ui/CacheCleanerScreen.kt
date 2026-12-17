package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.PermissionHelper
import com.example.model.AppFilter
import com.example.notifications.CacheReminderScheduler
import com.example.ui.components.AppCacheListItem
import com.example.ui.components.AppFunctionsPage
import com.example.ui.components.CleanResultCard
import com.example.ui.components.DonateDialog
import com.example.ui.components.RamClosingDialog
import com.example.ui.components.StorageHeroCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CacheCleanerScreen(
    viewModel: MainViewModel,
    duplicatesViewModel: DuplicatesViewModel = viewModel(),
    onLanguageChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val duplicatesUiState by duplicatesViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    BackHandler(enabled = uiState.selectedTab != BlueCleanTab.CLEAN) {
        if (uiState.selectedTab == BlueCleanTab.FUNCTIONS && uiState.functionsSubTab != FunctionsSubTab.ABOUT) {
            viewModel.onFunctionsSubTabSelected(FunctionsSubTab.ABOUT)
        } else {
            viewModel.onTabSelected(BlueCleanTab.CLEAN)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(Unit) {
        CacheReminderScheduler.ensureNotificationChannel(context)
        CacheReminderScheduler.ensureScheduled(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !CacheReminderScheduler.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndScan()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val openAccessibilitySettings = {
        runCatching {
            context.startActivity(PermissionHelper.createAccessibilitySettingsIntent())
        }
    }

    val isBusy = uiState.isScanning || uiState.isCleaning
    val isRefreshing = when (uiState.selectedTab) {
        BlueCleanTab.CLEAN -> isBusy
        BlueCleanTab.DUPLICATES -> duplicatesUiState.isScanning || duplicatesUiState.isDeleting
        BlueCleanTab.FUNCTIONS -> false
    }

    val topTitleRes = when (uiState.selectedTab) {
        BlueCleanTab.CLEAN -> R.string.app_name
        BlueCleanTab.DUPLICATES -> R.string.duplicates_screen_title
        BlueCleanTab.FUNCTIONS -> R.string.functions_page_title
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(topTitleRes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        FilledTonalButton(
                            onClick = { viewModel.setShowDonateDialog(true) },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("donate_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolunteerActivism,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_donate),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (uiState.selectedTab != BlueCleanTab.FUNCTIONS) {
                            IconButton(
                                onClick = {
                                    when (uiState.selectedTab) {
                                        BlueCleanTab.CLEAN -> viewModel.refreshPermissionsAndScan()
                                        BlueCleanTab.DUPLICATES -> duplicatesViewModel.scanDuplicates()
                                        BlueCleanTab.FUNCTIONS -> Unit
                                    }
                                },
                                enabled = !isRefreshing,
                                modifier = Modifier.testTag("refresh_scan_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    BlueCleanBottomBar(
                        selectedTab = uiState.selectedTab,
                        onTabSelected = { viewModel.onTabSelected(it) },
                    )
                }
            },
            floatingActionButtonPosition = FabPosition.Center,
            floatingActionButton = {
                if (uiState.selectedTab == BlueCleanTab.CLEAN) {
                    FloatingActionButton(
                        onClick = {
                            if (!isBusy) {
                                viewModel.onBroomFabClick()
                            }
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 4.dp,
                            pressedElevation = 6.dp,
                        ),
                        modifier = Modifier.testTag("one_tap_clear_fab"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = stringResource(R.string.action_clear_fab_desc),
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    BlueCleanSideRail(
                        selectedTab = uiState.selectedTab,
                        onTabSelected = { viewModel.onTabSelected(it) },
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    AnimatedContent(
                        targetState = uiState.selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tabTransition",
                    ) { tab ->
                        when (tab) {
                            BlueCleanTab.CLEAN -> CleanAppsTabPage(
                                uiState = uiState,
                                onFreeRamClick = { viewModel.onFreeRamClick() },
                                onDismissCleanResult = { viewModel.dismissCleanResult() },
                                onCleanNowReminder = { viewModel.onBroomFabClick() },
                                onDismissReminder = { viewModel.dismissFiveDayReminderBanner() },
                                onFilterSelected = { viewModel.onFilterSelected(it) },
                                onOpenAppDetails = { packageName ->
                                    runCatching {
                                        context.startActivity(
                                            PermissionHelper.createAppDetailsIntent(packageName),
                                        )
                                    }
                                },
                            )

                            BlueCleanTab.DUPLICATES -> DuplicatesTabPage(
                                viewModel = duplicatesViewModel,
                            )

                            BlueCleanTab.FUNCTIONS -> AppFunctionsPage(
                                selectedSubTab = uiState.functionsSubTab,
                                onSubTabSelected = { viewModel.onFunctionsSubTabSelected(it) },
                                isBlackTheme = uiState.isBlackTheme,
                                onBlackThemeChange = { viewModel.setBlackTheme(it) },
                                selectedLanguage = uiState.appLanguage,
                                onLanguageSelected = { language ->
                                    if (viewModel.setAppLanguage(language)) {
                                        onLanguageChanged()
                                    }
                                },
                                onOpenDonate = { viewModel.setShowDonateDialog(true) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showPermissionsDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissPermissionsDialog() },
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.permissions_dialog_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.permissions_dialog_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    DialogPermissionRow(
                        title = stringResource(R.string.permission_accessibility_title),
                        subtitle = stringResource(R.string.permission_accessibility_desc),
                        isGranted = uiState.permissions.hasAccessibilityService,
                        actionLabel = stringResource(R.string.action_activate_permission),
                        onClick = { openAccessibilitySettings() },
                        testTag = "dialog_grant_accessibility_button",
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.dismissPermissionsDialog() },
                    modifier = Modifier.testTag("close_permissions_dialog_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_dismiss),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            },
        )
    }

    if (uiState.showDonateDialog) {
        DonateDialog(
            onDismiss = { viewModel.setShowDonateDialog(false) },
        )
    }

    val ramResult = uiState.ramCleanResult
    if (uiState.showRamClosingDialog && ramResult != null) {
        RamClosingDialog(
            result = ramResult,
            onDismiss = { viewModel.dismissRamClosingDialog() },
        )
    }
}

@Composable
fun BlueCleanBottomBar(
    selectedTab: BlueCleanTab,
    onTabSelected: (BlueCleanTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("main_bottom_navigation_bar"),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingNavTabItem(
                    selected = selectedTab == BlueCleanTab.CLEAN,
                    selectedIcon = Icons.Rounded.CleaningServices,
                    unselectedIcon = Icons.Outlined.CleaningServices,
                    label = stringResource(R.string.nav_tab_clean),
                    onClick = { onTabSelected(BlueCleanTab.CLEAN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_clean"),
                )
                FloatingNavTabItem(
                    selected = selectedTab == BlueCleanTab.DUPLICATES,
                    selectedIcon = Icons.Rounded.PhotoLibrary,
                    unselectedIcon = Icons.Outlined.PhotoLibrary,
                    label = stringResource(R.string.nav_tab_duplicates),
                    onClick = { onTabSelected(BlueCleanTab.DUPLICATES) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_duplicates"),
                )
                FloatingNavTabItem(
                    selected = selectedTab == BlueCleanTab.FUNCTIONS,
                    selectedIcon = Icons.Rounded.Info,
                    unselectedIcon = Icons.Outlined.Info,
                    label = stringResource(R.string.nav_tab_functions),
                    onClick = { onTabSelected(BlueCleanTab.FUNCTIONS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_functions"),
                )
            }
        }
    }
}

@Composable
private fun FloatingNavTabItem(
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        label = "navPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "navPillFg",
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = containerColor,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BlueCleanSideRail(
    selectedTab: BlueCleanTab,
    onTabSelected: (BlueCleanTab) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("main_navigation_rail"),
    ) {
        val railColors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        NavigationRailItem(
            selected = selectedTab == BlueCleanTab.CLEAN,
            onClick = { onTabSelected(BlueCleanTab.CLEAN) },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = stringResource(R.string.nav_tab_clean),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.nav_tab_clean),
                    maxLines = 1,
                    softWrap = false,
                )
            },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_clean"),
        )

        NavigationRailItem(
            selected = selectedTab == BlueCleanTab.DUPLICATES,
            onClick = { onTabSelected(BlueCleanTab.DUPLICATES) },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = stringResource(R.string.nav_tab_duplicates),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.nav_tab_duplicates),
                    maxLines = 1,
                    softWrap = false,
                )
            },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_duplicates"),
        )

        NavigationRailItem(
            selected = selectedTab == BlueCleanTab.FUNCTIONS,
            onClick = { onTabSelected(BlueCleanTab.FUNCTIONS) },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = stringResource(R.string.nav_tab_functions),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.nav_tab_functions),
                    maxLines = 1,
                    softWrap = false,
                )
            },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_functions"),
        )
    }
}

@Composable
private fun CleanAppsTabPage(
    uiState: CacheCleanerUiState,
    onFreeRamClick: () -> Unit,
    onDismissCleanResult: () -> Unit,
    onCleanNowReminder: () -> Unit,
    onDismissReminder: () -> Unit,
    onFilterSelected: (AppFilter) -> Unit,
    onOpenAppDetails: (String) -> Unit,
) {
    val displayedApps = uiState.filteredApps

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .testTag("main_apps_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero_summary") {
            StorageHeroCard(
                summary = uiState.storageSummary,
                selectedAppsCount = displayedApps.size,
                isScanning = uiState.isScanning,
                isCleaning = uiState.isCleaning,
                cleaningStatusText = uiState.cleaningStatusText,
                onFreeRamClick = onFreeRamClick,
            )
        }

        item(key = "result") {
            CleanResultCard(
                result = uiState.cleanResult,
                onDismiss = onDismissCleanResult,
            )
        }

        if (uiState.showFiveDayReminderBanner && uiState.cleanResult == null) {
            item(key = "five_day_reminder") {
                FiveDayReminderBanner(
                    onCleanNow = onCleanNowReminder,
                    onDismiss = onDismissReminder,
                )
            }
        }

        item(key = "apps_header_and_filters") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.apps_title_format, displayedApps.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = uiState.selectedFilter == AppFilter.USER_DOWNLOADED,
                        onClick = { onFilterSelected(AppFilter.USER_DOWNLOADED) },
                        label = {
                            Text(
                                text = stringResource(R.string.filter_downloaded),
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        modifier = Modifier.testTag("filter_downloaded_chip"),
                    )
                    FilterChip(
                        selected = uiState.selectedFilter == AppFilter.SYSTEM_NON_CRITICAL,
                        onClick = { onFilterSelected(AppFilter.SYSTEM_NON_CRITICAL) },
                        label = {
                            Text(
                                text = stringResource(R.string.filter_system_minor),
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        modifier = Modifier.testTag("filter_system_chip"),
                    )
                    FilterChip(
                        selected = uiState.selectedFilter == AppFilter.ALL,
                        onClick = { onFilterSelected(AppFilter.ALL) },
                        label = {
                            Text(
                                text = stringResource(R.string.filter_all),
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        modifier = Modifier.testTag("filter_all_chip"),
                    )
                }
            }
        }

        if (displayedApps.isEmpty() && !uiState.isScanning) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.empty_apps_title),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.empty_apps_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            items(
                items = displayedApps,
                key = { it.packageName },
            ) { app ->
                AppCacheListItem(
                    app = app,
                    onClick = { onOpenAppDetails(app.packageName) },
                )
            }
        }
    }
}

@Composable
private fun DialogPermissionRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isGranted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = stringResource(R.string.permission_granted_badge),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        } else {
            FilledTonalButton(
                onClick = onClick,
                modifier = Modifier.testTag(testTag),
            ) {
                Text(
                    text = actionLabel,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun FiveDayReminderBanner(
    onCleanNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("five_day_reminder_banner"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.reminder_banner_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.reminder_banner_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_reminder_banner_button"),
                ) {
                    Text(
                        text = stringResource(R.string.reminder_banner_action_later),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onCleanNow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("clean_now_reminder_button"),
                ) {
                    Text(
                        text = stringResource(R.string.reminder_banner_action_clean),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
