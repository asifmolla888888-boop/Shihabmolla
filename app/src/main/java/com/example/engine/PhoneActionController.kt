package com.example.engine

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import com.example.model.CommandKind

private const val TAG = "PhoneActionController"

/**
 * Executes real Android device controls and standard system intents safely
 * (Play Policy compliant, no root or prohibited permissions).
 */
class PhoneActionController(private val context: Context) {

    @Volatile
    private var torchEnabled: Boolean = false

    fun getBatteryInfo(): Pair<Int, Boolean> {
        return runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            pct to charging
        }.getOrDefault(-1 to false)
    }

    fun isTorchOn(): Boolean = torchEnabled

    fun setFlashlight(enable: Boolean): CommandOutcome.Local {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                return CommandOutcome.Local(
                    text = "এই ফোনে ফ্ল্যাশলাইট পাওয়া যায়নি।",
                    kind = CommandKind.ERROR,
                    sourceBadge = "টর্চ",
                    isError = true
                )
            }
            cm.setTorchMode(cameraId, enable)
            torchEnabled = enable
            CommandOutcome.Local(
                text = if (enable) "ফ্ল্যাশলাইট চালু করেছি।" else "ফ্ল্যাশলাইট বন্ধ করেছি।",
                kind = CommandKind.GENERAL,
                sourceBadge = "টর্চ"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Torch toggle failed", e)
            CommandOutcome.Local(
                text = "ফ্ল্যাশলাইট চালু/বন্ধ করা যায়নি: ${e.message}",
                kind = CommandKind.ERROR,
                sourceBadge = "টর্চ",
                isError = true
            )
        }
    }

    fun adjustVolume(action: VolumeAction): CommandOutcome.Local {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            val stream = AudioManager.STREAM_MUSIC
            val max = am.getStreamMaxVolume(stream)
            val current = am.getStreamVolume(stream)
            when (action) {
                VolumeAction.UP -> {
                    val next = (current + (max / 5).coerceAtLeast(1)).coerceAtMost(max)
                    am.setStreamVolume(stream, next, AudioManager.FLAG_SHOW_UI)
                    CommandOutcome.Local("ভলিউম বাড়িয়েছি (${(next * 100) / max}%)।", CommandKind.GENERAL, "সাউন্ড")
                }

                VolumeAction.DOWN -> {
                    val next = (current - (max / 5).coerceAtLeast(1)).coerceAtLeast(0)
                    am.setStreamVolume(stream, next, AudioManager.FLAG_SHOW_UI)
                    CommandOutcome.Local("ভলিউম কমিয়েছি (${(next * 100) / max}%)।", CommandKind.GENERAL, "সাউন্ড")
                }

                VolumeAction.MAX -> {
                    am.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI)
                    CommandOutcome.Local("মিডিয়া সাউন্ড ১০০% করেছি।", CommandKind.GENERAL, "সাউন্ড")
                }

                VolumeAction.MUTE -> {
                    am.setStreamVolume(stream, 0, AudioManager.FLAG_SHOW_UI)
                    CommandOutcome.Local("মিডিয়া সাউন্ড মিউট করেছি।", CommandKind.GENERAL, "সাউন্ড")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Volume control failed", e)
            CommandOutcome.Local(
                text = "ভলিউম পরিবর্তন করা যায়নি: ${e.message}",
                kind = CommandKind.ERROR,
                sourceBadge = "সাউন্ড",
                isError = true
            )
        }
    }

    fun setRingerMode(mode: Int, labelBn: String): CommandOutcome.Local {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            if (mode == AudioManager.RINGER_MODE_SILENT &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                !nm.isNotificationPolicyAccessGranted
            ) {
                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return CommandOutcome.Local(
                    text = "সাইলেন্ট মোড করার জন্য ডু নট ডিস্টার্ব পারমিশন চালু করুন। আমি সেটিংস খুলে দিয়েছি।",
                    kind = CommandKind.GENERAL,
                    sourceBadge = "সাউন্ড"
                )
            }
            am.ringerMode = mode
            CommandOutcome.Local("ফোন এখন $labelBn মোডে আছে।", CommandKind.GENERAL, "সাউন্ড")
        } catch (e: Exception) {
            Log.e(TAG, "Ringer mode failed", e)
            CommandOutcome.Local(
                text = "রিঙ্গার মোড পরিবর্তন করা যায়নি।",
                kind = CommandKind.ERROR,
                sourceBadge = "সাউন্ড",
                isError = true
            )
        }
    }

    fun setAlarm(hour24: Int, minute: Int, label: String = "মিম অ্যালার্ম"): CommandOutcome.Local {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour24.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val hh = hour24.toString().padStart(2, '0')
            val mm = minute.toString().padStart(2, '0')
            CommandOutcome.Local("$hh:$mm-এ অ্যালার্ম সেট করার স্ক্রিন খুলে দিয়েছি।", CommandKind.GENERAL, "অ্যালার্ম")
        } catch (e: Exception) {
            Log.e(TAG, "Alarm intent failed", e)
            CommandOutcome.Local("অ্যালার্ম সেট করা যায়নি: ${e.message}", CommandKind.ERROR, "অ্যালার্ম", isError = true)
        }
    }

    fun setTimer(seconds: Int, label: String = "মিম টাইমার"): CommandOutcome.Local {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val mins = seconds / 60
            val secs = seconds % 60
            val desc = when {
                mins > 0 && secs > 0 -> "$mins মিনিট $secs সেকেন্ড"
                mins > 0 -> "$mins মিনিট"
                else -> "$secs সেকেন্ড"
            }
            CommandOutcome.Local("$desc-এর টাইমার চালু করছি।", CommandKind.GENERAL, "টাইমার")
        } catch (e: Exception) {
            Log.e(TAG, "Timer intent failed", e)
            CommandOutcome.Local("টাইমার চালু করা যায়নি: ${e.message}", CommandKind.ERROR, "টাইমার", isError = true)
        }
    }

    fun openDialer(phoneOrEmpty: String): CommandOutcome.Local {
        val cleaned = phoneOrEmpty.replace(Regex("[^0-9+*#]"), "")
        return try {
            val uri = if (cleaned.isNotEmpty()) Uri.parse("tel:$cleaned") else Uri.parse("tel:")
            val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val msg = if (cleaned.isNotEmpty()) "$cleaned নম্বরে কল করার ডায়ালার খুলেছি।" else "ফোন ডায়ালার খুলেছি।"
            CommandOutcome.Local(msg, CommandKind.APP_OPEN, "কল")
        } catch (e: Exception) {
            CommandOutcome.Local("ডায়ালার খোলা যায়নি: ${e.message}", CommandKind.ERROR, "কল", isError = true)
        }
    }

    fun openSmsComposer(phoneOrEmpty: String, body: String): CommandOutcome.Local {
        val cleaned = phoneOrEmpty.replace(Regex("[^0-9+]"), "")
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleaned")).apply {
                if (body.isNotBlank()) putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandOutcome.Local("মেসেজ পাঠানোর স্ক্রিন খুলেছি।", CommandKind.APP_OPEN, "মেসেজ")
        } catch (e: Exception) {
            CommandOutcome.Local("মেসেজ অ্যাপ খোলা যায়নি: ${e.message}", CommandKind.ERROR, "মেসেজ", isError = true)
        }
    }

    fun openMapsSearch(destination: String): CommandOutcome.Local {
        return try {
            val uri = Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandOutcome.Local("ম্যাপে \"$destination\" খুঁজছি।", CommandKind.SEARCH, "ম্যাপস")
        } catch (e: Exception) {
            val fallback = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(destination)}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(fallback) }
            CommandOutcome.Local("ম্যাপে \"$destination\" খুলছি।", CommandKind.SEARCH, "ম্যাপস")
        }
    }

    fun playMusic(query: String): CommandOutcome.Local {
        val cleanQuery = query.trim().ifBlank { "Bangla song" }
        return try {
            val youtubeIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(youtubeIntent)
            CommandOutcome.Local("\"$cleanQuery\" — গান চালাচ্ছি।", CommandKind.URL_OPEN, "গান")
        } catch (e: Exception) {
            CommandOutcome.Local("গান চালানো যায়নি: ${e.message}", CommandKind.ERROR, "গান", isError = true)
        }
    }

    fun openSystemSettings(action: String, labelBn: String): CommandOutcome.Local {
        return try {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CommandOutcome.Local("$labelBn সেটিংস খুলে দিয়েছি।", CommandKind.APP_OPEN, "সেটিংস")
        } catch (e: Exception) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            CommandOutcome.Local("ফোনের সেটিংস খুলে দিয়েছি।", CommandKind.APP_OPEN, "সেটিংস")
        }
    }

    fun openWifiPanel(): CommandOutcome.Local {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_WIFI
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        return openSystemSettings(action, "ওয়াই-ফাই")
    }

    fun openMobileDataPanel(): CommandOutcome.Local {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        } else {
            Settings.ACTION_DATA_ROAMING_SETTINGS
        }
        return openSystemSettings(action, "ইন্টারনেট / ডাটা")
    }

    enum class VolumeAction { UP, DOWN, MAX, MUTE }
}
