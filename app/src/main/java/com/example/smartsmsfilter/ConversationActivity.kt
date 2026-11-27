package com.example.smartsmsfilter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony
import android.telephony.SmsMessage
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartsmsfilter.data.ChatBgStyle
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.filter.FilterEngine
import com.example.smartsmsfilter.sms.ChatMessage
import com.example.smartsmsfilter.sms.SimInfo
import com.example.smartsmsfilter.sms.SmsRepository
import com.example.smartsmsfilter.sms.SmsSender
import com.example.smartsmsfilter.ui.Avatar
import com.example.smartsmsfilter.ui.ChatBackgroundLayer
import com.example.smartsmsfilter.ui.ConversationViewModel
import com.example.smartsmsfilter.ui.LinkPreviewSection
import com.example.smartsmsfilter.ui.LocalAppStrings
import com.example.smartsmsfilter.ui.MessageUiItem
import com.example.smartsmsfilter.ui.SenderProfileScreen
import com.example.smartsmsfilter.ui.SmartSmsFilterTheme
import com.example.smartsmsfilter.ui.TrainPatternDialog
import com.example.smartsmsfilter.ui.ZoomIndicatorPill
import com.example.smartsmsfilter.ui.formatFullTimestamp
import com.example.smartsmsfilter.ui.isRtlText
import com.example.smartsmsfilter.ui.pinchToZoom
import com.example.smartsmsfilter.ui.simSlotColor
import com.example.smartsmsfilter.ui.simSlotNumber
import kotlinx.coroutines.launch

private val HIGHLIGHT_URL_REGEX = Regex(
    "(?:https?://[^\\s<>\"'\\)\\]]+|www\\.[^\\s<>\"'\\)\\]]+|\\b[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)*\\.(?:ir|com|net|org|co|me|io|ly|shop|app|ink|link|cc|to|host)(?:/[^\\s<>\"'\\)\\]]*)?)",
    RegexOption.IGNORE_CASE
)

class ConversationActivity : ComponentActivity() {
    companion object {
        @Volatile
        var visibleThreadId: Long? = null
    }

    private val vm: ConversationViewModel by viewModels()
    private val isDefault = mutableStateOf(false)
    private val isResumedState = mutableStateOf(false)

