package com.example.smartsmsfilter.ui

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartsmsfilter.data.AppLanguage
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.filter.AddressNormalizer
import com.example.smartsmsfilter.filter.SenderOverride
import com.example.smartsmsfilter.notify.MessageNotifier
import com.example.smartsmsfilter.sms.BlockedNumbers
import com.example.smartsmsfilter.sms.ContactsRepository
import com.example.smartsmsfilter.sms.SmsRepository
import com.example.smartsmsfilter.sms.ThreadSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SearchQuickFilter {
    ALL,
    UNREAD,
    VOUCHERS,
    LINKS,
    OTP,
    CONTACTS;

    fun localizedLabel(s: AppStrings): String = when (this) {
        ALL -> s.filterAll
        UNREAD -> s.filterUnread
        VOUCHERS -> s.filterVouchers
        LINKS -> s.filterLinks
        OTP -> s.filterOtp
        CONTACTS -> s.filterContacts
    }
}

@Composable
fun OnboardingScreen(onSetDefault: () -> Unit) {
    val s = LocalAppStrings.current
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(s.appName, style = MaterialTheme.typography.headlineLarge)
            Text(s.onboardingDesc, style = MaterialTheme.typography.bodyLarge)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.beforeYouSwitch, style = MaterialTheme.typography.titleMedium)
                    }
                    Text("• RCS chat isn't available to third-party apps. While this app is default, chats go over SMS and your RCS conversations stay in Google Messages.")
                    Text("• MMS (pictures and group MMS) isn't supported yet.")
                    Text("• ${s.blockDialogBody}")
                    Text("• Your messages stay in the phone's shared storage. You can switch back any time in Settings → Apps → Default apps → SMS app.")
                }
            }
            Button(onClick = onSetDefault, modifier = Modifier.fillMaxWidth()) {
                Text(s.setAsDefaultSms)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ThreadListScreen(
    vm: MainViewModel,
    onOpenThread: (ThreadSummary) -> Unit,
    onOpenProfile: (ThreadSummary) -> Unit,
    onOpenPromotions: () -> Unit,
    onOpenVouchers: () -> Unit,
    onNewChat: () -> Unit,
    onBlocked: () -> Unit,
    onAppearance: () -> Unit,
    onFilterStudio: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    val vouchers by vm.vouchers.collectAsState()
    val drafts by FilterPreferences.drafts.collectAsState()
    val storedZoom by FilterPreferences.uiZoomScale.collectAsState()
    val swipeEnabled by FilterPreferences.swipeActionsEnabled.collectAsState()

    var liveZoom by remember(storedZoom) { mutableFloatStateOf(storedZoom) }
    var isPinching by remember { mutableStateOf(false) }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var quickFilter by remember { mutableStateOf(SearchQuickFilter.ALL) }
    var menuOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ThreadSummary?>(null) }
    var blockTarget by remember { mutableStateOf<ThreadSummary?>(null) }
    var promoConfirmTarget by remember { mutableStateOf<ThreadSummary?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val unreadPromo = state.promotions.count { it.unread }
    val totalPromo = state.promotions.size
    val validVouchers = remember(vouchers) {
        val now = System.currentTimeMillis()
        vouchers.count { it.validUntilMillis != null && it.validUntilMillis >= now }
    }

    val rows = remember(state.personal, query, searchOpen, quickFilter) {
        val base = if (!searchOpen) state.personal else {
            when (quickFilter) {
                SearchQuickFilter.ALL -> state.personal
                SearchQuickFilter.UNREAD -> state.personal.filter { it.unread }
                SearchQuickFilter.VOUCHERS -> state.personal.filter { it.voucherCode != null }
                SearchQuickFilter.LINKS -> state.personal.filter { it.hasLink }
                SearchQuickFilter.OTP -> state.personal.filter { it.hasOtp }
                SearchQuickFilter.CONTACTS -> state.personal.filter { it.isContact }
            }
        }
        if (query.isBlank()) base else base.filter {
            it.displayName.contains(query, true) ||
                it.snippet.contains(query, true) ||
                it.addresses.any { a -> a.contains(query, true) }
        }
    }

    fun markRead(t: ThreadSummary) {
        scope.launch(Dispatchers.IO) {
            SmsRepository.markThreadRead(context, t.threadId)
            MessageNotifier.cancel(context, t.threadId)
            vm.refresh()
        }
    }

    fun moveToPromotions(t: ThreadSummary) {
        val primary = t.addresses.firstOrNull().orEmpty()
        if (primary.isNotBlank()) {
            val prevOverride = FilterPreferences.overrideFor(primary)
            MlRepository.train(primary, t.snippet, isPromo = true)
            FilterPreferences.setOverride(primary, SenderOverride.ALWAYS_PROMO)
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = s.movedToPromoToast.format(t.displayName),
                    actionLabel = s.undo,
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    FilterPreferences.setOverride(primary, prevOverride)
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    if (searchOpen) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text(s.searchMessages) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(s.appName, fontWeight = FontWeight.Medium)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) {
                            query = ""
                            quickFilter = SearchQuickFilter.ALL
                        }
                    }) {
                        Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, contentDescription = s.search)
                    }
                    VouchersTicketButton(
                        count = if (validVouchers > 0) validVouchers else vouchers.size,
                        hasValid = validVouchers > 0,
                        onClick = onOpenVouchers
                    )
                    PromotionsBellButton(
                        unreadCount = unreadPromo,
                        totalCount = totalPromo,
                        contentDescription = s.promotions,
                        onClick = onOpenPromotions
                    )
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = s.more)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(s.smartFilterAndMl) }, onClick = { menuOpen = false; onFilterStudio() })
                            DropdownMenuItem(text = { Text(s.themesFontsWallpapers) }, onClick = { menuOpen = false; onAppearance() })
                            DropdownMenuItem(text = { Text(s.markAllAsRead) }, onClick = {
                                menuOpen = false
                                state.personal.filter { it.unread }.forEach { markRead(it) }
                            })
                            DropdownMenuItem(text = { Text(s.spamAndBlocked) }, onClick = { menuOpen = false; onBlocked() })
                            DropdownMenuItem(text = { Text(s.settings) }, onClick = { menuOpen = false; onSettings() })
                            DropdownMenuItem(text = { Text(s.aboutApp) }, onClick = { menuOpen = false; onAbout() })
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewChat,
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = { ChatBubbleFabIcon(tint = MaterialTheme.colorScheme.onSecondaryContainer) },
                text = { Text(s.startChat) }
            )
        }
    ) { padding ->
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .pinchToZoom(
                    currentScale = liveZoom,
                    onScaleChange = {
                        isPinching = true
                        liveZoom = it
                    },
                    onScaleEnd = {
                        isPinching = false
                        FilterPreferences.setUiZoomScale(it)
                    }
                )
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    if (searchOpen) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(SearchQuickFilter.entries) { f ->
                                FilterChip(
                                    selected = quickFilter == f,
                                    onClick = { quickFilter = f },
                                    label = { Text(f.localizedLabel(s)) }
                                )
                            }
                        }
                    }
                    if (rows.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                if (state.loading) s.loading else s.noConversations,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)
                        ) {
                            items(rows, key = { it.threadId }, contentType = { "thread" }) { t ->
                                var rowMenu by remember { mutableStateOf(false) }
                                val dismissState = rememberSwipeToDismissBoxState(
                                    positionalThreshold = { totalDistance -> totalDistance * 0.55f },
                                    confirmValueChange = { target ->
                                        when (target) {
                                            SwipeToDismissBoxValue.StartToEnd -> {
                                                markRead(t)
                                                false
                                            }
                                            SwipeToDismissBoxValue.EndToStart -> {
                                                promoConfirmTarget = t
                                                false
                                            }
                                            SwipeToDismissBoxValue.Settled -> false
                                        }
                                    }
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = swipeEnabled && t.unread,
                                    enableDismissFromEndToStart = swipeEnabled,
                                    backgroundContent = {
                                        val dir = dismissState.dismissDirection
                                        val bg = when (dir) {
                                            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                                            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.tertiaryContainer
                                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                                        }
                                        val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                                        val label = when (dir) {
                                            SwipeToDismissBoxValue.StartToEnd -> s.markRead
                                            SwipeToDismissBoxValue.EndToStart -> s.moveToPromotionsQuestion
                                            SwipeToDismissBoxValue.Settled -> ""
                                        }
                                        Box(
                                            Modifier.fillMaxSize().background(bg).padding(horizontal = 24.dp),
                                            contentAlignment = align
                                        ) {
                                            if (label.isNotEmpty()) {
                                                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                ) {
                                    Box(Modifier.background(MaterialTheme.colorScheme.background)) {
                                        ThreadRow(
                                            t = t,
                                            zoomScale = liveZoom,
                                            draftText = drafts[t.threadId],
                                            onAvatarClick = { onOpenProfile(t) },
                                            modifier = Modifier.combinedClickable(
                                                onClick = { onOpenThread(t) },
                                                onLongClick = { rowMenu = true }
                                            )
                                        )
                                        if (rowMenu) {
                                            DropdownMenu(expanded = true, onDismissRequest = { rowMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(if (t.pinned) s.unpin else s.pinToTop) },
                                                    onClick = {
                                                        rowMenu = false
                                                        FilterPreferences.togglePin(t.threadId)
                                                    }
                                                )
                                                if (t.unread) {
                                                    DropdownMenuItem(
                                                        text = { Text(s.markRead) },
                                                        onClick = { rowMenu = false; markRead(t) }
                                                    )
                                                }
                                                val primary = t.addresses.firstOrNull().orEmpty()
                                                if (primary.isNotBlank()) {
                                                    DropdownMenuItem(
                                                        text = { Text(s.moveToPromotionsAction) },
                                                        onClick = {
                                                            rowMenu = false
                                                            moveToPromotions(t)
                                                        }
                                                    )
                                                }
                                                if (t.addresses.size == 1) {
                                                    DropdownMenuItem(
                                                        text = { Text(s.block) },
                                                        onClick = { rowMenu = false; blockTarget = t }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text(s.delete) },
                                                    onClick = { rowMenu = false; deleteTarget = t }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                ZoomIndicatorPill(
                    scale = liveZoom,
                    visible = isPinching,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                )
            }
        }
    }

    ThreadDialogs(
        deleteTarget = deleteTarget,
        onDismissDelete = { deleteTarget = null },
        onConfirmDelete = { t ->
            deleteTarget = null
            scope.launch(Dispatchers.IO) { SmsRepository.deleteThread(context, t.threadId); vm.refresh() }
        },
        blockTarget = blockTarget,
        onDismissBlock = { blockTarget = null },
        onConfirmBlock = { t ->
            blockTarget = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { BlockedNumbers.block(context, t.addresses.first()) }
                if (!ok) Toast.makeText(
                    context,
                    "Couldn't block. Make sure Messages is the default SMS app.",
                    Toast.LENGTH_LONG
                ).show()
                vm.refresh()
            }
        }
    )

    promoConfirmTarget?.let { t ->
        AlertDialog(
            onDismissRequest = { promoConfirmTarget = null },
            title = { Text(s.moveToPromotionsQuestion) },
            text = { Text(s.moveToPromoConfirmBody.format(t.displayName)) },
            confirmButton = {
                TextButton(onClick = {
                    val target = t
                    promoConfirmTarget = null
                    moveToPromotions(target)
                }) { Text(s.move) }
            },
            dismissButton = {
                TextButton(onClick = { promoConfirmTarget = null }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun VouchersTicketButton(
    count: Int,
    hasValid: Boolean = false,
    onClick: () -> Unit
) {
    val tint = MaterialTheme.colorScheme.onSurface
    val ringColor = MaterialTheme.colorScheme.surfaceContainerLow
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) {
            VoucherTicketIcon(tint = tint)
        }
        if (count > 0) {
            val badgeText = if (count > 99) "99+" else count.toString()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(if (hasValid) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, ringColor, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = if (hasValid) Color.White else MaterialTheme.colorScheme.onPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PromotionsBellButton(
    unreadCount: Int,
    totalCount: Int,
    contentDescription: String = "Promotions",
    onClick: () -> Unit
) {
    val ringColor = MaterialTheme.colorScheme.surfaceContainerLow
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) {
            Icon(Icons.Filled.Notifications, contentDescription = contentDescription)
        }
        if (unreadCount > 0) {
            val badgeText = if (unreadCount > 99) "99+" else unreadCount.toString()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE53935))
                    .border(1.5.dp, ringColor, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        } else if (totalCount > 0) {
            val badgeText = if (totalCount > 99) "99+" else totalCount.toString()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .border(1.5.dp, ringColor, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PromotionsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenThread: (ThreadSummary) -> Unit,
    onOpenProfile: (ThreadSummary) -> Unit,
    onFilterStudio: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    val drafts by FilterPreferences.drafts.collectAsState()
    val storedZoom by FilterPreferences.uiZoomScale.collectAsState()
    val swipeEnabled by FilterPreferences.swipeActionsEnabled.collectAsState()
    var liveZoom by remember(storedZoom) { mutableFloatStateOf(storedZoom) }
    var isPinching by remember { mutableStateOf(false) }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ThreadSummary?>(null) }
    var blockTarget by remember { mutableStateOf<ThreadSummary?>(null) }
    var personalConfirmTarget by remember { mutableStateOf<ThreadSummary?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val rows = if (query.isBlank()) state.promotions else state.promotions.filter {
        it.displayName.contains(query, true) || it.snippet.contains(query, true) ||
            it.addresses.any { a -> a.contains(query, true) }
    }

    fun markRead(t: ThreadSummary) {
        scope.launch(Dispatchers.IO) {
            SmsRepository.markThreadRead(context, t.threadId)
            MessageNotifier.cancel(context, t.threadId)
            vm.refresh()
        }
    }

    fun moveToPersonal(t: ThreadSummary) {
        val primary = t.addresses.firstOrNull().orEmpty()
        if (primary.isNotBlank()) {
            val prevOverride = FilterPreferences.overrideFor(primary)
            MlRepository.train(primary, t.snippet, isPromo = false)
            FilterPreferences.setOverride(primary, SenderOverride.ALWAYS_ALLOW)
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = s.movedToPersonalToast.format(t.displayName),
                    actionLabel = s.undo,
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    FilterPreferences.setOverride(primary, prevOverride)
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    if (searchOpen) {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            singleLine = true, placeholder = { Text(s.searchPromotions) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else Text(s.promotions)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                    }
                },
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }) {
                        Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, contentDescription = s.search)
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = s.more)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(s.markAllAsRead) }, onClick = {
                                menuOpen = false
                                state.promotions.filter { it.unread }.forEach { markRead(it) }
                            })
                            DropdownMenuItem(text = { Text(s.smartFilterAndMl) }, onClick = {
                                menuOpen = false
                                onFilterStudio()
                            })
                        }
                    }
                }
            )
        }
    ) { padding ->
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .pinchToZoom(
                    currentScale = liveZoom,
                    onScaleChange = {
                        isPinching = true
                        liveZoom = it
                    },
                    onScaleEnd = {
                        isPinching = false
                        FilterPreferences.setUiZoomScale(it)
                    }
                )
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Text(
                        s.promoBannerSuffix.format(state.promotions.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                    if (rows.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                s.noPromos,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(rows, key = { it.threadId }, contentType = { "thread" }) { t ->
                                var rowMenu by remember { mutableStateOf(false) }
                                val dismissState = rememberSwipeToDismissBoxState(
                                    positionalThreshold = { totalDistance -> totalDistance * 0.55f },
                                    confirmValueChange = { target ->
                                        when (target) {
                                            SwipeToDismissBoxValue.StartToEnd -> {
                                                markRead(t)
                                                false
                                            }
                                            SwipeToDismissBoxValue.EndToStart -> {
                                                personalConfirmTarget = t
                                                false
                                            }
                                            SwipeToDismissBoxValue.Settled -> false
                                        }
                                    }
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = swipeEnabled && t.unread,
                                    enableDismissFromEndToStart = swipeEnabled,
                                    backgroundContent = {
                                        val dir = dismissState.dismissDirection
                                        val bg = when (dir) {
                                            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                                            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.secondaryContainer
                                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                                        }
                                        val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                                        val label = when (dir) {
                                            SwipeToDismissBoxValue.StartToEnd -> s.markRead
                                            SwipeToDismissBoxValue.EndToStart -> s.moveToPersonalQuestion
                                            SwipeToDismissBoxValue.Settled -> ""
                                        }
                                        Box(
                                            Modifier.fillMaxSize().background(bg).padding(horizontal = 24.dp),
                                            contentAlignment = align
                                        ) {
                                            if (label.isNotEmpty()) {
                                                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                ) {
                                    Box(Modifier.background(MaterialTheme.colorScheme.background)) {
                                        ThreadRow(
                                            t = t,
                                            zoomScale = liveZoom,
                                            draftText = drafts[t.threadId],
                                            onAvatarClick = { onOpenProfile(t) },
                                            modifier = Modifier.combinedClickable(
                                                onClick = { onOpenThread(t) },
                                                onLongClick = { rowMenu = true }
                                            )
                                        )
                                        if (rowMenu) {
                                            DropdownMenu(expanded = true, onDismissRequest = { rowMenu = false }) {
                                                val primary = t.addresses.firstOrNull().orEmpty()
                                                if (primary.isNotBlank()) {
                                                    DropdownMenuItem(
                                                        text = { Text(s.moveToPersonalAction) },
                                                        onClick = {
                                                            rowMenu = false
                                                            moveToPersonal(t)
                                                        }
                                                    )
                                                }
                                                if (t.unread) {
                                                    DropdownMenuItem(
                                                        text = { Text(s.markRead) },
                                                        onClick = { rowMenu = false; markRead(t) }
                                                    )
                                                }
                                                if (t.addresses.size == 1) {
                                                    DropdownMenuItem(
                                                        text = { Text(s.block) },
                                                        onClick = { rowMenu = false; blockTarget = t }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text(s.delete) },
                                                    onClick = { rowMenu = false; deleteTarget = t }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                ZoomIndicatorPill(
                    scale = liveZoom,
                    visible = isPinching,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                )
            }
        }
    }

    ThreadDialogs(
        deleteTarget = deleteTarget,
        onDismissDelete = { deleteTarget = null },
        onConfirmDelete = { t ->
            deleteTarget = null
            scope.launch(Dispatchers.IO) { SmsRepository.deleteThread(context, t.threadId); vm.refresh() }
        },
        blockTarget = blockTarget,
        onDismissBlock = { blockTarget = null },
        onConfirmBlock = { t ->
            blockTarget = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { BlockedNumbers.block(context, t.addresses.first()) }
                if (!ok) Toast.makeText(
                    context,
                    "Couldn't block. Make sure Messages is the default SMS app.",
                    Toast.LENGTH_LONG
                ).show()
                vm.refresh()
            }
        }
    )

    personalConfirmTarget?.let { t ->
        AlertDialog(
            onDismissRequest = { personalConfirmTarget = null },
            title = { Text(s.moveToPersonalQuestion) },
            text = { Text(s.moveToPersonalConfirmBody.format(t.displayName)) },
            confirmButton = {
                TextButton(onClick = {
                    val target = t
                    personalConfirmTarget = null
                    moveToPersonal(target)
                }) { Text(s.move) }
            },
            dismissButton = {
                TextButton(onClick = { personalConfirmTarget = null }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun ThreadDialogs(
    deleteTarget: ThreadSummary?,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (ThreadSummary) -> Unit,
    blockTarget: ThreadSummary?,
    onDismissBlock: () -> Unit,
    onConfirmBlock: (ThreadSummary) -> Unit
) {
    val s = LocalAppStrings.current
    deleteTarget?.let { t ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text(s.deleteThreadTitle) },
            text = { Text(s.deleteThreadConfirmFmt.format(t.displayName)) },
            confirmButton = { TextButton(onClick = { onConfirmDelete(t) }) { Text(s.delete) } },
            dismissButton = { TextButton(onClick = onDismissDelete) { Text(s.cancel) } }
        )
    }
    blockTarget?.let { t ->
        AlertDialog(
            onDismissRequest = onDismissBlock,
            title = { Text(s.blockTitleFmt.format(t.displayName)) },
            text = { Text(s.blockDialogBody) },
            confirmButton = { TextButton(onClick = { onConfirmBlock(t) }) { Text(s.block) } },
            dismissButton = { TextButton(onClick = onDismissBlock) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun ThreadRow(
    t: ThreadSummary,
    zoomScale: Float = 1f,
    draftText: String? = null,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val effectiveLang = LocalEffectiveLanguage.current
    val isUiRtl = isRtlLanguage(effectiveLang)
    val isNumber = t.addresses.size == 1 && t.displayName == t.addresses.first()
    val avatarSize = (48f * zoomScale).coerceIn(36f, 68f).dp
    val titleSize = (16f * zoomScale).coerceIn(13f, 24f).sp
    val snippetSize = (14f * zoomScale).coerceIn(11f, 21f).sp
    val snippetLineHeight = (19f * zoomScale).coerceIn(15f, 27f).sp
    val timeSize = (12f * zoomScale).coerceIn(10f, 17f).sp

    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
        ) {
            Avatar(t.displayName, isNumber, size = avatarSize)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val titleIsPhoneOrNumeric = isNumber || t.displayName.trimStart().startsWith("+")
            Text(
                t.displayName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (isUiRtl) TextAlign.Right else TextAlign.Left,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = titleSize,
                    fontWeight = if (t.unread) FontWeight.Bold else FontWeight.Medium,
                    textDirection = if (titleIsPhoneOrNumeric) TextDirection.Ltr else TextDirection.Content
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
            val cleanSnippet = remember(t.snippet) {
                t.snippet.replace(Regex("\\s*[\\r\\n]+\\s*"), " ").trim()
            }
            // In LTR UI keep Google Messages flush-left preview; in RTL UI follow RTL start alignment.
            CompositionLocalProvider(LocalLayoutDirection provides if (isUiRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                if (!draftText.isNullOrBlank()) {
                    val errorColor = MaterialTheme.colorScheme.error
                    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
                    val annotated = buildAnnotatedString {
                        withStyle(SpanStyle(color = errorColor, fontWeight = FontWeight.SemiBold)) {
                            append(s.draftPrefix)
                        }
                        withStyle(SpanStyle(color = bodyColor)) {
                            append(draftText.replace(Regex("\\s*[\\r\\n]+\\s*"), " ").trim())
                        }
                    }
                    Text(
                        text = annotated,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (isUiRtl) TextAlign.Right else TextAlign.Left,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = snippetSize,
                            lineHeight = snippetLineHeight,
                            textDirection = TextDirection.Content
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = cleanSnippet,
                        maxLines = if (t.unread) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = snippetSize,
                        lineHeight = snippetLineHeight,
                        textAlign = if (isUiRtl) TextAlign.Right else TextAlign.Left,
                        fontWeight = if (t.unread) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (t.unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDirection = TextDirection.Content
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (t.pinned) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    formatThreadTime(t.date),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = timeSize,
                        fontWeight = if (t.unread) FontWeight.SemiBold else FontWeight.Normal,
                        textDirection = TextDirection.Ltr
                    ),
                    color = if (t.unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (t.unreadCount > 0) {
                val countText = if (t.unreadCount > 99) "99+" else t.unreadCount.toString()
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = countText,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(onBack: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        contacts = withContext(Dispatchers.IO) { ContactsRepository.loadPhoneContacts(context) }
    }
    val filtered = if (query.isBlank()) contacts else contacts.filter {
        it.first.contains(query, true) || it.second.contains(query)
    }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s.newConversation) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back) }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text(s.toNameOrNumber) },
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            LazyColumn(Modifier.fillMaxSize()) {
                if (looksLikeNumber(query) && query.count { it.isDigit() } >= 3) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(query.trim()) }.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(query, true)
                            Text(s.sendToFmt.format(query.trim()), style = MaterialTheme.typography.titleMedium)
                        }
                        HorizontalDivider()
                    }
                }
                items(filtered) { (name, number) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(number) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(name, false)
                        Column {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                number, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedScreen(vm: MainViewModel, onBack: () -> Unit, onOpenThread: (ThreadSummary) -> Unit) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    var numbers by remember { mutableStateOf<List<String>>(emptyList()) }
    suspend fun reload() { numbers = withContext(Dispatchers.IO) { BlockedNumbers.list(context) } }
    LaunchedEffect(state) { reload() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s.spamAndBlocked) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back) }
            }
        )
    }) { padding ->
        if (numbers.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(s.noBlockedNumbers, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(numbers) { n ->
                    val thread = state.blocked.firstOrNull { t ->
                        t.addresses.any { AddressNormalizer.same(it, n) }
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = thread != null) { thread?.let(onOpenThread) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Avatar(n, true)
                        Text(n, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { BlockedNumbers.unblock(context, n) }
                                if (!ok) Toast.makeText(context, "Couldn't unblock.", Toast.LENGTH_SHORT).show()
                                reload(); vm.refresh()
                            }
                        }) { Text(s.unblock) }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    isDefault: Boolean,
    onBack: () -> Unit,
    onAppearance: () -> Unit,
    onFilterStudio: () -> Unit,
    onChangeDefault: () -> Unit,
    onBlocked: () -> Unit,
    onAbout: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val effectiveLang = LocalEffectiveLanguage.current
    val selectedLang by FilterPreferences.appLanguage.collectAsState()
    val filter by FilterPreferences.filterEnabled.collectAsState()
    val delivery by FilterPreferences.deliveryReports.collectAsState()
    val linkPreviews by FilterPreferences.linkPreviewsEnabled.collectAsState()
    val swipeEnabled by FilterPreferences.swipeActionsEnabled.collectAsState()
    var langDialogOpen by remember { mutableStateOf(false) }

    val ignoringBattery = remember {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s.settings) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back) }
            }
        )
    }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Language selector card (System default or manual 8 languages)
            Card(
                modifier = Modifier.fillMaxWidth().clickable { langDialogOpen = true }
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(s.languageTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (selectedLang == AppLanguage.SYSTEM) "${s.systemDefaultLabel} · ${effectiveLang.nativeName}"
                            else selectedLang.nativeName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        effectiveLang.code.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.sortPromotionsTitle, style = MaterialTheme.typography.titleMedium)
                    Text(s.sortPromotionsSub, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = filter, onCheckedChange = { FilterPreferences.setFilterEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.swipeActionsTitle, style = MaterialTheme.typography.titleMedium)
                    Text(s.swipeActionsSub, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = swipeEnabled, onCheckedChange = { FilterPreferences.setSwipeActionsEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.autoLinkPreviewsTitle, style = MaterialTheme.typography.titleMedium)
                    Text(s.autoLinkPreviewsSub, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = linkPreviews, onCheckedChange = { FilterPreferences.setLinkPreviewsEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.deliveryReportsTitle, style = MaterialTheme.typography.titleMedium)
                    Text(s.deliveryReportsSub, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = delivery, onCheckedChange = { FilterPreferences.setDeliveryReports(it) })
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.bgCachingTitle, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (ignoringBattery) s.bgUnrestrictedSub else s.bgOptimizedSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (ignoringBattery) s.batterySettings else s.allowUnrestrictedBg)
                    }
                }
            }

            OutlinedButton(onClick = onAppearance, modifier = Modifier.fillMaxWidth()) {
                Text(s.themesFontsWallpapers)
            }
            OutlinedButton(onClick = onFilterStudio, modifier = Modifier.fillMaxWidth()) {
                Text(s.smartFilterAndMl)
            }
            Text(
                if (isDefault) s.defaultSmsActive else s.notDefaultSms,
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(onClick = onChangeDefault, modifier = Modifier.fillMaxWidth()) {
                Text(s.changeDefaultSmsApp)
            }
            OutlinedButton(onClick = onBlocked, modifier = Modifier.fillMaxWidth()) {
                Text(s.spamAndBlocked)
            }
            OutlinedButton(onClick = onAbout, modifier = Modifier.fillMaxWidth()) {
                Text(s.aboutApp)
            }
        }
    }

    if (langDialogOpen) {
        AlertDialog(
            onDismissRequest = { langDialogOpen = false },
            title = { Text(s.languageDialogTitle) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppLanguage.entries.forEach { lang ->
                        val isSelected = selectedLang == lang
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    FilterPreferences.setAppLanguage(lang)
                                    langDialogOpen = false
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (lang == AppLanguage.SYSTEM) s.systemDefaultLabel else lang.nativeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (lang == AppLanguage.SYSTEM) s.followPhoneLanguage else lang.englishName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (lang != AppLanguage.entries.last()) HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { langDialogOpen = false }) { Text(s.close) }
            }
        )
    }
}
