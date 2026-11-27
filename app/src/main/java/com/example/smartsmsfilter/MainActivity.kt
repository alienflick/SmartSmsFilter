package com.example.smartsmsfilter

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.filter.SenderOverride
import com.example.smartsmsfilter.filter.ThreadCategory
import com.example.smartsmsfilter.sms.BlockedNumbers
import com.example.smartsmsfilter.sms.ContactsRepository
import com.example.smartsmsfilter.sms.SmsRepository
import com.example.smartsmsfilter.sms.ThreadSummary
import com.example.smartsmsfilter.ui.AboutScreen
import com.example.smartsmsfilter.ui.AppearanceScreen
import com.example.smartsmsfilter.ui.BlockedScreen
import com.example.smartsmsfilter.ui.FilterStudioScreen
import com.example.smartsmsfilter.ui.MainViewModel
import com.example.smartsmsfilter.ui.NewChatScreen
import com.example.smartsmsfilter.ui.OnboardingScreen
import com.example.smartsmsfilter.ui.PromotionsScreen
import com.example.smartsmsfilter.ui.SenderProfileScreen
import com.example.smartsmsfilter.ui.SettingsScreen
import com.example.smartsmsfilter.ui.SmartSmsFilterTheme
import com.example.smartsmsfilter.ui.ThreadListScreen
import com.example.smartsmsfilter.ui.VouchersScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Screen {
    LIST,
    PROMOTIONS,
    VOUCHERS,
    NEW_CHAT,
    BLOCKED,
    SETTINGS,
    APPEARANCE,
    FILTER_STUDIO,
    PROFILE,
    ABOUT
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val isDefault = mutableStateOf(false)

    private fun checkDefault() {
        isDefault.value = SmsRepository.isDefaultSmsApp(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        checkDefault()
        setContent {
            SmartSmsFilterTheme {
                Surface(Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkDefault()
        vm.refresh()
    }

    private fun openConversation(
        threadId: Long? = null,
        address: String? = null,
        highlightMessageId: Long? = null
    ) {
        startActivity(Intent(this, ConversationActivity::class.java).apply {
            if (threadId != null) putExtra("thread_id", threadId)
            if (address != null) putExtra("address", address)
            if (highlightMessageId != null && highlightMessageId > 0L) {
                putExtra("highlight_message_id", highlightMessageId)
            }
        })
    }

    private fun requestDefaultIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
        }

    @Composable
    private fun AppRoot() {
        val context = LocalContext.current
        var screen by remember { mutableStateOf(Screen.LIST) }
        var returnScreen by remember { mutableStateOf(Screen.LIST) }
        var profileThread by remember { mutableStateOf<ThreadSummary?>(null) }
        val default by isDefault
        val listState by vm.state.collectAsState()

        val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            checkDefault()
            vm.refresh()
        }
        val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            ContactsRepository.clearCache()
            vm.refresh()
        }

        LaunchedEffect(default) {
            if (default) {
                vm.refresh()
                val wanted = buildList {
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                    add(Manifest.permission.READ_CONTACTS)
                    add(Manifest.permission.READ_PHONE_STATE)
                    add(Manifest.permission.READ_SMS)
                    add(Manifest.permission.SEND_SMS)
                    add(Manifest.permission.RECEIVE_SMS)
                }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
                if (wanted.isNotEmpty()) permLauncher.launch(wanted.toTypedArray())
            }
        }

        // Pressing Back on the main list moves the task to background instead of destroying Activity,
        // keeping the UI and thread cache warm for instant reopening with 0% idle CPU usage.
        BackHandler(enabled = default) {
            when (screen) {
                Screen.LIST -> moveTaskToBack(true)
                Screen.PROFILE, Screen.ABOUT -> screen = returnScreen
                else -> screen = Screen.LIST
            }
        }

        if (!default) {
            OnboardingScreen(onSetDefault = { roleLauncher.launch(requestDefaultIntent()) })
            return
        }
        when (screen) {
            Screen.LIST -> ThreadListScreen(
                vm = vm,
                onOpenThread = { openConversation(threadId = it.threadId) },
                onOpenProfile = {
                    returnScreen = Screen.LIST
                    profileThread = it
                    screen = Screen.PROFILE
                },
                onOpenPromotions = { screen = Screen.PROMOTIONS },
                onOpenVouchers = { screen = Screen.VOUCHERS },
                onNewChat = { screen = Screen.NEW_CHAT },
                onBlocked = { screen = Screen.BLOCKED },
                onAppearance = { screen = Screen.APPEARANCE },
                onFilterStudio = { screen = Screen.FILTER_STUDIO },
                onSettings = { screen = Screen.SETTINGS },
                onAbout = { returnScreen = Screen.LIST; screen = Screen.ABOUT }
            )
            Screen.PROMOTIONS -> PromotionsScreen(
                vm = vm,
                onBack = { screen = Screen.LIST },
                onOpenThread = { openConversation(threadId = it.threadId) },
                onOpenProfile = {
                    returnScreen = Screen.PROMOTIONS
                    profileThread = it
                    screen = Screen.PROFILE
                },
                onFilterStudio = { screen = Screen.FILTER_STUDIO }
            )
            Screen.VOUCHERS -> VouchersScreen(
                vm = vm,
                onBack = { screen = Screen.LIST },
                onOpenVoucher = { tid, mid -> openConversation(threadId = tid, highlightMessageId = mid) }
            )
            Screen.NEW_CHAT -> NewChatScreen(
                onBack = { screen = Screen.LIST },
                onPick = { screen = Screen.LIST; openConversation(address = it) }
            )
            Screen.BLOCKED -> BlockedScreen(
                vm = vm,
                onBack = { screen = Screen.LIST },
                onOpenThread = { openConversation(threadId = it.threadId) }
            )
            Screen.SETTINGS -> SettingsScreen(
                isDefault = default,
                onBack = { screen = Screen.LIST },
                onAppearance = { screen = Screen.APPEARANCE },
                onFilterStudio = { screen = Screen.FILTER_STUDIO },
                onChangeDefault = {
                    startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                },
                onBlocked = { screen = Screen.BLOCKED },
                onAbout = { returnScreen = Screen.SETTINGS; screen = Screen.ABOUT }
            )
            Screen.ABOUT -> AboutScreen(
                onBack = { screen = returnScreen }
            )
            Screen.APPEARANCE -> AppearanceScreen(
                onBack = { screen = Screen.LIST }
            )
            Screen.FILTER_STUDIO -> FilterStudioScreen(
                onBack = { screen = Screen.LIST }
            )
            Screen.PROFILE -> {
                val target = profileThread
                if (target == null) {
                    screen = returnScreen
                } else {
                    val live = (listState.personal + listState.promotions + listState.blocked)
                        .firstOrNull { it.threadId == target.threadId } ?: target
                    val primary = live.addresses.firstOrNull().orEmpty()
                    SenderProfileScreen(
                        threadId = live.threadId,
                        addresses = live.addresses,
                        displayName = live.displayName,
                        latestBody = live.snippet,
                        isBlocked = live.category == ThreadCategory.BLOCKED,
                        isPromo = live.category == ThreadCategory.PROMOTIONS,
                        isPinned = live.pinned,
                        onBack = { screen = returnScreen },
                        onCall = { number ->
                            runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) }
                        },
                        onToggleBlock = { alsoDelete ->
                            withContext(Dispatchers.IO) {
                                val ok = if (live.category == ThreadCategory.BLOCKED) {
                                    live.addresses.all { BlockedNumbers.unblock(context, it) }
                                } else {
                                    live.addresses.isNotEmpty() && live.addresses.all { BlockedNumbers.block(context, it) }
                                }
                                if (ok && alsoDelete) {
                                    SmsRepository.deleteThread(context, live.threadId)
                                }
                                vm.refresh()
                                ok
                            }
                        },
                        onDeleteThread = {
                            withContext(Dispatchers.IO) {
                                SmsRepository.deleteThread(context, live.threadId)
                                vm.refresh()
                            }
                        },
                        onTogglePromo = {
                            if (primary.isNotBlank()) {
                                val next = if (live.category == ThreadCategory.PROMOTIONS) SenderOverride.ALWAYS_ALLOW
                                else SenderOverride.ALWAYS_PROMO
                                FilterPreferences.setOverride(primary, next)
                            }
                        },
                        onTogglePin = {
                            FilterPreferences.togglePin(live.threadId)
                        },
                        onContactChanged = {
                            ContactsRepository.clearCache()
                            vm.refresh()
                        }
                    )
                }
            }
        }
    }
}
