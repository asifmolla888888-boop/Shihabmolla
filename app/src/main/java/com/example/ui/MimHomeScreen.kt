package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AssistantUiState
import com.example.ui.theme.EnergyAmber
import com.example.ui.theme.MoodHeartPink
import com.example.ui.theme.SkyCardWhite
import com.example.ui.theme.SkyInk
import com.example.ui.theme.SkyInkMuted
import com.example.ui.theme.SkyPrimaryBlue
import com.example.ui.theme.SkyPrimaryBlueDeep
import com.example.ui.theme.SkyShadowDark
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Soft icy-sky neumorphic home dashboard modeled on the user's reference screenshot:
 * round menu + notification/wake buttons, time-of-day greeting + user name + live battery pill,
 * central animated coral/gold neural orb, 3 quick action pills, and 3 bento cards
 * (live weather, today's date, interactive mood card). No paywall/license banner.
 */
@Composable
fun MimHomeScreen(
    uiState: AssistantUiState,
    onMenuClick: () -> Unit,
    onWakeBellClick: () -> Unit,
    onOrbClick: () -> Unit,
    onMusicClick: () -> Unit,
    onStudyClick: () -> Unit,
    onDiaryClick: () -> Unit,
    onWeatherClick: () -> Unit,
    onDateClick: () -> Unit,
    onMoodClick: () -> Unit,
    onBatteryPillClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = uiState.isSpeaking ||
        uiState.isGeneratingVoice ||
        uiState.isProcessing ||
        uiState.isWakeListening ||
        uiState.isAwaitingWakeCommand

    val greetingText = remember { resolveGreetingText() }
    val today = remember {
        val cal = Calendar.getInstance()
        val dayNum = cal.get(Calendar.DAY_OF_MONTH).toString()
        val dayMonth = SimpleDateFormat("EEE, MMM", Locale.ENGLISH).format(cal.time)
        dayNum to dayMonth
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Top Header: Round Menu button | "মিম" | Round Bell/Wake button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeuRoundIconButton(
                icon = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.cd_settings_button),
                testTag = "home_menu_button",
                onClick = onMenuClick
            )

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = stringResource(R.string.assistant_title),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp
                ),
                color = SkyInk,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Box(contentAlignment = Alignment.TopEnd) {
                NeuRoundIconButton(
                    icon = if (uiState.settings.wakeWordEnabled) {
                        Icons.Rounded.Hearing
                    } else {
                        Icons.Rounded.Notifications
                    },
                    iconTint = if (uiState.settings.wakeWordEnabled) SkyPrimaryBlue else SkyInk,
                    contentDescription = stringResource(R.string.cd_wake_word_toggle),
                    testTag = "home_wake_bell_button",
                    onClick = onWakeBellClick
                )
                if (uiState.settings.wakeWordEnabled) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 6.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(SkyPrimaryBlue)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Greeting row + Live Battery/Energy pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$greetingText,",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 23.sp
                    ),
                    color = SkyInkMuted
                )
                Text(
                    text = uiState.settings.userName.ifBlank { "Shihab" },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 36.sp,
                        lineHeight = 40.sp
                    ),
                    color = SkyInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Battery / Torch Quick Pill
            Surface(
                onClick = onBatteryPillClick,
                shape = RoundedCornerShape(28.dp),
                color = SkyCardWhite,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.9f)),
                modifier = Modifier
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(28.dp),
                        ambientColor = SkyShadowDark.copy(alpha = 0.45f),
                        spotColor = SkyShadowDark.copy(alpha = 0.45f)
                    )
                    .testTag("home_battery_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.Bolt,
                        contentDescription = stringResource(R.string.cd_battery_pill),
                        tint = if (uiState.isTorchOn) SkyPrimaryBlue else EnergyAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (uiState.batteryPercent >= 0) "${uiState.batteryPercent}%" else "—",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 18.sp
                            ),
                            color = SkyInk
                        )
                        Text(
                            text = if (uiState.isBatteryCharging) {
                                stringResource(R.string.home_battery_charging)
                            } else {
                                stringResource(R.string.home_battery_label)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SkyInkMuted
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Center Neural Constellation Orb (tappable for instant voice command)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClick = onOrbClick)
                .testTag("home_neural_orb"),
            contentAlignment = Alignment.Center
        ) {
            AuroraHeroOrb(
                isActive = isActive,
                size = 248.dp
            )
        }

        // Compact live voice / wake status pill when active
        AnimatedVisibility(
            visible = uiState.isGeneratingVoice || uiState.isSpeaking || uiState.settings.wakeWordEnabled,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val pillLabel = when {
                uiState.isGeneratingVoice -> stringResource(R.string.status_generating_voice)
                uiState.isSpeaking -> stringResource(R.string.status_speaking)
                uiState.isAwaitingWakeCommand -> stringResource(R.string.status_wake_awaiting_command)
                else -> stringResource(R.string.status_wake_listening)
            }
            Surface(
                onClick = {
                    if (uiState.isSpeaking || uiState.isGeneratingVoice) onStopSpeaking() else onWakeBellClick()
                },
                shape = RoundedCornerShape(99.dp),
                color = SkyCardWhite.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, SkyPrimaryBlue.copy(alpha = 0.35f)),
                modifier = Modifier
                    .padding(bottom = 10.dp)
                    .testTag("home_live_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isGeneratingVoice) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = SkyPrimaryBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        AnimatedVoiceBars(
                            color = SkyPrimaryBlue,
                            modifier = Modifier.size(width = 16.dp, height = 11.dp)
                        )
                    }
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = SkyPrimaryBlueDeep
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 3 Quick Action Pills (গান / পড়াশোনা / ডায়েরি)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickHomePill(
                label = stringResource(R.string.home_pill_music),
                icon = Icons.Rounded.MusicNote,
                testTag = "home_pill_music",
                onClick = onMusicClick,
                modifier = Modifier.weight(1f)
            )
            QuickHomePill(
                label = stringResource(R.string.home_pill_study),
                icon = Icons.Rounded.AutoStories,
                testTag = "home_pill_study",
                onClick = onStudyClick,
                modifier = Modifier.weight(1f)
            )
            QuickHomePill(
                label = stringResource(R.string.home_pill_diary),
                icon = Icons.Rounded.Edit,
                testTag = "home_pill_diary",
                onClick = onDiaryClick,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3 Bento Info Cards (আবহাওয়া | আজ | মুড)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card 1: Live Weather (Open-Meteo)
            val weather = uiState.weather
            BentoInfoCard(
                testTag = "home_card_weather",
                onClick = onWeatherClick,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = SkyInkMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_card_weather),
                        style = MaterialTheme.typography.labelLarge,
                        color = SkyInkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        weather != null -> "${weather.temperatureC}°"
                        uiState.isWeatherLoading -> "…"
                        else -> "—°"
                    },
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp
                    ),
                    color = SkyInk,
                    maxLines = 1
                )
                Text(
                    text = when {
                        weather != null -> weather.conditionLabel
                        uiState.isWeatherLoading -> stringResource(R.string.home_weather_loading)
                        else -> stringResource(R.string.home_weather_retry)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SkyInkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = SkyPrimaryBlue.copy(alpha = 0.65f),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (weather != null && weather.humidityPercent >= 0) {
                            "${weather.humidityPercent}%"
                        } else {
                            uiState.settings.weatherCity
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SkyInkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Card 2: Today's Calendar Date
            BentoInfoCard(
                testTag = "home_card_today",
                onClick = onDateClick,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = SkyInkMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_card_today),
                        style = MaterialTheme.typography.labelLarge,
                        color = SkyInkMuted,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = today.first,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp
                    ),
                    color = SkyInk,
                    maxLines = 1
                )
                Text(
                    text = today.second,
                    style = MaterialTheme.typography.bodySmall,
                    color = SkyInkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(22.dp))
            }

            // Card 3: Mood Card with translucent pink heart backdrop (tap cycles mood)
            val mood = uiState.settings.mood
            BentoInfoCard(
                testTag = "home_card_mood",
                onClick = onMoodClick,
                modifier = Modifier.weight(1f)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = MoodHeartPink.copy(alpha = 0.42f),
                        modifier = Modifier
                            .size(56.dp)
                            .align(Alignment.Center)
                            .padding(top = 12.dp)
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = SkyInkMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.home_card_mood),
                                style = MaterialTheme.typography.labelLarge,
                                color = SkyInkMuted,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = mood.titleBn,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp
                            ),
                            color = SkyInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = mood.subtitleBn,
                            style = MaterialTheme.typography.bodySmall,
                            color = SkyInkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun NeuRoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    iconTint: Color = SkyInk
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = SkyCardWhite,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.9f)),
        modifier = Modifier
            .size(48.dp)
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = SkyShadowDark.copy(alpha = 0.48f),
                spotColor = SkyShadowDark.copy(alpha = 0.48f)
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun QuickHomePill(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        color = SkyCardWhite,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.92f)),
        modifier = modifier
            .height(48.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(99.dp),
                ambientColor = SkyShadowDark.copy(alpha = 0.42f),
                spotColor = SkyShadowDark.copy(alpha = 0.42f)
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SkyPrimaryBlueDeep,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = SkyInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BentoInfoCard(
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = SkyCardWhite,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.94f)),
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = SkyShadowDark.copy(alpha = 0.45f),
                spotColor = SkyShadowDark.copy(alpha = 0.45f)
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            content()
        }
    }
}

private fun resolveGreetingText(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "সুপ্রভাত"
        in 12..15 -> "শুভ দুপুর"
        in 16..17 -> "শুভ বিকেল"
        in 18..20 -> "শুভ সন্ধ্যা"
        else -> "শুভ রাত্রি"
    }
}