    private fun checkDefault() {
        isDefault.value = SmsRepository.isDefaultSmsApp(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        checkDefault()
        vm.resolve(intent)
        setContent {
            SmartSmsFilterTheme {
                Surface(Modifier.fillMaxSize()) {
                    ConversationScreen()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.resolve(intent)
    }

    override fun onResume() {
        super.onResume()
        isResumedState.value = true
        checkDefault()
        vm.refreshSims()
        vm.refreshTitle()
        visibleThreadId = vm.state.value.threadId.takeIf { it > 0 }
    }

    override fun onPause() {
        super.onPause()
        isResumedState.value = false
        visibleThreadId = null
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ConversationScreen() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val s = LocalAppStrings.current
        val default by isDefault
        val resumed by isResumedState
        val state by vm.state.collectAsState()
        val prefill by vm.prefill.collectAsState()
        val sims by vm.sims.collectAsState()

        val bgStyle by FilterPreferences.chatBgStyle.collectAsState()
        val customBgPath by FilterPreferences.customBgPath.collectAsState()
        val bgDimAlpha by FilterPreferences.bgDimAlpha.collectAsState()
        val storedZoom by FilterPreferences.uiZoomScale.collectAsState()
        val mlVersion by MlRepository.version.collectAsState()
        val pinnedThreads by FilterPreferences.pinnedThreads.collectAsState()

        var liveZoom by remember(storedZoom) { mutableFloatStateOf(storedZoom) }
        var isPinching by remember { mutableStateOf(false) }

        LaunchedEffect(state.threadId, resumed) {
            if (resumed) {
                visibleThreadId = state.threadId.takeIf { it > 0 }
            }
        }

        if (!default) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Messages") },
                        navigationIcon = {
                            IconButton(onClick = { finish() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    )
                }
            ) { padding ->
                Column(
                    Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Messages must be your default SMS app to view and send messages.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(onClick = {
                        startActivity(
                            Intent(context, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        finish()
                    }) {
                        Text("Open setup")
                    }
                }
            }
            return
        }

        var menuOpen by remember { mutableStateOf(false) }
        var showProfile by remember { mutableStateOf(false) }
        var chatSearchOpen by remember { mutableStateOf(false) }
        var chatSearchQuery by remember { mutableStateOf("") }
        var activeMatchIndex by remember { mutableIntStateOf(0) }

        var blockDialog by remember { mutableStateOf(false) }
        var alsoDelete by remember { mutableStateOf(false) }
        var deleteThreadDialog by remember { mutableStateOf(false) }
        var deleteMsgTarget by remember { mutableStateOf<ChatMessage?>(null) }
        var trainTarget by remember { mutableStateOf<ChatMessage?>(null) }
        var infoTarget by remember { mutableStateOf<ChatMessage?>(null) }

        BackHandler(enabled = showProfile || chatSearchOpen) {
            if (showProfile) showProfile = false
            else if (chatSearchOpen) {
                chatSearchOpen = false
                chatSearchQuery = ""
            }
        }

        if (showProfile) {
            SenderProfileScreen(
                threadId = state.threadId,
                addresses = state.addresses,
                displayName = state.title,
                latestBody = state.messages.lastOrNull()?.body.orEmpty(),
                isBlocked = state.blocked,
                isPromo = state.isPromo,
                isPinned = pinnedThreads.contains(state.threadId),
                onBack = { showProfile = false },
                onCall = { number ->
                    runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) }
                },
                onToggleBlock = { alsoDel ->
                    val ok = if (state.blocked) vm.unblock() else vm.block()
                    if (ok && alsoDel && state.threadId > 0) {
                        vm.deleteThread()
                        finish()
                    }
                    ok
                },
                onDeleteThread = {
                    if (state.threadId > 0) {
                        vm.deleteThread()
                        finish()
                    }
                },
                onTogglePromo = { vm.setPromo(!state.isPromo) },
                onTogglePin = {
                    if (state.threadId > 0) FilterPreferences.togglePin(state.threadId)
                },
                onContactChanged = { vm.refreshTitle() }
            )
            return
        }

        var draft by remember { mutableStateOf("") }
        var draftLoadedThreadId by remember { mutableStateOf(-1L) }
        LaunchedEffect(state.threadId, prefill) {
            if (prefill.isNotEmpty() && draft.isEmpty()) {
                draft = prefill
            } else if (state.threadId > 0 && draftLoadedThreadId != state.threadId) {
                draftLoadedThreadId = state.threadId
                val savedDraft = FilterPreferences.drafts.value[state.threadId]
                if (!savedDraft.isNullOrEmpty() && draft.isEmpty()) {
                    draft = savedDraft
                }
            }
        }

        var simIndex by remember { mutableIntStateOf(0) }
        LaunchedEffect(sims, state.messages) {
            if (sims.isNotEmpty()) {
                val msgSubId = state.messages.lastOrNull { it.subId >= 0 }?.subId
                val defSubId = SmsSender.defaultSubId()
                val preferred = sims.indexOfFirst { it.subId == msgSubId }
                    .takeIf { it >= 0 }
                    ?: sims.indexOfFirst { it.subId == defSubId }.takeIf { it >= 0 }
                    ?: 0
                simIndex = preferred
            }
        }
        val selectedSubId = sims.getOrNull(simIndex)?.subId ?: SmsSender.defaultSubId()

        val listState = rememberLazyListState()
        val uiItems = state.uiItems
        var highlightedMsgId by remember(state.threadId, state.highlightMessageId) {
            mutableStateOf(state.highlightMessageId)
        }
        var didScrollToHighlight by remember(state.threadId, state.highlightMessageId) {
            mutableStateOf(false)
        }
        LaunchedEffect(uiItems, highlightedMsgId, didScrollToHighlight) {
            val targetId = highlightedMsgId ?: return@LaunchedEffect
            if (didScrollToHighlight || uiItems.isEmpty()) return@LaunchedEffect
            val targetIndex = uiItems.indexOfFirst { !it.msg.isMms && it.msg.id == targetId }
            if (targetIndex >= 0) {
                didScrollToHighlight = true
                listState.animateScrollToItem((targetIndex - 1).coerceAtLeast(0))
            }
        }
        val matchIndices = remember(uiItems, chatSearchOpen, chatSearchQuery) {
            if (!chatSearchOpen || chatSearchQuery.isBlank()) emptyList()
            else uiItems.indices.filter { uiItems[it].msg.body.contains(chatSearchQuery, ignoreCase = true) }
        }
        LaunchedEffect(chatSearchOpen) {
            if (chatSearchOpen) vm.ensureSearchLoaded()
        }
        LaunchedEffect(matchIndices) {
            activeMatchIndex = 0
            if (matchIndices.isNotEmpty()) {
                listState.animateScrollToItem(matchIndices[0])
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showProfile = true }
                                .padding(vertical = 4.dp)
                        ) {
                            Avatar(
                                name = state.title.ifBlank { state.primary },
                                isNumber = !state.isGroup && state.title == state.primary,
                                size = 34.dp
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    state.title.ifBlank { "Conversation" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        textDirection = if ((!state.isGroup && state.title == state.primary) || state.title.trimStart().startsWith("+")) {
                                            TextDirection.Ltr
                                        } else {
                                            TextDirection.Content
                                        }
                                    )
                                )
                                if (!state.isGroup && state.primary.isNotBlank() && state.title != state.primary) {
                                    Text(
                                        state.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDirection = TextDirection.Ltr
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                        }
                    },
                    actions = {
                        if (!state.isGroup && state.primary.isNotBlank()) {
                            IconButton(onClick = {
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${state.primary}")))
                                }
                            }) {
                                Icon(Icons.Filled.Call, contentDescription = s.callLabel)
                            }
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = s.more)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(s.searchInChat) },
                                    onClick = {
                                        menuOpen = false
                                        chatSearchOpen = true
                                    }
                                )
                                if (!state.isGroup && state.primary.isNotBlank()) {
                                    if (state.blocked) {
                                        DropdownMenuItem(
                                            text = { Text(s.unblock) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    if (!vm.unblock()) {
                                                        Toast.makeText(context, "Couldn't unblock.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text(s.block) },
                                            onClick = {
                                                menuOpen = false
                                                alsoDelete = false
                                                blockDialog = true
                                            }
                                        )
                                    }
                                }
                                if (state.primary.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (state.isPromo) s.moveToPersonal else s.moveToPromotions)
                                        },
                                        onClick = {
                                            menuOpen = false
                                            vm.setPromo(!state.isPromo)
                                        }
                                    )
                                }
                                if (state.threadId > 0) {
                                    DropdownMenuItem(
                                        text = { Text(s.deleteThreadTitle.trimEnd('?', '؟')) },
                                        onClick = {
                                            menuOpen = false
                                            deleteThreadDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
            ) {
                if (chatSearchOpen) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedTextField(
                                value = chatSearchQuery,
                                onValueChange = { chatSearchQuery = it },
                                placeholder = { Text(s.searchInChatHint) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (matchIndices.isEmpty()) "0" else "${activeMatchIndex + 1}/${matchIndices.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                enabled = matchIndices.isNotEmpty(),
                                onClick = {
                                    val next = (activeMatchIndex + 1) % matchIndices.size
                                    activeMatchIndex = next
                                    scope.launch { listState.animateScrollToItem(matchIndices[next]) }
                                }
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Older match")
                            }
                            IconButton(
                                enabled = matchIndices.isNotEmpty(),
                                onClick = {
                                    val prev = if (activeMatchIndex == 0) matchIndices.lastIndex else activeMatchIndex - 1
                                    activeMatchIndex = prev
                                    scope.launch { listState.animateScrollToItem(matchIndices[prev]) }
                                }
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Newer match")
                            }
                            IconButton(onClick = {
                                chatSearchOpen = false
                                chatSearchQuery = ""
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close search")
                            }
                        }
                    }
                }

                if (state.blocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                s.youBlockedNumber,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            OutlinedButton(onClick = {
                                scope.launch {
                                    if (!vm.unblock()) {
                                        Toast.makeText(context, "Couldn't unblock.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) {
                                Text(s.unblock)
                            }
                        }
                    }
                }

                val activeMsgIndex = matchIndices.getOrNull(activeMatchIndex)
                val onCopyMsg = remember<(ChatMessage) -> Unit> {
                    { m ->
                        copyToClipboard(context, "SMS", m.body)
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                }
                val onCopyCode = remember<(String, String) -> Unit> {
                    { label, code ->
                        copyToClipboard(context, label, code)
                        Toast.makeText(context, "Copied $code", Toast.LENGTH_SHORT).show()
                    }
                }
                val onOpenUrl = remember<(String) -> Unit> {
                    { url ->
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure {
                            Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                ConversationMessageList(
                    uiItems = uiItems,
                    resolved = state.resolved,
                    isGroup = state.isGroup,
                    sims = sims,
                    allowLinkFetch = !state.blocked,
                    activeMsgIndex = activeMsgIndex,
                    highlightedMsgId = highlightedMsgId,
                    onClearHighlight = { highlightedMsgId = null },
                    listState = listState,
                    hasMore = state.hasMore,
                    loadingMore = state.loadingMore,
                    onLoadMore = vm::loadMore,
                    bgStyle = bgStyle,
                    customBgPath = customBgPath,
                    bgDimAlpha = bgDimAlpha,
                    liveZoom = liveZoom,
                    isPinching = isPinching,
                    onScaleChange = {
                        isPinching = true
                        liveZoom = it
                    },
                    onScaleEnd = {
                        isPinching = false
                        FilterPreferences.setUiZoomScale(it)
                    },
                    onRetry = vm::retry,
                    onCopy = onCopyMsg,
                    onCopyCode = onCopyCode,
                    onOpenUrl = onOpenUrl,
                    onTrainPattern = { trainTarget = it },
                    onDetails = { infoTarget = it },
                    onDelete = { deleteMsgTarget = it },
                    noMessagesLabel = s.noMessagesYet,
                    loadingLabel = s.loading,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                if (state.isGroup) {
                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Replying to group conversations isn't supported yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        )
                    }
                } else if (!state.blocked) {
                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), modifier = Modifier.fillMaxWidth()) {
                        PillComposer(
                            draft = draft,
                            zoomScale = liveZoom,
                            onDraftChange = {
                                draft = it
                                if (state.threadId > 0) FilterPreferences.setDraft(state.threadId, it)
                            },
                            sims = sims,
                            simIndex = simIndex,
                            onSimClick = {
                                if (sims.size > 1) {
                                    val nextIdx = (simIndex + 1) % sims.size
                                    simIndex = nextIdx
                                    val nextSim = sims[nextIdx]
                                    Toast.makeText(
                                        context,
                                        "SIM ${nextSim.slot + 1} · ${nextSim.operatorName}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else if (sims.size == 1) {
                                    val only = sims.first()
                                    Toast.makeText(
                                        context,
                                        "SIM ${only.slot + 1} · ${only.operatorName}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onSend = {
                                val text = draft.trim()
                                if (text.isNotEmpty()) {
                                    vm.send(text, selectedSubId)
                                    draft = ""
                                    if (state.threadId > 0) FilterPreferences.setDraft(state.threadId, "")
                                }
                            }
                        )
                    }
                }
            }
        }

        if (blockDialog) {
            AlertDialog(
                onDismissRequest = { blockDialog = false },
                title = { Text(s.blockTitleFmt.format(state.title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.blockDialogBody)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = alsoDelete, onCheckedChange = { alsoDelete = it })
                            Spacer(Modifier.width(4.dp))
                            Text(s.alsoDeleteConversation)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val deleteToo = alsoDelete
                        blockDialog = false
                        scope.launch {
                            val ok = vm.block()
                            if (!ok) {
                                Toast.makeText(
                                    context,
                                    "Couldn't block. Make sure ${s.appName} is the default SMS app.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else if (deleteToo && state.threadId > 0) {
                                vm.deleteThread()
                                finish()
                            }
                        }
                    }) { Text(s.block) }
                },
                dismissButton = {
                    TextButton(onClick = { blockDialog = false }) { Text(s.cancel) }
                }
            )
        }

        if (deleteThreadDialog) {
            AlertDialog(
                onDismissRequest = { deleteThreadDialog = false },
                title = { Text(s.deleteThreadTitle) },
                text = { Text(s.deleteThreadConfirmFmt.format(state.title)) },
                confirmButton = {
                    TextButton(onClick = {
                        deleteThreadDialog = false
                        scope.launch {
                            vm.deleteThread()
                            finish()
                        }
                    }) { Text(s.delete) }
                },
                dismissButton = {
                    TextButton(onClick = { deleteThreadDialog = false }) { Text(s.cancel) }
                }
            )
        }

        deleteMsgTarget?.let { msg ->
            AlertDialog(
                onDismissRequest = { deleteMsgTarget = null },
                title = { Text(s.deleteMessageTitle) },
                text = { Text(s.deleteMessageBody) },
                confirmButton = {
                    TextButton(onClick = {
                        deleteMsgTarget = null
                        vm.deleteMessage(msg)
                    }) { Text(s.delete) }
                },
                dismissButton = {
                    TextButton(onClick = { deleteMsgTarget = null }) { Text(s.cancel) }
                }
            )
        }

        trainTarget?.let { msg ->
            TrainPatternDialog(
                sender = msg.address.ifBlank { state.primary },
                body = msg.body,
                onDismiss = { trainTarget = null }
            )
        }

        infoTarget?.let { msg ->
            val simNum = simSlotNumber(msg.subId, sims)
            val simObj = sims.firstOrNull { it.subId == msg.subId }
            val simText = when {
                simNum != null && simObj != null -> "SIM $simNum (${simObj.operatorName})"
                simNum != null -> "SIM $simNum"
                else -> "Unknown"
            }
            val detailed = remember(msg.id, msg.body, mlVersion) {
                FilterEngine.shared.classifyDetailed(
                    msg.address.ifBlank { state.primary },
                    msg.body,
                    FilterPreferences.currentCustomRules(),
                    MlRepository.model
                )
            }
            AlertDialog(
                onDismissRequest = { infoTarget = null },
                title = { Text("Message details") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Type: ${if (msg.isMms) "MMS" else "SMS"} · ${if (msg.isOutgoing) "Sent" else "Received"}")
                        Text("Time: ${formatFullTimestamp(msg.date)}")
                        Text("SIM: $simText")
                        if (msg.address.isNotBlank()) Text("Address: ${msg.address}")
                        Text("Classification: ${detailed.decision.category}")
                        Text("Rules: ${(detailed.ruleScore * 100).toInt()}% · ML: ${(detailed.mlProbability * 100).toInt()}%")
                        if (detailed.detectedPatterns.isNotEmpty()) {
                            Text("Patterns: ${detailed.detectedPatterns.joinToString(", ")}")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { infoTarget = null }) { Text("Close") }
                }
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
private fun ConversationMessageList(
    uiItems: List<MessageUiItem>,
    resolved: Boolean,
    isGroup: Boolean,
    sims: List<SimInfo>,
    allowLinkFetch: Boolean,
    activeMsgIndex: Int?,
    highlightedMsgId: Long?,
    onClearHighlight: () -> Unit,
    listState: LazyListState,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    bgStyle: ChatBgStyle,
    customBgPath: String?,
    bgDimAlpha: Float,
    liveZoom: Float,
    isPinching: Boolean,
    onScaleChange: (Float) -> Unit,
    onScaleEnd: (Float) -> Unit,
    onRetry: (ChatMessage) -> Unit,
    onCopy: (ChatMessage) -> Unit,
    onCopyCode: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onTrainPattern: (ChatMessage) -> Unit,
    onDetails: (ChatMessage) -> Unit,
    onDelete: (ChatMessage) -> Unit,
    noMessagesLabel: String,
    loadingLabel: String,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val autoPreview by FilterPreferences.linkPreviewsEnabled.collectAsState()
    val simOperatorBySubId = remember(sims) { sims.associate { it.subId to it.operatorName } }
    val emptySims = sims.isEmpty()

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val maxBubbleWidth = (screenWidthDp * 0.78f).coerceIn(252f, 300f).dp
    val linkedBubbleWidth = (screenWidthDp * 0.74f).coerceIn(244f, 286f).dp

    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 15
        }
    }
    LaunchedEffect(shouldLoadMore, hasMore, loadingMore) {
        if (shouldLoadMore && hasMore && !loadingMore) onLoadMore()
    }

    Box(
        modifier.pinchToZoom(
            currentScale = liveZoom,
            onScaleChange = onScaleChange,
            onScaleEnd = onScaleEnd
        )
    ) {
        ChatBackgroundLayer(
            bgStyle = bgStyle,
            customBgPath = customBgPath,
            dimAlpha = bgDimAlpha,
            modifier = Modifier.fillMaxSize()
        )

        if (uiItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (resolved) noMessagesLabel else loadingLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(
                    items = uiItems,
                    key = { _, item -> item.key },
                    contentType = { _, item ->
                        when {
                            item.urls.isNotEmpty() -> 2
                            item.showDayHeader -> 1
                            else -> 0
                        }
                    }
                ) { index, item ->
                    val msg = item.msg
                    val simOperator = when {
                        msg.subId < 0 -> null
                        else -> simOperatorBySubId[msg.subId]
                            ?: if (emptySims && msg.subId in 1..2) "SIM ${msg.subId}" else null
                    }
                    Column(Modifier.fillMaxWidth()) {
                        if (item.showDayHeader && item.dayHeaderLabel != null) {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                ) {
                                    Text(
                                        item.dayHeaderLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        MessageBubble(
                            item = item,
                            isGroup = isGroup,
                            simOperator = simOperator,
                            zoomScale = liveZoom,
                            maxBubbleWidth = maxBubbleWidth,
                            linkedBubbleWidth = linkedBubbleWidth,
                            allowLinkFetch = allowLinkFetch,
                            autoPreview = autoPreview,
                            isHighlighted = index == activeMsgIndex || (highlightedMsgId != null && !msg.isMms && msg.id == highlightedMsgId),
                            onClearHighlight = onClearHighlight,
                            onRetry = onRetry,
                            onCopy = onCopy,
                            onCopyCode = onCopyCode,
                            onOpenUrl = onOpenUrl,
                            onTrainPattern = onTrainPattern,
                            onDetails = onDetails,
                            onDelete = onDelete
                        )
                    }
                }
            }

            if (showScrollToBottom) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Scroll to latest")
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    item: MessageUiItem,
    isGroup: Boolean,
    simOperator: String?,
    zoomScale: Float,
    maxBubbleWidth: Dp,
    linkedBubbleWidth: Dp,
    allowLinkFetch: Boolean,
    autoPreview: Boolean,
    isHighlighted: Boolean,
    onClearHighlight: () -> Unit,
    onRetry: (ChatMessage) -> Unit,
    onCopy: (ChatMessage) -> Unit,
    onCopyCode: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onTrainPattern: (ChatMessage) -> Unit,
    onDetails: (ChatMessage) -> Unit,
    onDelete: (ChatMessage) -> Unit
) {
    val msg = item.msg
    var menuOpen by remember(item.key) { mutableStateOf(false) }
    val s = LocalAppStrings.current
    val outgoing = msg.isOutgoing
    val failed = outgoing && msg.type == 5
    val alignment = if (outgoing) Alignment.End else Alignment.Start
    val containerColor = if (outgoing) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant

    val bodyRtl = item.bodyRtl
    val otpCode = item.otpCode
    val voucherCode = item.voucherCode
    val urls = item.urls

    val attachBottomCorner = urls.isNotEmpty()
    val bubbleShape = if (outgoing) {
        RoundedCornerShape(
            topStart = 18.dp,
            bottomStart = 18.dp,
            topEnd = if (item.sameAsPrev) 4.dp else 18.dp,
            bottomEnd = if (item.sameAsNext || attachBottomCorner) 4.dp else 18.dp
        )
    } else {
        RoundedCornerShape(
            topEnd = 18.dp,
            bottomEnd = 18.dp,
            topStart = if (item.sameAsPrev) 4.dp else 18.dp,
            bottomStart = if (item.sameAsNext || attachBottomCorner) 4.dp else 18.dp
        )
    }

    val linkColor = MaterialTheme.colorScheme.primary
    val styledBody = remember(msg.body, urls, linkColor) {
        if (urls.isEmpty()) null
        else buildAnnotatedString {
            var cursor = 0
            for (m in HIGHLIGHT_URL_REGEX.findAll(msg.body)) {
                if (m.range.first > cursor) append(msg.body.substring(cursor, m.range.first))
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append(m.value)
                }
                cursor = m.range.last + 1
            }
            if (cursor < msg.body.length) append(msg.body.substring(cursor))
        }
    }

    val bodyFontSize = (16f * zoomScale).coerceIn(12f, 26f).sp
    val bodyLineHeight = (22f * zoomScale).coerceIn(17f, 34f).sp
    val metaFontSize = (11f * zoomScale).coerceIn(9f, 16f).sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isHighlighted) {
                    Modifier
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                } else Modifier
            )
            .padding(top = if (item.sameAsPrev) 0.dp else 4.dp),
        horizontalAlignment = alignment
    ) {
        Column(
            modifier = if (urls.isNotEmpty()) Modifier.width(linkedBubbleWidth)
            else Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Box(modifier = if (urls.isNotEmpty()) Modifier.fillMaxWidth() else Modifier) {
                Surface(
                    color = containerColor,
                    contentColor = contentColor,
                    shape = bubbleShape,
                    border = if (isHighlighted) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = (if (urls.isNotEmpty()) Modifier.fillMaxWidth() else Modifier)
                        .combinedClickable(
                            onClick = {
                                if (failed) onRetry(msg)
                                else if (isHighlighted) onClearHighlight()
                            },
                            onLongClick = { menuOpen = true }
                        )
                ) {
                    Column(Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                        if (!outgoing && isGroup && msg.address.isNotBlank()) {
                            Text(
                                msg.address,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (bodyRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            val textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight,
                                textDirection = if (bodyRtl) TextDirection.Rtl else TextDirection.Ltr
                            )
                            if (styledBody != null) {
                                Text(text = styledBody, style = textStyle)
                            } else {
                                Text(text = msg.body, style = textStyle)
                            }
                        }
                    }
                }
                if (menuOpen) {
                    DropdownMenu(expanded = true, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(s.copy) }, onClick = { menuOpen = false; onCopy(msg) })
                        DropdownMenuItem(text = { Text(s.trainMlTitle) }, onClick = { menuOpen = false; onTrainPattern(msg) })
                        DropdownMenuItem(text = { Text(s.messageDetails) }, onClick = { menuOpen = false; onDetails(msg) })
                        DropdownMenuItem(text = { Text(s.delete) }, onClick = { menuOpen = false; onDelete(msg) })
                    }
                }
            }

            if (urls.isNotEmpty()) {
                LinkPreviewSection(
                    urls = urls,
                    allowNetworkFetch = allowLinkFetch,
                    autoPreview = autoPreview,
                    isOutgoing = outgoing,
                    onOpenUrl = onOpenUrl
                )
            }
        }

        if (otpCode != null || voucherCode != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                if (otpCode != null) {
                    AssistChip(
                        onClick = { onCopyCode("OTP", otpCode) },
                        label = { Text("${s.copy} $otpCode") }
                    )
                }
                if (voucherCode != null) {
                    AssistChip(
                        onClick = { onCopyCode("Voucher", voucherCode) },
                        label = { Text("${s.copyCodePrefix}$voucherCode") }
                    )
                }
            }
        }

        val statusLabel = if (outgoing) {
            when {
                msg.type == 4 || msg.type == 6 -> s.sendingLabel
                msg.type == 5 -> s.failedTapRetry
                msg.status == 0 -> s.deliveredLabel
                msg.status == 64 -> s.deliveryFailedLabel
                else -> s.sentLabel
            }
        } else null

        Row(
            modifier = Modifier
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .combinedClickable(
                    enabled = failed,
                    onClick = { if (failed) onRetry(msg) },
                    onLongClick = { menuOpen = true }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = item.clockLabel,
                fontSize = metaFontSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (simOperator != null) {
                Text(
                    text = "· $simOperator",
                    fontSize = metaFontSize,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (statusLabel != null) {
                Text(
                    text = "· $statusLabel",
                    fontSize = metaFontSize,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PillComposer(
    draft: String,
    zoomScale: Float,
    onDraftChange: (String) -> Unit,
    sims: List<SimInfo>,
    simIndex: Int,
    onSimClick: () -> Unit,
    onSend: () -> Unit
) {
    val s = LocalAppStrings.current
    val lengthInfo = remember(draft) {
        if (draft.isNotEmpty()) runCatching { SmsMessage.calculateLength(draft, false) }.getOrNull()
        else null
    }
    val parts = lengthInfo?.getOrNull(0) ?: 1
    val remaining = lengthInfo?.getOrNull(2) ?: 160
    val isRtl = remember(draft) { isRtlText(draft) }
    val canSend = draft.isNotBlank()
    val inputFontSize = (16f * zoomScale).coerceIn(13f, 24f).sp

    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (draft.isNotEmpty() && (parts > 1 || remaining < 20)) {
            Row(
                Modifier.fillMaxWidth().padding(end = 58.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    "$remaining / $parts",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 6.dp, end = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            BasicTextField(
                                value = draft,
                                onValueChange = onDraftChange,
                                maxLines = 5,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = inputFontSize,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
                                ),
                                decorationBox = { innerTextField ->
                                    if (draft.isEmpty()) {
                                        Text(
                                            s.textMessageHint,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = inputFontSize),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (sims.isNotEmpty()) {
                        val currentSim = sims.getOrNull(simIndex) ?: sims.first()
                        val slotNum = currentSim.slot + 1
                        val badgeColor = simSlotColor(currentSim.slot)
                        Surface(
                            onClick = onSimClick,
                            shape = RoundedCornerShape(10.dp),
                            color = badgeColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                            modifier = Modifier.padding(start = 6.dp).size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$slotNum",
                                    color = badgeColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                onClick = onSend,
                enabled = canSend,
                shape = CircleShape,
                color = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
