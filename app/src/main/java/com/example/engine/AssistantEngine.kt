package com.example.engine

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import com.example.data.AssistantStorage
import com.example.model.CommandKind
import com.example.model.NoteItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface CommandOutcome {
    data class Local(
        val text: String,
        val kind: CommandKind,
        val sourceBadge: String? = null,
        val updatedNotes: List<NoteItem>? = null,
        val isError: Boolean = false,
        val expectFollowUp: Boolean = false
    ) : CommandOutcome

    data class AskAi(val prompt: String) : CommandOutcome
    data object OpenCamera : CommandOutcome
    data object QueryWeather : CommandOutcome
}

sealed interface WakeParseResult {
    data object None : WakeParseResult
    data object WakeOnly : WakeParseResult
    data class WakeWithCommand(val command: String) : WakeParseResult
}

class AssistantEngine(
    private val context: Context,
    private val storage: AssistantStorage,
    val phoneController: PhoneActionController = PhoneActionController(context)
) {

    private val addNoteRegex = Regex("^(?:নোট|নোট করো|নোট রাখো|note|add note|ডায়েরি)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val calcRegex = Regex("^(?:calculate|calc|গণনা|হিসাব|ক্যালকুলেট)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val searchRegex = Regex("^(?:search|google|খোঁজো|সার্চ করো|সার্চ|গুগলে খোঁজো|গুগলে)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val openPrefixRegex = Regex("^(?:open|launch|start|run)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val openSuffixRegex = Regex("(.+?)\\s+(?:খোলো|খুলে দাও|চালু করো|ওপেন করো|চালাও)[।.!?]*$")
    private val playSongRegex = Regex("^(?:গান চালাও|গান শোনাও|play song|play music|play)\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val callRegex = Regex("^(?:কল করো|ফোন করো|ডায়াল করো|call|dial)\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val smsRegex = Regex("^(?:মেসেজ পাঠাও|এসএমএস পাঠাও|sms|send sms)\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val mapRegex = Regex("^(?:ম্যাপে|রাস্তা দেখাও|navigate to|directions to|map)\\s+(.+)", RegexOption.IGNORE_CASE)

    private val knownAppPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "ইউটিউব" to "com.google.android.youtube",
        "facebook" to "com.facebook.katana",
        "ফেসবুক" to "com.facebook.katana",
        "whatsapp" to "com.whatsapp",
        "হোয়াটসঅ্যাপ" to "com.whatsapp",
        "chrome" to "com.android.chrome",
        "ক্রোম" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "জিমেইল" to "com.google.android.gm",
        "calculator" to "com.google.android.calculator",
        "ক্যালকুলেটর" to "com.google.android.calculator",
        "maps" to "com.google.android.apps.maps",
        "ম্যাপস" to "com.google.android.apps.maps",
        "phone" to "com.android.dialer",
        "ফোন" to "com.android.dialer",
        "messages" to "com.google.android.apps.messaging",
        "মেসেজ" to "com.google.android.apps.messaging",
        "telegram" to "org.telegram.messenger",
        "টেলিগ্রাম" to "org.telegram.messenger",
        "instagram" to "com.instagram.android",
        "ইনস্টাগ্রাম" to "com.instagram.android",
        "spotify" to "com.spotify.music",
        "স্পটিফাই" to "com.spotify.music",
        "clock" to "com.google.android.deskclock",
        "ঘড়ি" to "com.google.android.deskclock"
    )

    private var wakeReplyIndex = 0

    private val bnWakeReplies = listOf(
        "জি, বলুন! আমি মিম, শুনছি। কী করতে হবে?",
        "হ্যালো! আমি মিম। বলুন, কীভাবে সাহায্য করতে পারি?",
        "জি বলুন, আপনার কথা শুনছি!"
    )

    private val enWakeReplies = listOf(
        "Yes, I'm Mim! I'm listening. How can I help you?",
        "Hello! Mim here. What can I do for you?"
    )

    fun nextWakeReply(speechLangTag: String): String {
        val pool = if (speechLangTag.startsWith("en", ignoreCase = true)) enWakeReplies else bnWakeReplies
        val reply = pool[wakeReplyIndex % pool.size]
        wakeReplyIndex += 1
        return reply
    }

    fun processCommand(rawText: String, speechLangTag: String): CommandOutcome {
        val original = rawText.trim()
        val text = when (val wake = parseWakePhrase(original)) {
            is WakeParseResult.WakeOnly -> {
                return CommandOutcome.Local(
                    text = nextWakeReply(speechLangTag),
                    kind = CommandKind.GENERAL,
                    sourceBadge = "মিম",
                    expectFollowUp = true
                )
            }

            is WakeParseResult.WakeWithCommand -> wake.command
            is WakeParseResult.None -> original
        }

        val normalized = normalizeBengaliDigits(text)
        val lower = normalized.lowercase(Locale.ROOT)
        val cleaned = lower.trimEnd('!', '.', '।', '?')
        val displayLocale = Locale.forLanguageTag(speechLangTag)

        // Identity questions
        if (cleaned.contains("তোমার নাম কি") ||
            cleaned.contains("তোমার নাম কী") ||
            cleaned == "তুমি কে" ||
            cleaned.contains("what is your name") ||
            cleaned == "who are you"
        ) {
            return CommandOutcome.Local(
                text = if (speechLangTag.startsWith("en", ignoreCase = true)) {
                    "My name is Mim! I am your voice assistant and I can help control your phone."
                } else {
                    "আমার নাম মিম! আমি আপনার ভয়েস অ্যাসিস্ট্যান্ট। আপনার কথামতো ফোনের সব কাজ করে দিতে পারি।"
                },
                kind = CommandKind.GENERAL,
                sourceBadge = "মিম"
            )
        }

        // In-app Camera Vision / Scan
        if (cleaned.contains("ক্যামেরা খোলো") ||
            cleaned.contains("ক্যামেরা অন করো") ||
            cleaned.contains("ক্যামেরা চালু করো") ||
            cleaned.contains("ক্যামেরা দেখাও") ||
            cleaned.contains("ক্যামেরায় দেখো") ||
            cleaned.contains("স্ক্যান করো") ||
            cleaned.contains("open camera") ||
            cleaned.contains("start camera") ||
            cleaned.contains("camera vision") ||
            cleaned == "ক্যামেরা" ||
            cleaned == "স্ক্যান"
        ) {
            return CommandOutcome.OpenCamera
        }

        // Flashlight / Torch control
        if (containsAny(lower, "টর্চ জ্বালাও", "টর্চ অন", "টর্চ চালু", "ফ্ল্যাশলাইট চালু", "ফ্ল্যাশ জ্বালাও", "ফ্ল্যাশ অন", "লাইট জ্বালাও", "লাইট অন", "flashlight on", "torch on", "turn on flashlight", "turn on torch")) {
            return phoneController.setFlashlight(true)
        }
        if (containsAny(lower, "টর্চ বন্ধ", "টর্চ অফ", "ফ্ল্যাশলাইট বন্ধ", "ফ্ল্যাশ বন্ধ", "ফ্ল্যাশ অফ", "লাইট বন্ধ", "লাইট অফ", "flashlight off", "torch off", "turn off flashlight", "turn off torch")) {
            return phoneController.setFlashlight(false)
        }

        // Volume controls
        if (containsAny(lower, "ফুল সাউন্ড", "ভলিউম ফুল", "সর্বোচ্চ সাউন্ড", "volume max", "max volume", "full volume")) {
            return phoneController.adjustVolume(PhoneActionController.VolumeAction.MAX)
        }
        if (containsAny(lower, "মিউট করো", "সাউন্ড বন্ধ", "ভলিউম বন্ধ", "mute", "sound off")) {
            return phoneController.adjustVolume(PhoneActionController.VolumeAction.MUTE)
        }
        if (containsAny(lower, "ভলিউম বাড়াও", "সাউন্ড বাড়াও", "আওয়াজ বাড়াও", "volume up", "increase volume", "louder")) {
            return phoneController.adjustVolume(PhoneActionController.VolumeAction.UP)
        }
        if (containsAny(lower, "ভলিউম কমাও", "সাউন্ড কমাও", "আওয়াজ কমাও", "volume down", "decrease volume", "quieter")) {
            return phoneController.adjustVolume(PhoneActionController.VolumeAction.DOWN)
        }

        // Ringer modes
        if (containsAny(lower, "সাইলেন্ট করো", "সাইলেন্ট মোড", "silent mode", "make silent")) {
            return phoneController.setRingerMode(AudioManager.RINGER_MODE_SILENT, "সাইলেন্ট")
        }
        if (containsAny(lower, "ভাইব্রেট করো", "ভাইব্রেশন মোড", "ভাইব্রেট মোড", "vibrate mode")) {
            return phoneController.setRingerMode(AudioManager.RINGER_MODE_VIBRATE, "ভাইব্রেট")
        }
        if (containsAny(lower, "রিং মোড", "নরমাল মোড", "সাউন্ড চালু", "ring mode", "normal mode", "unmute")) {
            return phoneController.setRingerMode(AudioManager.RINGER_MODE_NORMAL, "রিং / সাধারণ")
        }

        // Battery status
        if (containsAny(lower, "চার্জ কত", "ব্যাটারি কত", "ব্যাটারি স্ট্যাটাস", "battery level", "battery status", "charge")) {
            val (pct, charging) = phoneController.getBatteryInfo()
            val msg = if (pct >= 0) {
                val chargingText = if (charging) " (চার্জ হচ্ছে)" else ""
                "আপনার ফোনের চার্জ এখন $pct%$chargingText।"
            } else {
                "ব্যাটারি তথ্য পড়া যায়নি।"
            }
            return CommandOutcome.Local(msg, CommandKind.GENERAL, "ব্যাটারি")
        }

        // Weather
        if (containsAny(lower, "আবহাওয়া", "ওয়েদার", "weather", "আজকে বৃষ্টি", "তাপমাত্রা কত")) {
            return CommandOutcome.QueryWeather
        }

        // System Settings panels
        if (containsAny(lower, "ওয়াইফাই", "ওয়াই-ফাই", "wifi", "wi-fi")) {
            return phoneController.openWifiPanel()
        }
        if (containsAny(lower, "ব্লুটুথ", "bluetooth")) {
            return phoneController.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "ব্লুটুথ")
        }
        if (containsAny(lower, "হটস্পট", "hotspot", "tether")) {
            return phoneController.openSystemSettings(Settings.ACTION_WIRELESS_SETTINGS, "হটস্পট / নেটওয়ার্ক")
        }
        if (containsAny(lower, "ফ্লাইট মোড", "এয়ারপ্লেন মোড", "airplane mode", "flight mode")) {
            return phoneController.openSystemSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS, "এয়ারপ্লেন মোড")
        }
        if (containsAny(lower, "মোবাইল ডাটা", "ডাটা চালু", "ইন্টারনেট সেটিংস", "mobile data")) {
            return phoneController.openMobileDataPanel()
        }
        if (containsAny(lower, "ব্রাইটনেস", "আলো বাড়াও", "আলো কমাও", "ডিসপ্লে সেটিংস", "brightness", "display settings")) {
            return phoneController.openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, "ডিসপ্লে ও ব্রাইটনেস")
        }
        if (containsAny(lower, "লোকেশন", "জিপিএস", "location", "gps")) {
            return phoneController.openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "লোকেশন")
        }
        if (containsAny(lower, "ব্যাটারি সেটিংস", "battery settings", "power saver")) {
            return phoneController.openSystemSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS, "ব্যাটারি সেভার")
        }
        if (containsAny(lower, "সাউন্ড সেটিংস", "sound settings")) {
            return phoneController.openSystemSettings(Settings.ACTION_SOUND_SETTINGS, "সাউন্ড")
        }

        // Alarm parsing (e.g. "সকাল ৭টায় অ্যালার্ম", "অ্যালার্ম 7:30", "set alarm 6:15 am")
        if (containsAny(lower, "অ্যালার্ম", "এলার্ম", "alarm")) {
            val (hour, minute) = parseTimeForAlarm(lower)
            return phoneController.setAlarm(hour, minute)
        }

        // Timer parsing (e.g. "৫ মিনিটের টাইমার", "30 second timer")
        if (containsAny(lower, "টাইমার", "timer")) {
            val seconds = parseDurationSeconds(lower)
            return phoneController.setTimer(seconds)
        }

        // Call / Dial
        callRegex.matchEntire(normalized)?.let { match ->
            return phoneController.openDialer(match.groupValues[1])
        }

        // SMS
        smsRegex.matchEntire(normalized)?.let { match ->
            val rest = match.groupValues[1].trim()
            val phoneMatch = Regex("(\\+?[0-9]{6,15})").find(rest)
            val phone = phoneMatch?.value.orEmpty()
            val body = if (phone.isNotEmpty()) rest.replace(phone, "").trim() else rest
            return phoneController.openSmsComposer(phone, body)
        }

        // Music / Song playback
        playSongRegex.matchEntire(normalized)?.let { match ->
            return phoneController.playMusic(match.groupValues[1])
        }

        // Maps / Navigation
        mapRegex.matchEntire(normalized)?.let { match ->
            return phoneController.openMapsSearch(match.groupValues[1])
        }

        // Time query
        if (lower.contains("সময় কত") ||
            lower.contains("কয়টা বাজে") ||
            lower.contains("কয়টা বাজে") ||
            lower.contains("what time") ||
            lower == "time"
        ) {
            val formatted = SimpleDateFormat("hh:mm a, dd MMMM yyyy", displayLocale).format(Date())
            return CommandOutcome.Local(
                text = "এখন সময়: $formatted",
                kind = CommandKind.TIME,
                sourceBadge = "সময়"
            )
        }

        // Date query
        if (lower.contains("আজ কি তারিখ") ||
            lower.contains("আজকের তারিখ") ||
            lower.contains("আজ কি বার") ||
            lower.contains("what date") ||
            lower.contains("today's date") ||
            lower == "date"
        ) {
            val formatted = SimpleDateFormat("EEEE, dd MMMM yyyy", displayLocale).format(Date())
            return CommandOutcome.Local(
                text = "আজ: $formatted",
                kind = CommandKind.DATE,
                sourceBadge = "তারিখ"
            )
        }

        // List notes
        if (lower.contains("নোট দেখাও") ||
            lower.contains("নোটগুলো দেখাও") ||
            lower.contains("notes দেখাও") ||
            lower.contains("list notes") ||
            lower.contains("show notes") ||
            lower == "my notes"
        ) {
            val notes = storage.loadNotes()
            if (notes.isEmpty()) {
                return CommandOutcome.Local(
                    text = "এখনো কোনো নোট সংরক্ষিত নেই। \"নোট ...\" বলে বা লিখে নতুন নোট যোগ করুন।",
                    kind = CommandKind.NOTE_LIST,
                    sourceBadge = "নোট",
                    updatedNotes = notes
                )
            }
            val listText = notes.mapIndexed { index, item ->
                "${index + 1}. ${item.text}"
            }.joinToString("\n")
            return CommandOutcome.Local(
                text = listText,
                kind = CommandKind.NOTE_LIST,
                sourceBadge = "${notes.size}টি নোট",
                updatedNotes = notes
            )
        }

        // Add note
        addNoteRegex.matchEntire(normalized)?.let { match ->
            val noteBody = match.groupValues[1].trim()
            if (noteBody.isNotEmpty()) {
                val updated = storage.addNote(noteBody)
                return CommandOutcome.Local(
                    text = "নোট সংরক্ষিত হয়েছে:\n\"$noteBody\"",
                    kind = CommandKind.NOTE_SAVED,
                    sourceBadge = "নোট সেভ",
                    updatedNotes = updated
                )
            }
        }

        // Calculator
        calcRegex.matchEntire(normalized)?.let { match ->
            return evaluateMath(match.groupValues[1])
        }
        if (SafeMathEvaluator.looksLikeMathExpression(normalized)) {
            return evaluateMath(normalized)
        }

        // Google Search
        searchRegex.matchEntire(normalized)?.let { match ->
            val query = match.groupValues[1].trim().trimEnd('।', '.', '?')
            val url = "https://www.google.com/search?q=${Uri.encode(query)}"
            return openUrl(url, successMessage = "\"$query\" — গুগলে খুঁজছি।", kind = CommandKind.SEARCH, badge = "সার্চ")
        }

        // Open app / URL
        openPrefixRegex.matchEntire(normalized)?.let { match ->
            return openAppOrUrl(match.groupValues[1])
        }
        openSuffixRegex.matchEntire(normalized)?.let { match ->
            return openAppOrUrl(match.groupValues[1])
        }

        // Greetings
        if (cleaned in setOf("হ্যালো", "হেলো", "হাই", "hello", "hi", "hey", "সালাম", "আসসালামু আলাইকুম")) {
            return CommandOutcome.Local(
                text = nextWakeReply(speechLangTag),
                kind = CommandKind.GENERAL,
                sourceBadge = "মিম",
                expectFollowUp = true
            )
        }

        return CommandOutcome.AskAi(original)
    }

    private fun parseTimeForAlarm(lower: String): Pair<Int, Int> {
        val m = Regex("(\\d{1,2})(?:[:.](\\d{1,2}))?").find(lower)
        var hour = m?.groupValues?.get(1)?.toIntOrNull() ?: 7
        val minute = m?.groupValues?.get(2)?.toIntOrNull() ?: 0
        val isPm = containsAny(lower, "বিকাল", "বিকেল", "সন্ধ্যা", "রাত", "pm")
        val isAm = containsAny(lower, "সকাল", "ভোর", "am")
        if (isPm && hour < 12) hour += 12
        if (isAm && hour == 12) hour = 0
        return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
    }

    private fun parseDurationSeconds(lower: String): Int {
        val num = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 5
        return when {
            containsAny(lower, "ঘণ্টা", "ঘন্টা", "hour") -> num * 3600
            containsAny(lower, "সেকেন্ড", "sec") -> num
            else -> num * 60
        }
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { text.contains(it) }
    }

    private fun evaluateMath(expr: String): CommandOutcome = try {
        val result = SafeMathEvaluator.evaluateFormatted(expr)
        CommandOutcome.Local(
            text = "${expr.trim()} = $result",
            kind = CommandKind.CALC,
            sourceBadge = "হিসাব"
        )
    } catch (e: Exception) {
        CommandOutcome.Local(
            text = "গণনা ব্যর্থ হয়েছে: ${e.message}",
            kind = CommandKind.ERROR,
            sourceBadge = "হিসাব",
            isError = true
        )
    }

    private fun openAppOrUrl(rawName: String): CommandOutcome {
        val clean = rawName.trim().trimEnd('।', '.', ',', '!', '?')
        if (clean.isEmpty()) {
            return CommandOutcome.Local(
                text = "কোন অ্যাপটি খুলতে চান তা বলুন।",
                kind = CommandKind.ERROR,
                isError = true
            )
        }

        val pm = context.packageManager

        knownAppPackages[clean.lowercase(Locale.ROOT)]?.let { pkg ->
            pm.getLaunchIntentForPackage(pkg)?.let { launchIntent ->
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return try {
                    context.startActivity(launchIntent)
                    CommandOutcome.Local("$clean খুলছি।", CommandKind.APP_OPEN, "অ্যাপ")
                } catch (e: Exception) {
                    CommandOutcome.Local("$clean খোলা যায়নি: ${e.message}", CommandKind.ERROR, isError = true)
                }
            }
        }

        if (clean.contains('.') && !clean.contains(' ')) {
            val normalizedUrl = if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                clean
            } else {
                "https://$clean"
            }
            return openUrl(normalizedUrl, "ওয়েবসাইট খুলছি: $normalizedUrl", CommandKind.URL_OPEN, "ওয়েব")
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val launchable = pm.queryIntentActivities(launcherIntent, 0)
        val exactMatch = launchable.firstOrNull { resolveInfo ->
            resolveInfo.loadLabel(pm).toString().equals(clean, ignoreCase = true)
        } ?: launchable.firstOrNull { resolveInfo ->
            resolveInfo.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(clean.lowercase(Locale.ROOT))
        }

        if (exactMatch != null) {
            val pkg = exactMatch.activityInfo.packageName
            val label = exactMatch.loadLabel(pm).toString()
            pm.getLaunchIntentForPackage(pkg)?.let { launchIntent ->
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return CommandOutcome.Local("$label খুলছি।", CommandKind.APP_OPEN, "অ্যাপ")
            }
        }

        return CommandOutcome.Local(
            text = "'$clean' নামে কোনো ইনস্টল করা অ্যাপ পাওয়া যায়নি।",
            kind = CommandKind.ERROR,
            sourceBadge = "অ্যাপ",
            isError = true
        )
    }

    private fun openUrl(
        url: String,
        successMessage: String,
        kind: CommandKind,
        badge: String
    ): CommandOutcome {
        val parsedUri = Uri.parse(url)
        val scheme = parsedUri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return CommandOutcome.Local(
                text = "নিরাপত্তার কারণে এই লিংকটি খোলা যায়নি।",
                kind = CommandKind.ERROR,
                isError = true
            )
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandOutcome.Local(successMessage, kind, badge)
        } catch (e: Exception) {
            CommandOutcome.Local("লিংক খোলা যায়নি: ${e.message}", CommandKind.ERROR, badge, isError = true)
        }
    }

    companion object {
        private val WAKE_PREFIX_REGEX = Regex(
            "^(?:(?:হেলো|হ্যালো|হাই|ও|এই|hello|helo|hi|hey|ok|okay|oy|o)\\s*)?(?:মিম|মীম|মীম্|mim|meem|meme|miim)(?:[,।.!?\\s]+(.*))?$",
            RegexOption.IGNORE_CASE
        )
        private val SOLO_NAME_REGEX = Regex(
            "^(?:মিম|মীম|mim|meem)[,।.!?\\s]*$",
            RegexOption.IGNORE_CASE
        )

        fun normalizeBengaliDigits(input: String): String {
            val bn = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
            val sb = StringBuilder(input.length)
            for (ch in input) {
                val idx = bn.indexOf(ch)
                sb.append(if (idx >= 0) ('0' + idx) else ch)
            }
            return sb.toString()
        }

        fun parseWakePhrase(rawText: String): WakeParseResult {
            val cleaned = rawText.trim()
            if (cleaned.isEmpty()) return WakeParseResult.None

            WAKE_PREFIX_REGEX.matchEntire(cleaned)?.let { match ->
                val remainder = match.groupValues[1].trim().trimStart(',', '।', '.', '!', '?').trim()
                return if (remainder.isEmpty()) {
                    WakeParseResult.WakeOnly
                } else {
                    WakeParseResult.WakeWithCommand(remainder)
                }
            }

            if (SOLO_NAME_REGEX.matches(cleaned)) {
                return WakeParseResult.WakeOnly
            }

            return WakeParseResult.None
        }
    }
}
