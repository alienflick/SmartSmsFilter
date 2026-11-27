package com.example.smartsmsfilter.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.smartsmsfilter.data.ThreadCache
import com.example.smartsmsfilter.sms.ThreadSummary
import com.example.smartsmsfilter.sms.VoucherItem
import kotlinx.coroutines.flow.StateFlow

data class ListState(
    val personal: List<ThreadSummary> = emptyList(),
    val promotions: List<ThreadSummary> = emptyList(),
    val blocked: List<ThreadSummary> = emptyList(),
    val loading: Boolean = true
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val state: StateFlow<ListState> = ThreadCache.state
    val vouchers: StateFlow<List<VoucherItem>> = ThreadCache.vouchers

    fun refresh() = ThreadCache.refresh()
}
