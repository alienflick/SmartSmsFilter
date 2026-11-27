package com.example.smartsmsfilter.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.filter.FilterEngine
import com.example.smartsmsfilter.filter.SenderOverride
import com.example.smartsmsfilter.filter.SmsFeatureExtractor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainPatternDialog(
    sender: String,
    body: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val customRules = remember { FilterPreferences.currentCustomRules() }
    val detailed = remember(sender, body) {
        FilterEngine().classifyDetailed(sender, body, customRules, MlRepository.model)
    }
    val extracted = remember(sender, body) {
        SmsFeatureExtractor.extract(sender, body)
    }
    var selectedWords by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.trainMlTitle) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Current: ${detailed.decision.category} · Rules ${(detailed.ruleScore * 100).toInt()}% · ML ${(detailed.mlProbability * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    detailed.decision.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (extracted.structuralPatterns.isNotEmpty()) {
                    Text("Detected patterns", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        extracted.structuralPatterns.forEach { pat ->
                            SuggestionChip(onClick = {}, label = { Text(pat) })
                        }
                    }
                }

                if (extracted.candidateKeywords.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Tap words from this SMS to save as a rule:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        extracted.candidateKeywords.forEach { kw ->
                            val selected = selectedWords.contains(kw)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedWords = if (selected) selectedWords - kw else selectedWords + kw
                                },
                                label = { Text(kw) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = selectedWords.isNotEmpty(),
                            onClick = {
                                selectedWords.forEach { FilterPreferences.addPromoWord(it) }
                                Toast.makeText(context, "Added ${selectedWords.size} promo word(s)", Toast.LENGTH_SHORT).show()
                                selectedWords = emptySet()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.addPromoBtn) }
                        OutlinedButton(
                            enabled = selectedWords.isNotEmpty(),
                            onClick = {
                                selectedWords.forEach { FilterPreferences.addSafeWord(it) }
                                Toast.makeText(context, "Added ${selectedWords.size} safe word(s)", Toast.LENGTH_SHORT).show()
                                selectedWords = emptySet()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.addSafeBtn) }
                    }
                }

                extracted.senderPrefix?.let { prefix ->
                    OutlinedButton(
                        onClick = {
                            FilterPreferences.addSenderPattern("$prefix*")
                            Toast.makeText(context, "Added sender pattern $prefix*", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add sender pattern $prefix*")
                    }
                }

                HorizontalDivider()
                Text(s.teachMlTitle, style = MaterialTheme.typography.labelMedium)
                Button(
                    onClick = {
                        val learned = MlRepository.train(sender, body, isPromo = true)
                        if (sender.isNotBlank()) {
                            FilterPreferences.setOverride(sender, SenderOverride.ALWAYS_PROMO)
                        }
                        Toast.makeText(
                            context,
                            "Trained ML as Promo (${learned.size} features learned)",
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(s.promoFilterMark) }

                OutlinedButton(
                    onClick = {
                        val learned = MlRepository.train(sender, body, isPromo = false)
                        if (sender.isNotBlank()) {
                            FilterPreferences.setOverride(sender, SenderOverride.ALWAYS_ALLOW)
                        }
                        Toast.makeText(
                            context,
                            "Trained ML as Personal (${learned.size} features learned)",
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(s.notPromoAllowMark) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )
}
