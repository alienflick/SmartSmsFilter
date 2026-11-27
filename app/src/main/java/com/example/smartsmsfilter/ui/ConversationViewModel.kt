package com.example.smartsmsfilter.ui

import android.app.Application
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.filter.FilterEngine
import com.example.smartsmsfilter.filter.SenderOverride
import com.example.smartsmsfilter.filter.VoucherExtractor
import com.example.smartsmsfilter.notify.MessageNotifier
import com.example.smartsmsfilter.sms.BlockedNumbers
import com.example.smartsmsfilter.sms.ChatMessage
import com.example.smartsmsfilter.sms.ContactsRepository
import com.example.smartsmsfilter.sms.SimInfo
import com.example.smartsmsfilter.sms.SmsRepository
import com.example.smartsmsfilter.sms.SmsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import kotlin.math.abs

@Immutable
data class MessageUiItem(
    val msg: ChatMessage,
    val key: String,
    val showDayHeader: Boolean,
    val dayHeaderLabel: String?,
    val sameAsPrev: Boolean,
    val sameAsNext: Boolean,
    val clockLabel: String,
    val bodyRtl: Boolean,
    val otpCode: String?,
    val voucherCode: String?,
    val urls: List<String>
)

@Immutable
data class ConversationState(
    val threadId: Long = -1L,
    val addresses: List<String> = emptyList(),
    val title: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val uiItems: List<MessageUiItem> = emptyList(),
    val highlightMessageId: Long? = null,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val blocked: Boolean = false,
    val isPromo: Boolean = false,
    val resolved: Boolean = false
) {
    val isGroup: Boolean get() = addresses.size > 1
    val primary: String get() = addresses.firstOrNull().orEmpty()
}

@OptIn(FlowPreview::class)
class ConversationViewModel(private val app: Application) : AndroidViewModel(app) {
    private data class ParsedMessageMeta(
        val body: String,
        val outgoing: Boolean,
        val bodyRtl: Boolean,
        val otpCode: String?,
        val voucherCode: String?,
        val urls: List<String>
    )

    private val parsedCache = LruCache<String, ParsedMessageMeta>(600)

    private val _state = MutableStateFlow(ConversationState())
    val state: StateFlow<ConversationState> = _state.asStateFlow()

    private val _prefill = MutableStateFlow("")
    val prefill: StateFlow<String> = _prefill.asStateFlow()

    private val _sims = MutableStateFlow<List<SimInfo>>(emptyList())
    val sims: StateFlow<List<SimInfo>> = _sims.asStateFlow()

    private val pageRefreshTrigger = MutableStateFlow(0)
    private var currentLimit = INITIAL_PAGE_SIZE
    private var pendingHighlightId: Long? = null
    private var observeJob: Job? = null
    private var lastIncomingCount = -1

    fun refreshSims() {
        viewModelScope.launch {
            _sims.value = withContext(Dispatchers.IO) { SmsSender.activeSims(app) }
        }
    }

    fun resolve(intent: Intent) {
        viewModelScope.launch {
            currentLimit = INITIAL_PAGE_SIZE
            val result = withContext(Dispatchers.IO) { doResolve(intent) }
            _prefill.value = result.second
            _state.value = result.first
            lastIncomingCount = -1
            startObserving(result.first.threadId)
        }
    }

    fun loadMore() {
        val cur = _state.value
        if (!cur.hasMore || cur.loadingMore || currentLimit >= MAX_SEARCH_LIMIT) return
        currentLimit = (currentLimit + PAGE_STEP).coerceAtMost(MAX_SEARCH_LIMIT)
        _state.value = cur.copy(loadingMore = true)
        pageRefreshTrigger.value++
    }

    fun ensureSearchLoaded() {
        val cur = _state.value
        if (!cur.hasMore || currentLimit >= MAX_SEARCH_LIMIT) return
        currentLimit = MAX_SEARCH_LIMIT
        _state.value = cur.copy(loadingMore = true)
        pageRefreshTrigger.value++
    }

    private fun parseUri(uri: Uri?): Pair<String?, String> {
        if (uri == null) return null to ""
        val ssp = uri.schemeSpecificPart.orEmpty()
        val numberPart = ssp.substringBefore('?')
        val query = ssp.substringAfter('?', "")
        val address = runCatching { URLDecoder.decode(numberPart, "UTF-8") }.getOrDefault(numberPart)
            .split(',', ';').map { it.trim() }.firstOrNull { it.isNotEmpty() }
        val body = query.split('&').firstOrNull { it.startsWith("body=") }
            ?.substringAfter("body=")
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()
        return address to body
    }

