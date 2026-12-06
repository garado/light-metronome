package dev.garado.metronome

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

private const val MAX_TAP_HISTORY = 8
private const val TAP_RESET_GAP_MS = 2000L
private const val MIN_TAP_INTERVAL_MS = 200L // faster than this is almost certainly nosie
private const val BOTTOMBAR_HEIGHT_UNITS = 4f

class TapTempoScreen(
    private val sealedActivity: SealedLightActivity,
) : SimpleLightScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val bpm by MetronomeState.bpm.collectAsState()
        val themeColors by LightThemeController.colors.collectAsState()
        var tapTimestamps by remember { mutableStateOf(emptyList<Long>()) }

        fun onTap() {
            val now = SystemClock.elapsedRealtime()
            sealedActivity.vibrator.click()

            val last = tapTimestamps.lastOrNull()
            if (last != null && now - last < MIN_TAP_INTERVAL_MS) return

            tapTimestamps = if (last != null && now - last <= TAP_RESET_GAP_MS) {
                (tapTimestamps + now).takeLast(MAX_TAP_HISTORY)
            } else {
                listOf(now)
            }

            if (tapTimestamps.size >= 2) {
                val avgIntervalMs = tapTimestamps.zipWithNext { a, b -> b - a }.average()
                MetronomeState.setBpm((60_000.0 / avgIntervalMs).toInt())
            }
        }

        LightTheme(colors = themeColors) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LightThemeTokens.colors.background)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onTap() })
                    },
            ) {
                LightTopBar()

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    LightText(
                        text = bpm.toString(),
                        variant = LightTextVariant.Title,
                        align = TextAlign.Center,
                    )
                    LightText(
                        text = "Tap anywhere to set tempo",
                        variant = LightTextVariant.Copy,
                        align = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(BOTTOMBAR_HEIGHT_UNITS.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LightIcon(
                        icon = LightIcons.CLOSE,
                        modifier = Modifier.lightClickable { goBack() },
                    )
                }
            }
        }
    }
}
