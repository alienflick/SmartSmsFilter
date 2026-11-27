package com.example.smartsmsfilter.filter

import kotlin.math.exp
import kotlin.math.ln

data class MlPrediction(
    val promoProbability: Float,
    val topFeatures: List<String>,
    val hasTrainedSignal: Boolean
)

data class TrainingSample(
    val sender: String,
    val preview: String,
    val isPromo: Boolean,
    val timestamp: Long
)

class OnDeviceMlModel {
    var promoDocs: Int = 0
        private set
    var personalDocs: Int = 0
        private set

    private val promoCounts = HashMap<String, Int>()
    private val personalCounts = HashMap<String, Int>()
    private val historyList = ArrayList<TrainingSample>()

    private val structuralPriors = mapOf(
        "__PAT_CRA_OPTOUT__" to 0.45,
        "__PAT_SHORT_URL__" to 0.35,
        "__PAT_PERCENT__" to 0.25,
        "__PAT_SENDER_AD_GATEWAY__" to 0.25,
        "__PAT_OTP_SHAPE__" to -0.90,
        "__PAT_BANK_SHAPE__" to -0.80
    )

    @Synchronized
    fun train(
        sender: String,
        body: String,
        isPromo: Boolean,
        weight: Int = 2,
        timestamp: Long = System.currentTimeMillis()
    ): List<String> {
        val extracted = SmsFeatureExtractor.extract(sender, body)
        if (isPromo) promoDocs++ else personalDocs++
        val target = if (isPromo) promoCounts else personalCounts

        val distinctTokens = extracted.tokens.distinct()
        for (tok in distinctTokens) {
            val delta = if (tok.startsWith("__PAT_")) weight + 1 else weight
            target[tok] = (target[tok] ?: 0) + delta
        }

        historyList.add(
            0,
            TrainingSample(
                sender = sender.take(48),
                preview = body.replace('\n', ' ').trim().take(120),
                isPromo = isPromo,
                timestamp = timestamp
            )
        )
        while (historyList.size > MAX_HISTORY) {
            historyList.removeAt(historyList.lastIndex)
        }

        return (extracted.structuralPatterns + extracted.candidateKeywords.take(4)).distinct()
    }

    @Synchronized
    fun predict(sender: String, body: String): MlPrediction {
        val totalDocs = promoDocs + personalDocs
        if (totalDocs == 0) {
            return MlPrediction(0.5f, emptyList(), hasTrainedSignal = false)
        }

        val extracted = SmsFeatureExtractor.extract(sender, body)
        val vocabSize = (promoCounts.keys + personalCounts.keys).size.coerceAtLeast(1)
        val totalPromoTok = promoCounts.values.sum().toDouble()
        val totalPersonalTok = personalCounts.values.sum().toDouble()

        var logit = ln((promoDocs + 1.0) / (personalDocs + 1.0))
        var matchedTrainedTokens = 0
        val contributors = ArrayList<Pair<String, Double>>()

        for (tok in extracted.tokens.distinct()) {
            val pCount = promoCounts[tok] ?: 0
            val nCount = personalCounts[tok] ?: 0
            if (pCount > 0 || nCount > 0) {
                matchedTrainedTokens++
                val pPromo = (pCount + 1.0) / (totalPromoTok + vocabSize)
                val pPersonal = (nCount + 1.0) / (totalPersonalTok + vocabSize)
                val delta = ln(pPromo / pPersonal)
                logit += delta
                if (delta > 0.05) {
                    contributors.add(SmsFeatureExtractor.labelForFeature(tok) to delta)
                }
            } else {
                structuralPriors[tok]?.let { logit += it }
            }
        }

        val clamped = logit.coerceIn(-12.0, 12.0)
        val prob = (1.0 / (1.0 + exp(-clamped))).toFloat()
        val top = contributors.sortedByDescending { it.second }.map { it.first }.distinct().take(5)

        return MlPrediction(
            promoProbability = prob,
            topFeatures = top,
            hasTrainedSignal = matchedTrainedTokens > 0
        )
    }

    @Synchronized
    fun topLearnedPromoTerms(limit: Int = 12): List<String> {
        return promoCounts.entries
            .map { (tok, pCount) -> tok to (pCount - (personalCounts[tok] ?: 0)) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { SmsFeatureExtractor.labelForFeature(it.first) }
            .distinct()
            .take(limit)
    }

    @Synchronized
    fun vocabularySize(): Int = (promoCounts.keys + personalCounts.keys).size

    @Synchronized
    fun history(): List<TrainingSample> = historyList.toList()

    @Synchronized
    fun reset() {
        promoDocs = 0
        personalDocs = 0
        promoCounts.clear()
        personalCounts.clear()
        historyList.clear()
    }

    @Synchronized
    fun serialize(): String {
        val sb = StringBuilder()
        sb.append("HEADER\t").append(promoDocs).append('\t').append(personalDocs).append('\n')
        val allKeys = (promoCounts.keys + personalCounts.keys).sorted()
        for (k in allKeys) {
            sb.append("FEAT\t")
                .append(escape(k)).append('\t')
                .append(promoCounts[k] ?: 0).append('\t')
                .append(personalCounts[k] ?: 0).append('\n')
        }
        for (h in historyList) {
            sb.append("HIST\t")
                .append(h.timestamp).append('\t')
                .append(if (h.isPromo) 1 else 0).append('\t')
                .append(escape(h.sender)).append('\t')
                .append(escape(h.preview)).append('\n')
        }
        return sb.toString()
    }

    companion object {
        private const val MAX_HISTORY = 50

        private fun escape(s: String): String =
            s.replace("\\", "\\\\")
                .replace("\t", "\\t")
                .replace("\n", "\\n")
                .replace("\r", "\\r")

        private fun unescape(s: String): String {
            val sb = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        't' -> sb.append('\t')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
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

        fun deserialize(raw: String): OnDeviceMlModel {
            val model = OnDeviceMlModel()
            if (raw.isBlank()) return model
            for (line in raw.lineSequence()) {
                if (line.isBlank()) continue
                val parts = line.split('\t')
                when (parts.firstOrNull()) {
                    "HEADER" -> if (parts.size >= 3) {
                        model.promoDocs = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: 0
                        model.personalDocs = parts[2].toIntOrNull()?.coerceAtLeast(0) ?: 0
                    }
                    "FEAT" -> if (parts.size >= 4) {
                        val tok = unescape(parts[1])
                        val p = parts[2].toIntOrNull() ?: 0
                        val n = parts[3].toIntOrNull() ?: 0
                        if (p > 0) model.promoCounts[tok] = p
                        if (n > 0) model.personalCounts[tok] = n
                    }
                    "HIST" -> if (parts.size >= 5) {
                        val ts = parts[1].toLongOrNull() ?: 0L
                        val promo = parts[2] == "1"
                        val sender = unescape(parts[3])
                        val preview = unescape(parts[4])
                        if (model.historyList.size < MAX_HISTORY) {
                            model.historyList.add(TrainingSample(sender, preview, promo, ts))
                        }
                    }
                }
            }
            return model
        }
    }
}
