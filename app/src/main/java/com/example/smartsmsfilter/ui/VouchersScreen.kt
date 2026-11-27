package com.example.smartsmsfilter.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartsmsfilter.filter.VoucherExtractor
import com.example.smartsmsfilter.filter.VoucherStatus
import com.example.smartsmsfilter.sms.VoucherItem

private enum class VoucherFilter {
    ALL,
    VALID,
    EXPIRED;

    fun localizedLabel(s: AppStrings): String = when (this) {
        ALL -> s.filterAll
        VALID -> s.filterValid
        EXPIRED -> s.filterExpired
    }
}

private enum class VoucherSort {
    TIME_LEFT,
    DATE_NEWEST,
    BIGGEST_OFFER;

    fun localizedLabel(s: AppStrings): String = when (this) {
        TIME_LEFT -> s.sortTimeLeft
        DATE_NEWEST -> s.sortDateNewest
        BIGGEST_OFFER -> s.sortBiggestOffer
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VouchersScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenVoucher: (threadId: Long, messageId: Long) -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val vouchers by vm.vouchers.collectAsState()
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(VoucherFilter.ALL) }
    var activeSort by remember { mutableStateOf(VoucherSort.TIME_LEFT) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val now = remember(vouchers) { System.currentTimeMillis() }

    val sorted = remember(vouchers, now, activeSort) {
        when (activeSort) {
            VoucherSort.TIME_LEFT -> vouchers.sortedWith { a, b ->
                val sa = VoucherExtractor.statusOf(a.validUntilMillis, now)
                val sb = VoucherExtractor.statusOf(b.validUntilMillis, now)
                val ra = VoucherExtractor.statusRank(sa)
                val rb = VoucherExtractor.statusRank(sb)
                if (ra != rb) return@sortedWith ra.compareTo(rb)
                when (sa) {
                    VoucherStatus.VALID -> (a.validUntilMillis ?: Long.MAX_VALUE)
                        .compareTo(b.validUntilMillis ?: Long.MAX_VALUE)
                        .let { if (it != 0) it else b.date.compareTo(a.date) }
                    VoucherStatus.UNKNOWN -> b.date.compareTo(a.date)
                    VoucherStatus.EXPIRED -> (b.validUntilMillis ?: 0L)
                        .compareTo(a.validUntilMillis ?: 0L)
                        .let { if (it != 0) it else b.date.compareTo(a.date) }
                }
            }
            VoucherSort.DATE_NEWEST -> vouchers.sortedByDescending { it.date }
            VoucherSort.BIGGEST_OFFER -> vouchers.sortedWith { a, b ->
                val oa = VoucherExtractor.offerSortKey(a.discountSummary)
                val ob = VoucherExtractor.offerSortKey(b.discountSummary)
                val cmpOffer = ob.compareTo(oa)
                if (cmpOffer != 0) return@sortedWith cmpOffer
                val ra = VoucherExtractor.statusRank(VoucherExtractor.statusOf(a.validUntilMillis, now))
                val rb = VoucherExtractor.statusRank(VoucherExtractor.statusOf(b.validUntilMillis, now))
                if (ra != rb) return@sortedWith ra.compareTo(rb)
                b.date.compareTo(a.date)
            }
        }
    }

    val validCount = remember(sorted, now) {
        sorted.count { VoucherExtractor.statusOf(it.validUntilMillis, now) == VoucherStatus.VALID }
    }
    val expiredCount = remember(sorted, now) {
        sorted.count { VoucherExtractor.statusOf(it.validUntilMillis, now) == VoucherStatus.EXPIRED }
    }

    val filtered = remember(sorted, query, activeFilter, now) {
        val byTab = when (activeFilter) {
            VoucherFilter.ALL -> sorted
            VoucherFilter.VALID -> sorted.filter {
                VoucherExtractor.statusOf(it.validUntilMillis, now) == VoucherStatus.VALID
            }
            VoucherFilter.EXPIRED -> sorted.filter {
                VoucherExtractor.statusOf(it.validUntilMillis, now) == VoucherStatus.EXPIRED
            }
        }
        if (query.isBlank()) byTab
        else byTab.filter {
            it.code.contains(query, true) ||
                it.displayName.contains(query, true) ||
                it.brandName?.contains(query, true) == true ||
                it.body.contains(query, true) ||
                it.discountSummary?.contains(query, true) == true ||
                it.expiryText?.contains(query, true) == true
        }
    }

    fun copyCode(code: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Voucher code", code))
        Toast.makeText(context, "${s.copied}: $code", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    if (searchOpen) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text(s.searchVouchersPlaceholder) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(s.vouchers)
                    }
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
                }
            )
        }
    ) { padding ->
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            Column(Modifier.fillMaxSize()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(VoucherFilter.entries) { filter ->
                        val count = when (filter) {
                            VoucherFilter.ALL -> sorted.size
                            VoucherFilter.VALID -> validCount
                            VoucherFilter.EXPIRED -> expiredCount
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text("${filter.localizedLabel(s)} ($count)") }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (validCount > 0) {
                            s.vouchersSummaryFmt.format(validCount, expiredCount)
                        } else {
                            s.vouchersCaughtFmt.format(filtered.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        AssistChip(
                            onClick = { sortMenuOpen = true },
                            label = {
                                Text(
                                    text = activeSort.localizedLabel(s),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = s.sortLabel,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false }
                        ) {
                            VoucherSort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.localizedLabel(s)) },
                                    trailingIcon = if (activeSort == option) {
                                        { Icon(Icons.Filled.Check, contentDescription = null) }
                                    } else null,
                                    onClick = {
                                        activeSort = option
                                        sortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (sorted.isEmpty()) {
                                s.vouchersEmpty
                            } else {
                                s.vouchersEmptyFiltered.format(activeFilter.localizedLabel(s))
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LaunchedEffect(activeFilter, activeSort) {
                        listState.scrollToItem(0)
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { "${activeFilter.name}-${activeSort.name}-${it.messageId}-${it.code}" }) { item ->
                            VoucherCard(
                                item = item,
                                nowMillis = now,
                                onCopy = { copyCode(item.code) },
                                onOpenChat = { onOpenVoucher(item.threadId, item.messageId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoucherCard(
    item: VoucherItem,
    nowMillis: Long,
    onCopy: () -> Unit,
    onOpenChat: () -> Unit
) {
    val s = LocalAppStrings.current
    val effectiveLang = LocalEffectiveLanguage.current
    val useJalali = effectiveLang == com.example.smartsmsfilter.data.AppLanguage.FARSI
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val status = remember(item.validUntilMillis, nowMillis) {
        VoucherExtractor.statusOf(item.validUntilMillis, nowMillis)
    }
    val statusBadge = remember(item.validUntilMillis, item.expiryText, nowMillis, s, useJalali) {
        s.formatVoucherExpiryBadge(item.validUntilMillis, item.expiryText, nowMillis, useJalaliDates = useJalali)
    }

    val validAccent = if (isDark) Color(0xFF66BB6A) else Color(0xFF2E7D32)
    val validContainer = if (isDark) Color(0xFF17331D) else Color(0xFFE8F5E9)
    val validBadgeBg = Color(0xFF2E7D32)

    val expiredAccent = if (isDark) Color(0xFFEF5350) else Color(0xFFC62828)
    val expiredContainer = if (isDark) Color(0xFF36191B) else Color(0xFFFFEBEE)
    val expiredBadgeBg = Color(0xFFC62828)

    val titleName = item.brandName?.takeIf { it.isNotBlank() } ?: item.displayName
    val isNumber = item.brandName.isNullOrBlank() && item.displayName == item.sender
    val rtlBody = remember(item.body) { isRtlText(item.body) }
    val cleanBody = remember(item.body) {
        item.body.replace(Regex("\\s*[\\r\\n]+\\s*"), " · ").trim()
    }

    val cardBorder = when (status) {
        VoucherStatus.VALID -> BorderStroke(1.3.dp, validAccent.copy(alpha = 0.55f))
        VoucherStatus.EXPIRED -> BorderStroke(1.dp, expiredAccent.copy(alpha = 0.4f))
        VoucherStatus.UNKNOWN -> null
    }
    val cardColors = when (status) {
        VoucherStatus.VALID -> CardDefaults.cardColors(
            containerColor = if (isDark) Color(0xFF142117) else Color(0xFFF6FBF6)
        )
        VoucherStatus.EXPIRED -> CardDefaults.cardColors(
            containerColor = if (isDark) Color(0xFF211415) else Color(0xFFFFF8F8)
        )
        VoucherStatus.UNKNOWN -> CardDefaults.cardColors()
    }
    val codeBoxColor = when (status) {
        VoucherStatus.VALID -> validContainer
        VoucherStatus.EXPIRED -> expiredContainer
        VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    }
    val codeTextColor = when (status) {
        VoucherStatus.VALID -> validAccent
        VoucherStatus.EXPIRED -> expiredAccent
        VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        border = cardBorder,
        colors = cardColors,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (status == VoucherStatus.EXPIRED) 0.80f else 1f)
            .clickable(onClick = onOpenChat)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Avatar(name = titleName, isNumber = isNumber, size = 42.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = titleName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (!item.brandName.isNullOrBlank() && item.sender != item.brandName) {
                        "${formatThreadTime(item.date)} · ${item.sender}"
                    } else {
                        formatThreadTime(item.date)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!item.discountSummary.isNullOrBlank()) {
                    val discountColor = when (status) {
                        VoucherStatus.VALID -> validContainer
                        VoucherStatus.EXPIRED -> expiredContainer
                        VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.tertiaryContainer
                    }
                    val discountOnColor = when (status) {
                        VoucherStatus.VALID -> validAccent
                        VoucherStatus.EXPIRED -> expiredAccent
                        VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.onTertiaryContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = discountColor,
                        modifier = Modifier.widthIn(max = 176.dp)
                    ) {
                        Text(
                            text = item.discountSummary,
                            color = discountOnColor,
                            style = MaterialTheme.typography.labelMedium.copy(
                                textDirection = TextDirection.Content
                            ),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Validity & expiry row (Green for Valid, Red for Expired)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val pillBg = when (status) {
                    VoucherStatus.VALID -> validBadgeBg
                    VoucherStatus.EXPIRED -> expiredBadgeBg
                    VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.surfaceVariant
                }
                val pillFg = when (status) {
                    VoucherStatus.VALID, VoucherStatus.EXPIRED -> Color.White
                    VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(shape = RoundedCornerShape(50), color = pillBg) {
                    Row(
                        Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(pillFg)
                        )
                        Text(
                            text = statusBadge,
                            color = pillFg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                if (!item.expiryText.isNullOrBlank() && !statusBadge.contains(item.expiryText)) {
                    Text(
                        text = item.expiryText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = TextDirection.Content
                        ),
                        color = when (status) {
                            VoucherStatus.VALID -> validAccent
                            VoucherStatus.EXPIRED -> expiredAccent
                            VoucherStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = codeBoxColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.code,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        textDecoration = if (status == VoucherStatus.EXPIRED) TextDecoration.LineThrough else TextDecoration.None,
                        color = codeTextColor
                    )
                    if (status == VoucherStatus.EXPIRED) {
                        OutlinedButton(
                            onClick = onCopy,
                            border = BorderStroke(1.dp, expiredAccent.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(s.copy, color = expiredAccent)
                        }
                    } else {
                        Button(
                            onClick = onCopy,
                            colors = if (status == VoucherStatus.VALID) {
                                ButtonDefaults.buttonColors(
                                    containerColor = validBadgeBg,
                                    contentColor = Color.White
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(s.copyCode)
                        }
                    }
                }
            }

            Text(
                text = cleanBody,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (rtlBody) TextAlign.Right else TextAlign.Left,
                style = MaterialTheme.typography.bodySmall.copy(
                    textDirection = if (rtlBody) TextDirection.Rtl else TextDirection.Ltr
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
