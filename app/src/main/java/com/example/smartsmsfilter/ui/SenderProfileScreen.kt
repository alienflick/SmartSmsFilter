package com.example.smartsmsfilter.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.smartsmsfilter.sms.ContactsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SenderProfileScreen(
    threadId: Long,
    addresses: List<String>,
    displayName: String,
    latestBody: String,
    isBlocked: Boolean,
    isPromo: Boolean,
    isPinned: Boolean,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onToggleBlock: suspend (Boolean) -> Boolean,
    onDeleteThread: suspend () -> Unit,
    onTogglePromo: () -> Unit,
    onTogglePin: () -> Unit,
    onContactChanged: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val primary = addresses.firstOrNull().orEmpty()
    val isGroup = addresses.size > 1

    var refreshTick by remember { mutableIntStateOf(0) }
    var contactUri by remember { mutableStateOf<Uri?>(null) }
    var resolvedName by remember(displayName) { mutableStateOf(displayName) }
    var groupMembers by remember(addresses) { mutableStateOf<List<Triple<String, String?, Uri?>>>(emptyList()) }

    var blockDialog by remember { mutableStateOf(false) }
    var alsoDelete by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var trainDialog by remember { mutableStateOf(false) }

    val contactLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        ContactsRepository.clearCache()
        refreshTick++
        onContactChanged()
    }

    LaunchedEffect(primary, addresses, refreshTick) {
        withContext(Dispatchers.IO) {
            if (!isGroup && primary.isNotBlank()) {
                val uri = ContactsRepository.lookupContactUri(context, primary)
                val name = ContactsRepository.lookupName(context, primary)
                contactUri = uri
                resolvedName = name ?: displayName.ifBlank { primary }
            } else if (isGroup) {
                groupMembers = addresses.map { addr ->
                    Triple(
                        addr,
                        ContactsRepository.lookupName(context, addr),
                        ContactsRepository.lookupContactUri(context, addr)
                    )
                }
            }
        }
    }

    fun openContactFor(address: String, uri: Uri?) {
        val intent = if (uri != null) {
            Intent(Intent.ACTION_VIEW, uri)
        } else {
            Intent(ContactsContract.Intents.Insert.ACTION).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(ContactsContract.Intents.Insert.PHONE, address)
            }
        }
        runCatching { contactLauncher.launch(intent) }.onFailure {
            Toast.makeText(context, "Contacts app unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyNumber(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Phone", text))
        Toast.makeText(context, "Copied $text", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.detailsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Profile Header
            val isNumber = !isGroup && resolvedName == primary
            Avatar(
                name = resolvedName.ifBlank { primary },
                isNumber = isNumber || isGroup,
                size = 80.dp
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = resolvedName.ifBlank { "Unknown" },
                    style = MaterialTheme.typography.headlineSmall.copy(
                        textDirection = if (isNumber || resolvedName.trimStart().startsWith("+")) TextDirection.Ltr else TextDirection.Content
                    ),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = if (!isGroup && resolvedName == primary && primary.isNotBlank()) {
                        Modifier.clickable { copyNumber(primary) }
                    } else Modifier
                )
                if (!isGroup && primary.isNotBlank() && resolvedName != primary) {
                    Text(
                        text = primary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDirection = TextDirection.Ltr
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { copyNumber(primary) }
                    )
                }
            }

            if (contactUri != null || isBlocked || isPromo || isPinned) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (contactUri != null) {
                        AssistChip(onClick = { openContactFor(primary, contactUri) }, label = { Text(s.savedContact) })
                    }
                    if (isBlocked) {
                        AssistChip(onClick = {}, label = { Text(s.blockedChip) })
                    }
                    if (isPromo) {
                        AssistChip(onClick = {}, label = { Text(s.promoChip) })
                    }
                    if (isPinned) {
                        AssistChip(onClick = {}, label = { Text(s.pinnedChip) })
                    }
                }
            }

            // Quick Action Circles Row
            if (!isGroup && primary.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickActionCircle(
                        icon = Icons.Filled.Call,
                        label = s.callLabel,
                        onClick = { onCall(primary) }
                    )
                    QuickActionCircle(
                        icon = if (contactUri != null) Icons.Filled.Person else Icons.Filled.Add,
                        label = if (contactUri != null) s.viewContact else s.addContact,
                        onClick = { openContactFor(primary, contactUri) }
                    )
                    QuickActionCircle(
                        icon = if (isBlocked) Icons.Filled.Close else Icons.Filled.Warning,
                        label = if (isBlocked) s.unblock else s.block,
                        tint = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        onClick = {
                            if (isBlocked) {
                                scope.launch {
                                    if (!onToggleBlock(false)) {
                                        Toast.makeText(context, "Couldn't unblock.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                alsoDelete = false
                                blockDialog = true
                            }
                        }
                    )
                }
            }

            if (isGroup) {
                Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(
                            "People in this conversation (${addresses.size})",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        groupMembers.forEachIndexed { idx, (addr, name, uri) ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Avatar(name = name ?: addr, isNumber = name == null, size = 40.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(name ?: addr, style = MaterialTheme.typography.titleSmall)
                                    if (name != null) {
                                        Text(
                                            addr,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onCall(addr) }) {
                                    Icon(Icons.Filled.Call, contentDescription = "Call")
                                }
                                IconButton(onClick = { openContactFor(addr, uri) }) {
                                    Icon(
                                        if (uri != null) Icons.Filled.Person else Icons.Filled.Add,
                                        contentDescription = if (uri != null) "View contact" else "Add contact"
                                    )
                                }
                            }
                            if (idx < groupMembers.lastIndex) HorizontalDivider()
                        }
                    }
                }
            }

            // Options Card
            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column {
                    if (!isGroup && primary.isNotBlank()) {
                        ProfileOptionRow(
                            icon = if (contactUri != null) Icons.Filled.Person else Icons.Filled.Add,
                            title = if (contactUri != null) s.viewContact else s.addToContacts,
                            subtitle = if (contactUri != null) s.savedContact else primary,
                            onClick = { openContactFor(primary, contactUri) }
                        )
                        HorizontalDivider()
                        ProfileOptionRow(
                            icon = Icons.Filled.Info,
                            title = s.copyNumber,
                            subtitle = primary,
                            onClick = { copyNumber(primary) }
                        )
                        HorizontalDivider()
                    }
                    if (threadId > 0) {
                        ProfileOptionRow(
                            icon = Icons.Filled.Star,
                            title = if (isPinned) s.unpin else s.pinToTop,
                            subtitle = s.pinSub,
                            onClick = onTogglePin
                        )
                        HorizontalDivider()
                    }
                    if (primary.isNotBlank()) {
                        ProfileOptionRow(
                            icon = Icons.Filled.Notifications,
                            title = if (isPromo) s.moveToPersonal else s.moveToPromotions,
                            subtitle = if (isPromo) s.allowNotifSub else s.silencePromoSub,
                            onClick = onTogglePromo
                        )
                        HorizontalDivider()
                        ProfileOptionRow(
                            icon = Icons.Filled.Build,
                            title = s.trainMlTitle,
                            subtitle = s.trainMlSub,
                            onClick = { trainDialog = true }
                        )
                    }
                }
            }

            // Danger Actions Card
            if ((!isGroup && primary.isNotBlank()) || threadId > 0) {
                Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        if (!isGroup && primary.isNotBlank()) {
                            ProfileOptionRow(
                                icon = if (isBlocked) Icons.Filled.Close else Icons.Filled.Warning,
                                title = if (isBlocked) s.unblock else s.blockReportSpam,
                                subtitle = if (isBlocked) s.unblockSub else s.blockSpamSub,
                                tint = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                onClick = {
                                    if (isBlocked) {
                                        scope.launch {
                                            if (!onToggleBlock(false)) {
                                                Toast.makeText(context, "Couldn't unblock.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } else {
                                        alsoDelete = false
                                        blockDialog = true
                                    }
                                }
                            )
                            if (threadId > 0) HorizontalDivider()
                        }
                        if (threadId > 0) {
                            ProfileOptionRow(
                                icon = Icons.Filled.Delete,
                                title = s.deleteThreadTitle,
                                subtitle = s.deleteConvSub,
                                tint = MaterialTheme.colorScheme.error,
                                onClick = { deleteDialog = true }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (blockDialog) {
        AlertDialog(
            onDismissRequest = { blockDialog = false },
            title = { Text("Block ${resolvedName.ifBlank { primary }}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("New messages from this number will be dropped, and its calls will be blocked too.")
                    if (threadId > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = alsoDelete, onCheckedChange = { alsoDelete = it })
                            Spacer(Modifier.width(4.dp))
                            Text("Also delete conversation")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val deleteToo = alsoDelete
                    blockDialog = false
                    scope.launch {
                        val ok = onToggleBlock(deleteToo)
                        if (!ok) {
                            Toast.makeText(
                                context,
                                "Couldn't block. Make sure Messages is the default SMS app.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else if (deleteToo) {
                            onBack()
                        }
                    }
                }) { Text("Block") }
            },
            dismissButton = {
                TextButton(onClick = { blockDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (deleteDialog) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text("Delete conversation?") },
            text = { Text("All messages with ${resolvedName.ifBlank { primary }} will be deleted from this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteDialog = false
                    scope.launch {
                        onDeleteThread()
                        onBack()
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (trainDialog) {
        TrainPatternDialog(
            sender = primary,
            body = latestBody,
            onDismiss = { trainDialog = false }
        )
    }
}

@Composable
private fun QuickActionCircle(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = tint.copy(alpha = 0.14f),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint)
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ProfileOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tint)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