    private fun doResolve(intent: Intent): Pair<ConversationState, String> {
        var threadId = intent.getLongExtra("thread_id", -1L)
        var address = intent.getStringExtra("address")
        var body = intent.getStringExtra("sms_body").orEmpty()
        val highlightId = intent.getLongExtra("highlight_message_id", -1L).takeIf { it > 0L }
        pendingHighlightId = highlightId
        if (threadId < 0 && address == null) {
            val (a, b) = parseUri(intent.data)
            address = a
            if (body.isBlank()) body = b
        }
        if (body.isBlank()) body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (threadId < 0 && address != null) threadId = SmsRepository.getOrCreateThreadId(app, address)
        var addresses = if (threadId > 0) SmsRepository.threadAddresses(app, threadId) else emptyList()
        if (addresses.isEmpty() && address != null) addresses = listOf(address)
        val title = addresses.joinToString(", ") { ContactsRepository.lookupName(app, it) ?: it }
        val cached = if (threadId > 0) {
            SmsRepository.cachedMessages(threadId).orEmpty().let { list ->
                if (list.size > INITIAL_PAGE_SIZE) list.subList(list.size - INITIAL_PAGE_SIZE, list.size).toList()
                else list
            }
        } else emptyList()
        val initialUiItems = if (cached.isNotEmpty()) buildUiItems(cached) else emptyList()
        val st = ConversationState(
            threadId = threadId,
            addresses = addresses,
            title = title.ifBlank { "Conversation" },
            messages = cached,
            uiItems = initialUiItems,
            highlightMessageId = highlightId,
            hasMore = cached.size >= INITIAL_PAGE_SIZE,
            resolved = true
        )
        return st to body
    }

    private fun startObserving(threadId: Long) {
        observeJob?.cancel()
        if (threadId < 0) return
        observeJob = viewModelScope.launch {
            combine(
                SmsRepository.observeChanges(app).onStart { emit(Unit) }.debounce(200),
                FilterPreferences.overrides,
                pageRefreshTrigger
            ) { _, _, _ -> Unit }.collect {
                val cur = _state.value
                val highlightTarget = pendingHighlightId
                val (page, blocked) = withContext(Dispatchers.IO) {
                    var p = SmsRepository.loadMessagesPage(app, threadId, currentLimit)
                    if (highlightTarget != null &&
                        p.hasMore &&
                        currentLimit < MAX_SEARCH_LIMIT &&
                        p.messages.none { !it.isMms && it.id == highlightTarget }
                    ) {
                        currentLimit = MAX_SEARCH_LIMIT
                        p = SmsRepository.loadMessagesPage(app, threadId, currentLimit)
                    }
                    val b = cur.addresses.any { BlockedNumbers.isBlocked(app, it) }
                    p to b
                }
                val incoming = page.messages.count { !it.isOutgoing }
                if (incoming != lastIncomingCount) {
                    lastIncomingCount = incoming
                    withContext(Dispatchers.IO) {
                        SmsRepository.markThreadRead(app, threadId)
                        MessageNotifier.cancel(app, threadId)
                    }
                }
                val override = FilterPreferences.overrideFor(cur.primary)
                val isPromo = override == SenderOverride.ALWAYS_PROMO
                val unchanged = cur.messages == page.messages &&
                    cur.hasMore == page.hasMore &&
                    cur.blocked == blocked &&
                    cur.isPromo == isPromo
                if (unchanged) {
                    if (cur.loadingMore) _state.value = cur.copy(loadingMore = false)
                    return@collect
                }
                val uiItems = withContext(Dispatchers.Default) {
                    buildUiItems(page.messages)
                }
                _state.value = _state.value.copy(
                    messages = page.messages,
                    uiItems = uiItems,
                    hasMore = page.hasMore,
                    loadingMore = false,
                    blocked = blocked,
                    isPromo = isPromo
                )
            }
        }
    }

