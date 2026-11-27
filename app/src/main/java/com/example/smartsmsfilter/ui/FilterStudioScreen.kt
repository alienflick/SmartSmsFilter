package com.example.smartsmsfilter.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.filter.FilterEngine
import com.example.smartsmsfilter.filter.FilterSensitivity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterStudioScreen(onBack: () -> Unit) {
    val s = LocalAppStrings.current
    val filterEnabled by FilterPreferences.filterEnabled.collectAsState()
    val customRules by FilterPreferences.customRules.collectAsState()
    val mlVersion by MlRepository.version.collectAsState()

    val promoDocs = remember(mlVersion) { MlRepository.model.promoDocs }
    val personalDocs = remember(mlVersion) { MlRepository.model.personalDocs }
    val vocabSize = remember(mlVersion) { MlRepository.model.vocabularySize() }
    val learnedTerms = remember(mlVersion) { MlRepository.model.topLearnedPromoTerms(12) }

    var newPromoWord by remember { mutableStateOf("") }
    var newSafeWord by remember { mutableStateOf("") }
    var newSenderPattern by remember { mutableStateOf("") }
    var testSender by remember { mutableStateOf("9830001234") }
    var testBody by remember { mutableStateOf("") }
    var resetDialog by remember { mutableStateOf(false) }

    val testResult = remember(testSender, testBody, customRules, mlVersion) {
        if (testBody.isBlank()) null
        else FilterEngine.shared.classifyDetailed(testSender, testBody, customRules, MlRepository.model)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.smartFilterAndMl) },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.sortPromotionsTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        s.sortPromotionsSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = filterEnabled, onCheckedChange = { FilterPreferences.setFilterEnabled(it) })
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(s.detectionSensitivity, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        FilterSensitivity.CONSERVATIVE to s.sensConservative,
                        FilterSensitivity.BALANCED to s.sensBalanced,
                        FilterSensitivity.AGGRESSIVE to s.sensAggressive
                    ).forEach { (sens, label) ->
                        FilterChip(
                            selected = customRules.sensitivity == sens,
                            onClick = { FilterPreferences.setSensitivity(sens) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // On-Device ML Card
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.onDeviceMlTitle, style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { resetDialog = true }) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(s.reset)
                        }
                    }
                    Text(
                        "Trained samples: $promoDocs promo · $personalDocs personal · $vocabSize features",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (learnedTerms.isEmpty()) {
                        Text(
                            "Long-press any SMS bubble in a chat and tap 'Train ML / Add pattern' to teach the model.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("Top learned promo patterns:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            learnedTerms.forEach { term ->
                                SuggestionChip(onClick = {}, label = { Text(term) })
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            WordRuleEditor(
                title = s.promoWordsTitle,
                subtitle = "Messages containing these words always go to Promotions.",
                placeholder = "e.g. لیزر, کلینیک, وام فوری",
                input = newPromoWord,
                onInputChange = { newPromoWord = it },
                onAdd = {
                    if (newPromoWord.isNotBlank()) {
                        FilterPreferences.addPromoWord(newPromoWord)
                        newPromoWord = ""
                    }
                },
                items = customRules.promoWords.sorted(),
                onRemove = { FilterPreferences.removePromoWord(it) }
            )

            WordRuleEditor(
                title = s.safeWordsTitle,
                subtitle = "Messages containing these words stay in Personal.",
                placeholder = "e.g. نوبت دکتر, مدرسه",
                input = newSafeWord,
                onInputChange = { newSafeWord = it },
                onAdd = {
                    if (newSafeWord.isNotBlank()) {
                        FilterPreferences.addSafeWord(newSafeWord)
                        newSafeWord = ""
                    }
                },
                items = customRules.safeWords.sorted(),
                onRemove = { FilterPreferences.removeSafeWord(it) }
            )

            WordRuleEditor(
                title = s.senderPatternsTitle,
                subtitle = "Prefix or wildcard (*), e.g. 983000* or 50004*.",
                placeholder = "e.g. 983000*",
                input = newSenderPattern,
                onInputChange = { newSenderPattern = it },
                onAdd = {
                    if (newSenderPattern.isNotBlank()) {
                        FilterPreferences.addSenderPattern(newSenderPattern)
                        newSenderPattern = ""
                    }
                },
                items = customRules.promoSenderPatterns.sorted(),
                onRemove = { FilterPreferences.removeSenderPattern(it) }
            )

            HorizontalDivider()

            // Live Pattern Tester
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.testFilterTitle, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = testSender,
                    onValueChange = { testSender = it },
                    label = { Text("Sender") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val bodyRtl = isRtlText(testBody)
                CompositionLocalProvider(LocalLayoutDirection provides if (bodyRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = testBody,
                        onValueChange = { testBody = it },
                        label = { Text("Paste or type sample SMS") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (testResult != null) {
                    val suppress = testResult.decision.suppress
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (suppress) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${testResult.decision.category} · ${if (suppress) "Moves to Promotions" else "Stays in Personal"}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Rule score: ${(testResult.ruleScore * 100).toInt()}% · ML promo: ${(testResult.mlProbability * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(testResult.decision.reason, style = MaterialTheme.typography.bodySmall)
                            if (testResult.detectedPatterns.isNotEmpty()) {
                                Text(
                                    "Patterns: ${testResult.detectedPatterns.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (resetDialog) {
        AlertDialog(
            onDismissRequest = { resetDialog = false },
            title = { Text("Reset ML model?") },
            text = { Text("This clears learned ML weights and training counts. Your custom words and sender patterns will be kept.") },
            confirmButton = {
                TextButton(onClick = {
                    resetDialog = false
                    MlRepository.reset()
                }) { Text(s.reset) }
            },
            dismissButton = {
                TextButton(onClick = { resetDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordRuleEditor(
    title: String,
    subtitle: String,
    placeholder: String,
    input: String,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
    items: List<String>,
    onRemove: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val rtl = isRtlText(input)
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            IconButton(onClick = onAdd, enabled = input.isNotBlank()) {
                Icon(Icons.Filled.Add, contentDescription = "Add")
            }
        }
        if (items.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items.forEach { item ->
                    InputChip(
                        selected = true,
                        onClick = { onRemove(item) },
                        label = { Text(item) },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }
    }
}
