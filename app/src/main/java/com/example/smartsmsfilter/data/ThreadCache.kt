package com.example.smartsmsfilter.data

import android.content.Context
import com.example.smartsmsfilter.filter.ThreadCategory
import com.example.smartsmsfilter.sms.SmsRepository
import com.example.smartsmsfilter.sms.ThreadSummary
import com.example.smartsmsfilter.sms.VoucherItem
import com.example.smartsmsfilter.ui.ListState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

@OptIn(FlowPreview::class)
object ThreadCache {
    private const val CACHE_FILE = "threads_cache.dat"

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reloadMutex = Mutex()
    private val manualTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val _state = MutableStateFlow(ListState())
    val state: StateFlow<ListState> = _state.asStateFlow()

    private val _vouchers = MutableStateFlow<List<VoucherItem>>(emptyList())
    val vouchers: StateFlow<List<VoucherItem>> = _vouchers.asStateFlow()

    @Volatile
    private var initialized = false

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext

        loadDiskSnapshot()

        scope.launch {
            combine(
                listOf(
                    SmsRepository.observeChanges(appContext).onStart { emit(Unit) }.debounce(250),
                    FilterPreferences.filterEnabled,
                    FilterPreferences.overrides,
                    FilterPreferences.customRules,
                    FilterPreferences.pinnedThreads,
                    MlRepository.version
                )
            ) { Unit }.collectLatest {
                reloadNow()
            }
        }

        scope.launch {
            manualTrigger.collectLatest {
                reloadNow()
            }
        }
    }

    fun refresh() {
        if (initialized) manualTrigger.tryEmit(Unit)
    }

    private suspend fun reloadNow() {
        reloadMutex.withLock {
            val all = runCatching { SmsRepository.loadThreads(appContext) }.getOrDefault(emptyList())
            val vouchersList = runCatching { SmsRepository.loadVouchers(appContext) }.getOrDefault(emptyList())
            val nextState = ListState(
                personal = all.filter { it.category == ThreadCategory.PERSONAL },
                promotions = all.filter { it.category == ThreadCategory.PROMOTIONS },
                blocked = all.filter { it.category == ThreadCategory.BLOCKED },
                loading = false
            )
            _state.value = nextState
            _vouchers.value = vouchersList
            saveDiskSnapshot(all, vouchersList)
        }
    }

    private fun loadDiskSnapshot() {
        val file = File(appContext.filesDir, CACHE_FILE)
        if (!file.exists()) return
        runCatching {
            val threads = ArrayList<ThreadSummary>()
            val vList = ArrayList<VoucherItem>()
            for (line in file.readText(Charsets.UTF_8).lineSequence()) {
                if (line.isBlank()) continue
                val p = line.split('\t')
                when (p.firstOrNull()) {
                    "T" -> if (p.size >= 15) {
                        val cat = ThreadCategory.entries.firstOrNull { it.name == p[8] } ?: ThreadCategory.PERSONAL
                        val addrs = if (p[2].isEmpty()) emptyList() else p[2].split('|').map { unesc(it) }
                        threads.add(
                            ThreadSummary(
                                threadId = p[1].toLong(),
                                addresses = addrs,
                                displayName = unesc(p[3]),
                                snippet = unesc(p[4]),
                                date = p[5].toLong(),
                                unread = p[6] == "1",
                                messageCount = p[7].toInt(),
                                category = cat,
                                pinned = p[9] == "1",
                                unreadCount = p[10].toInt(),
                                voucherCode = unesc(p[11]).takeIf { it.isNotEmpty() },
                                hasLink = p[12] == "1",
                                hasOtp = p[13] == "1",
                                isContact = p[14] == "1"
                            )
                        )
                    }
                    "V3" -> if (p.size >= 12) {
                        vList.add(
                            VoucherItem(
                                messageId = p[1].toLong(),
                                threadId = p[2].toLong(),
                                sender = unesc(p[3]),
                                displayName = unesc(p[4]),
                                brandName = unesc(p[5]).takeIf { it.isNotEmpty() },
                                code = unesc(p[6]),
                                discountSummary = unesc(p[7]).takeIf { it.isNotEmpty() },
                                validUntilMillis = p[8].toLongOrNull(),
                                expiryText = unesc(p[9]).takeIf { it.isNotEmpty() },
                                body = unesc(p[10]),
                                date = p[11].toLong()
                            )
                        )
                    }
                }
            }
            if (threads.isNotEmpty() || vList.isNotEmpty()) {
                _state.value = ListState(
                    personal = threads.filter { it.category == ThreadCategory.PERSONAL },
                    promotions = threads.filter { it.category == ThreadCategory.PROMOTIONS },
                    blocked = threads.filter { it.category == ThreadCategory.BLOCKED },
                    loading = false
                )
                _vouchers.value = vList
            }
        }
    }

    private fun saveDiskSnapshot(threads: List<ThreadSummary>, vouchersList: List<VoucherItem>) {
        runCatching {
            val sb = StringBuilder()
            for (t in threads.take(250)) {
                sb.append("T\t")
                    .append(t.threadId).append('\t')
                    .append(t.addresses.joinToString("|") { esc(it) }).append('\t')
                    .append(esc(t.displayName)).append('\t')
                    .append(esc(t.snippet)).append('\t')
                    .append(t.date).append('\t')
                    .append(if (t.unread) 1 else 0).append('\t')
                    .append(t.messageCount).append('\t')
                    .append(t.category.name).append('\t')
                    .append(if (t.pinned) 1 else 0).append('\t')
                    .append(t.unreadCount).append('\t')
                    .append(esc(t.voucherCode.orEmpty())).append('\t')
                    .append(if (t.hasLink) 1 else 0).append('\t')
                    .append(if (t.hasOtp) 1 else 0).append('\t')
                    .append(if (t.isContact) 1 else 0).append('\n')
            }
            for (v in vouchersList.take(120)) {
                sb.append("V3\t")
                    .append(v.messageId).append('\t')
                    .append(v.threadId).append('\t')
                    .append(esc(v.sender)).append('\t')
                    .append(esc(v.displayName)).append('\t')
                    .append(esc(v.brandName.orEmpty())).append('\t')
                    .append(esc(v.code)).append('\t')
                    .append(esc(v.discountSummary.orEmpty())).append('\t')
                    .append(v.validUntilMillis?.toString().orEmpty()).append('\t')
                    .append(esc(v.expiryText.orEmpty())).append('\t')
                    .append(esc(v.body)).append('\t')
                    .append(v.date).append('\n')
            }
            File(appContext.filesDir, CACHE_FILE).writeText(sb.toString(), Charsets.UTF_8)
        }
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\t", "\\t")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("|", "\\p")

    private fun unesc(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    'p' -> sb.append('|')
                    '\\' -> sb.append('\\')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