    private fun buildUiItems(messages: List<ChatMessage>): List<MessageUiItem> {
        val count = messages.size
        if (count == 0) return emptyList()
        val engine = FilterEngine.shared
        val out = ArrayList<MessageUiItem>(count)
        for (i in 0 until count) {
            val msg = messages[count - 1 - i]
            val older = if (i < count - 1) messages[count - 2 - i] else null
            val newer = if (i > 0) messages[count - i] else null
            val showDayHeader = older == null || !sameDayPublic(msg.date, older.date)
            val dayHeaderLabel = if (showDayHeader) formatDayHeader(msg.date) else null
            val sameAsPrev = !showDayHeader && older != null &&
                older.isOutgoing == msg.isOutgoing &&
                abs(msg.date - older.date) <= 180_000L
            val sameAsNext = newer != null &&
                newer.isOutgoing == msg.isOutgoing &&
                abs(newer.date - msg.date) <= 180_000L &&
                sameDayPublic(msg.date, newer.date)

            val outgoing = msg.isOutgoing
            val cacheKey = "${if (msg.isMms) "m" else "s"}-${msg.id}-$outgoing-${msg.body.length}-${msg.body.hashCode()}"
            val cached = parsedCache.get(cacheKey)
            val meta = if (cached != null && cached.body == msg.body && cached.outgoing == outgoing) {
                cached
            } else {
                val created = ParsedMessageMeta(
                    body = msg.body,
                    outgoing = outgoing,
                    bodyRtl = isRtlText(msg.body),
                    otpCode = if (!outgoing) engine.extractOtpCode(msg.body) else null,
                    voucherCode = if (!outgoing) VoucherExtractor.extract(msg.body)?.code else null,
                    urls = VoucherExtractor.extractUrls(msg.body)
                )
                parsedCache.put(cacheKey, created)
                created
            }

            out.add(
                MessageUiItem(
                    msg = msg,
                    key = "${if (msg.isMms) "m" else "s"}-${msg.id}",
                    showDayHeader = showDayHeader,
                    dayHeaderLabel = dayHeaderLabel,
                    sameAsPrev = sameAsPrev,
                    sameAsNext = sameAsNext,
                    clockLabel = formatClock(msg.date),
                    bodyRtl = meta.bodyRtl,
                    otpCode = meta.otpCode,
                    voucherCode = meta.voucherCode,
                    urls = meta.urls
                )
            )
        }
        return out
    }

    companion object {
        private const val INITIAL_PAGE_SIZE = 80
        private const val PAGE_STEP = 120
        private const val MAX_SEARCH_LIMIT = 2000
    }

    fun send(text: String, subId: Int) {
        val st = _state.value
        if (st.threadId < 0 || st.primary.isBlank() || st.isGroup) return
        viewModelScope.launch(Dispatchers.IO) {
            SmsSender.send(app, st.threadId, st.primary, text, subId)
        }
    }

    fun retry(msg: ChatMessage) {
        val st = _state.value
        if (msg.isMms || st.primary.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, msg.id)
            SmsSender.send(app, st.threadId, msg.address.ifBlank { st.primary }, msg.body, msg.subId, uri)
        }
    }

    suspend fun block(): Boolean = withContext(Dispatchers.IO) {
        val st = _state.value
        val ok = st.addresses.isNotEmpty() && st.addresses.all { BlockedNumbers.block(app, it) }
        if (ok) _state.value = _state.value.copy(blocked = true)
        ok
    }

    suspend fun unblock(): Boolean = withContext(Dispatchers.IO) {
        val st = _state.value
        val ok = st.addresses.all { BlockedNumbers.unblock(app, it) }
        if (ok) _state.value = _state.value.copy(blocked = false)
        ok
    }

    fun setPromo(promo: Boolean) {
        val primary = _state.value.primary
        FilterPreferences.setOverride(
            primary, if (promo) SenderOverride.ALWAYS_PROMO else SenderOverride.ALWAYS_ALLOW
        )
    }

    suspend fun deleteThread() = withContext(Dispatchers.IO) {
        SmsRepository.deleteThread(app, _state.value.threadId)
    }

    fun deleteMessage(msg: ChatMessage) {
        viewModelScope.launch(Dispatchers.IO) { SmsRepository.deleteMessage(app, msg.id, msg.isMms) }
    }

    fun refreshTitle() {
        val cur = _state.value
        if (cur.addresses.isEmpty()) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                ContactsRepository.clearCache()
                cur.addresses.joinToString(", ") { ContactsRepository.lookupName(app, it) ?: it }
            }
            _state.value = _state.value.copy(title = updated.ifBlank { "Conversation" })
        }
    }
}
