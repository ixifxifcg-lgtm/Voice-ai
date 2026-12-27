package com.example.voice

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.example.data.local.VoiceTurnDao
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

data class OfflineReply(
    val text: String,
    val isOfflineQueuedForCloud: Boolean
)

class OfflineVoiceEngine(
    private val context: Context,
    private val voiceTurnDao: VoiceTurnDao
) {
    private val numFormat = DecimalFormat("#,##0.##")

    suspend fun respond(prompt: String): OfflineReply {
        val raw = prompt.trim()
        val lower = raw.lowercase(Locale.getDefault())

        // 1. Greetings / Identity
        if (lower.matches(Regex("^(hi|hello|hey|good morning|good afternoon|good evening|yo)\\b.*"))) {
            return OfflineReply(
                text = "Hey! PulseVoice is running in instant offline mode. Ask me the time, math, unit conversions, battery status, or search your saved voice memory.",
                isOfflineQueuedForCloud = false
            )
        }
        if ("who made you" in lower || "who created you" in lower || "who built you" in lower) {
            return OfflineReply(
                text = "PulseVoice was created by Viraj Kumar Sinha as an ultra-low-latency voice AI assistant with offline support.",
                isOfflineQueuedForCloud = false
            )
        }
        if ("what can you do offline" in lower || "offline help" in lower || lower == "help") {
            return OfflineReply(
                text = "Offline I can give you the time and date, solve math and percentages, convert temperature, distance, and weight, check battery level, guide quick breathing resets, and recall your saved voice history.",
                isOfflineQueuedForCloud = false
            )
        }

        // 2. Time & Date
        if (Regex("\\b(what time|current time|time is it|tell me the time)\\b").containsMatchIn(lower)) {
            val formatted = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return OfflineReply("It is currently $formatted.", false)
        }
        if (Regex("\\b(what day|today's date|what date|current date|day of the week)\\b").containsMatchIn(lower)) {
            val formatted = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
            return OfflineReply("Today is $formatted.", false)
        }

        // 3. Battery Status
        if ("battery" in lower) {
            val pct = readBatteryPercent()
            return if (pct != null) {
                OfflineReply("Your device battery is at $pct percent.", false)
            } else {
                OfflineReply("Battery telemetry is unavailable on this device.", false)
            }
        }

        // 4. Breathing / Focus utility
        if ("breathing" in lower || "calm" in lower || "relax" in lower || "stress" in lower) {
            return OfflineReply(
                text = "Try box breathing with me: inhale slowly for 4 seconds, hold for 4 seconds, exhale for 4 seconds, and rest for 4 seconds. Repeat four cycles to reset your focus.",
                isOfflineQueuedForCloud = false
            )
        }

        // 5. Unit Conversions
        tryUnitConversion(lower)?.let { conversion ->
            return OfflineReply(conversion, false)
        }

        // 6. Math & Percentages
        tryEvaluateMath(lower)?.let { mathAnswer ->
            return OfflineReply(mathAnswer, false)
        }

        // 7. Offline Voice Memory Search
        if ("remember" in lower || "last time" in lower || "history" in lower || "earlier" in lower || "we talk" in lower) {
            val keywords = lower
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length > 3 && it !in setOf("remember", "earlier", "about", "what", "when", "history", "talked") }
            val matches = if (keywords.isNotEmpty()) {
                voiceTurnDao.searchTurns(keywords.first())
            } else {
                voiceTurnDao.getRecentTurns(3)
            }
            if (matches.isNotEmpty()) {
                val latest = matches.first()
                return OfflineReply(
                    text = "From your local voice memory: you asked \"${latest.userText}\" and I replied: ${latest.assistantText}",
                    isOfflineQueuedForCloud = false
                )
            }
        }

        // 8. Built-in Offline Quick Knowledge
        findOfflineKnowledge(lower)?.let { answer ->
            return OfflineReply(answer, false)
        }

        // 9. Also check if similar question was already answered in Room
        val words = lower.replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 4 }
        for (word in words.take(3)) {
            val past = voiceTurnDao.searchTurns(word)
            if (past.isNotEmpty()) {
                val hit = past.first()
                return OfflineReply(
                    text = "You are offline right now, but from your saved local memory: ${hit.assistantText}",
                    isOfflineQueuedForCloud = true
                )
            }
        }

        // 10. Honest offline fallback with one-tap cloud retry option
        return OfflineReply(
            text = "You're currently offline, so live Gemini reasoning is paused. I saved this prompt—tap Ask Gemini Online once you reconnect, or ask me for time, math, conversions, or saved memory right now.",
            isOfflineQueuedForCloud = true
        )
    }

    private fun readBatteryPercent(): Int? {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) (level * 100) / scale else null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryUnitConversion(lower: String): String? {
        // Temperature: e.g. "72 f to c" or "25 celsius to fahrenheit"
        val tempRegex = Regex("(-?\\d+(?:\\.\\d+)?)\\s*°?\\s*(f|fahrenheit|c|celsius)\\s+(?:to|in)\\s+(c|celsius|f|fahrenheit)")
        tempRegex.find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return@let
            val from = m.groupValues[2].first()
            val to = m.groupValues[3].first()
            if (from == 'f' && to == 'c') {
                val c = (v - 32.0) * 5.0 / 9.0
                return "${numFormat.format(v)} degrees Fahrenheit is ${numFormat.format(c)} degrees Celsius."
            }
            if (from == 'c' && to == 'f') {
                val f = (v * 9.0 / 5.0) + 32.0
                return "${numFormat.format(v)} degrees Celsius is ${numFormat.format(f)} degrees Fahrenheit."
            }
        }

        // Distance: km <-> miles
        val distRegex = Regex("(-?\\d+(?:\\.\\d+)?)\\s*(km|kilometers|kilometres|mi|miles)\\s+(?:to|in)\\s+(km|kilometers|kilometres|mi|miles)")
        distRegex.find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return@let
            val from = m.groupValues[2]
            val to = m.groupValues[3]
            val fromKm = from.startsWith("k")
            val toKm = to.startsWith("k")
            if (fromKm && !toKm) {
                return "${numFormat.format(v)} kilometers is ${numFormat.format(v * 0.621371)} miles."
            }
            if (!fromKm && toKm) {
                return "${numFormat.format(v)} miles is ${numFormat.format(v * 1.60934)} kilometers."
            }
        }

        // Weight: kg <-> lbs
        val weightRegex = Regex("(-?\\d+(?:\\.\\d+)?)\\s*(kg|kilograms|lb|lbs|pounds)\\s+(?:to|in)\\s+(kg|kilograms|lb|lbs|pounds)")
        weightRegex.find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return@let
            val fromKg = m.groupValues[2].startsWith("k")
            val toKg = m.groupValues[3].startsWith("k")
            if (fromKg && !toKg) {
                return "${numFormat.format(v)} kilograms is ${numFormat.format(v * 2.20462)} pounds."
            }
            if (!fromKg && toKg) {
                return "${numFormat.format(v)} pounds is ${numFormat.format(v * 0.453592)} kilograms."
            }
        }
        return null
    }

    private fun tryEvaluateMath(lower: String): String? {
        // Percentage: "15 percent of 240"
        val pctRegex = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent)\\s+of\\s+(\\d+(?:\\.\\d+)?)")
        pctRegex.find(lower)?.let { m ->
            val p = m.groupValues[1].toDoubleOrNull() ?: return@let
            val base = m.groupValues[2].toDoubleOrNull() ?: return@let
            return "${numFormat.format(p)} percent of ${numFormat.format(base)} is ${numFormat.format((p / 100.0) * base)}."
        }

        // Square root
        val sqrtRegex = Regex("square root of\\s+(\\d+(?:\\.\\d+)?)")
        sqrtRegex.find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return@let
            return "The square root of ${numFormat.format(v)} is ${numFormat.format(sqrt(v))}."
        }

        // Spoken arithmetic normalization
        val normalized = lower
            .replace("what is", "")
            .replace("calculate", "")
            .replace("compute", "")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("multiplied by", "*")
            .replace("times", "*")
            .replace(" x ", " * ")
            .replace("divided by", "/")
            .replace("over", "/")
            .replace("?", "")
            .trim()

        if (!normalized.matches(Regex("[0-9.+\\-*/()\\s]+"))) return null
        if (!normalized.any { it in setOf('+', '-', '*', '/') }) return null

        return try {
            val result = SimpleMathParser(normalized).parse()
            if (result.isNaN() || result.isInfinite()) {
                "That cannot be divided by zero."
            } else {
                "The answer is ${numFormat.format(result)}."
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun findOfflineKnowledge(lower: String): String? {
        return when {
            "speed of light" in lower ->
                "The speed of light in a vacuum is approximately 299,792 kilometers per second."
            "pomodoro" in lower ->
                "The Pomodoro technique alternates 25 minutes of deep single-task focus with a 5-minute break, plus a longer 15-to-30-minute break after four rounds."
            "low latency" in lower || "ultra-low latency" in lower ->
                "PulseVoice cuts latency by streaming tokens with minimal thinking overhead, starting speech synthesis on the first completed clause, and falling back instantly to local execution offline."
            else -> null
        }
    }
}

private class SimpleMathParser(private val expr: String) {
    private var pos = -1
    private var ch = 0

    fun parse(): Double {
        nextChar()
        val x = parseExpression()
        if (pos < expr.length) throw IllegalArgumentException("Unexpected char")
        return x
    }

    private fun nextChar() {
        ch = if (++pos < expr.length) expr[pos].code else -1
    }

    private fun eat(charToEat: Int): Boolean {
        while (ch == ' '.code) nextChar()
        if (ch == charToEat) {
            nextChar()
            return true
        }
        return false
    }

    private fun parseExpression(): Double {
        var x = parseTerm()
        while (true) {
            when {
                eat('+'.code) -> x += parseTerm()
                eat('-'.code) -> x -= parseTerm()
                else -> return x
            }
        }
    }

    private fun parseTerm(): Double {
        var x = parseFactor()
        while (true) {
            when {
                eat('*'.code) -> x *= parseFactor()
                eat('/'.code) -> x /= parseFactor()
                else -> return x
            }
        }
    }

    private fun parseFactor(): Double {
        if (eat('+'.code)) return parseFactor()
        if (eat('-'.code)) return -parseFactor()
        var x: Double
        val startPos = pos
        if (eat('('.code)) {
            x = parseExpression()
            eat(')'.code)
        } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
            while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
            x = expr.substring(startPos, pos).toDouble()
        } else {
            throw IllegalArgumentException("Unexpected character")
        }
        return x
    }
}
