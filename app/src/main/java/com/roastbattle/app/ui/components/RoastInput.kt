package com.roastbattle.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.roastbattle.app.R
import com.roastbattle.app.ai.AiResult
import com.roastbattle.app.ai.RoastAi
import com.roastbattle.app.audio.RoastRecorder
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.i18n.BattleLanguage
import com.roastbattle.app.telemetry.Telemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Speak or type a roast. Recording is tap-to-start / tap-to-stop (up to 30 s); the AI transcribes it into an
 * editable box so the player can fix misheard words before sending. [busy] disables everything while the
 * caller works (e.g. the judge is deciding).
 */
@Composable
fun RoastInput(
    language: BattleLanguage,
    label: String,
    busy: Boolean,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Set to offer "Need an idea?" (1.4.0): who the player is roasting and what to build on. */
    ideas: IdeaRequest? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { RoastRecorder(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { recorder.stop()?.delete() } }

    var text by rememberSaveable { mutableStateOf("") }
    var typing by rememberSaveable { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableFloatStateOf(0f) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var hasMic by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    val notHeard = stringResource(R.string.not_heard)
    val errLimit = stringResource(R.string.err_limit)
    val errBlocked = stringResource(R.string.err_blocked)
    val errOffline = stringResource(R.string.err_offline)
    val errGeneric = stringResource(R.string.err_generic)

    fun finishRecording() {
        if (!recording) return
        recording = false
        val file = recorder.stop() ?: run {
            error = notHeard
            return
        }
        transcribing = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull().also { file.delete() } }
            val result = if (bytes == null) AiResult.Empty else RoastAi.transcribe(context, bytes, RoastRecorder.MIME, language)
            transcribing = false
            when (result) {
                is AiResult.Ok -> {
                    text = (text.trim() + " " + result.value).trim().take(Battle.MAX_ROAST_CHARS)
                    typing = true
                    Telemetry.event("roast_transcribed", "lang" to language.code)
                }
                is AiResult.Empty -> error = notHeard
                is AiResult.DailyLimit -> error = errLimit
                is AiResult.Blocked -> error = errBlocked
                is AiResult.Failed -> error = errOffline + debugReason(result.error)
            }
        }
    }

    fun startRecording() {
        error = null
        try {
            recorder.start(onMaxReached = { finishRecording() })
            recording = true
        } catch (e: Exception) {
            error = errGeneric
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted
        if (granted) startRecording()
    }

    LaunchedEffect(recording) {
        while (recording) {
            level = recorder.level()
            elapsed = recorder.elapsedMs()
            delay(80)
        }
        level = 0f
    }

    val locked = busy || transcribing
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)

        if (typing) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(Battle.MAX_ROAST_CHARS); error = null },
                label = { Text(stringResource(R.string.roast_hint)) },
                supportingText = { Text("${text.length}/${Battle.MAX_ROAST_CHARS}") },
                minLines = 3,
                maxLines = 6,
                enabled = !locked,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!typing || recording || transcribing) {
            val scale = if (recording) 1f + level * 0.25f else 1f
            Box(
                Modifier
                    .size(96.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(if (recording) Color(0xFFE53935) else MaterialTheme.colorScheme.primary)
                    .clickable(enabled = !locked) {
                        when {
                            recording -> finishRecording()
                            !hasMic -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            else -> startRecording()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (transcribing) {
                    CircularProgressIndicator(Modifier.size(40.dp), color = Color.White)
                } else {
                    Icon(
                        if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = stringResource(if (recording) R.string.recording else R.string.tap_to_record),
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
            Text(
                stringResource(
                    when {
                        transcribing -> R.string.transcribing
                        recording -> R.string.recording
                        else -> R.string.tap_to_record
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (recording) {
                LinearProgressIndicator(
                    progress = { elapsed / (RoastRecorder.MAX_SECONDS * 1000f) },
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
        } else {
            Text(stringResource(R.string.edit_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }

        if (ideas != null && !recording && !transcribing) {
            RoastIdeas(language, ideas, enabled = !busy) { idea ->
                text = (text.trim() + " " + idea).trim().take(Battle.MAX_ROAST_CHARS)
                typing = true
                error = null
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (typing) {
                        typing = false
                    } else {
                        typing = true
                    }
                },
                enabled = !locked && !recording,
            ) {
                Icon(if (typing) Icons.Filled.Mic else Icons.Filled.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(if (typing) R.string.speak_instead else R.string.type_instead))
            }
            if (typing) {
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val roast = text.trim()
                        if (roast.isNotEmpty()) onSubmit(roast)
                    },
                    enabled = !locked && text.isNotBlank(),
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.send_roast))
                }
            }
        }
    }
}

/** What "Need an idea?" builds on: the opponent, what the player told us about them, their last roast, the theme. */
data class IdeaRequest(val opponent: String, val about: String = "", val theirLastRoast: String? = null, val theme: String? = null)

/**
 * "💡 Need an idea?": three quick roast angles from the AI, tap one to drop it in the box and edit it.
 * [Progress.FREE_IDEAS_PER_DAY] a day, then a short ad for [Progress.AD_IDEAS] more (Pro: no ad).
 */
@Composable
private fun RoastIdeas(language: BattleLanguage, request: IdeaRequest, enabled: Boolean, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var ideas by remember(request) { mutableStateOf<List<String>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var left by remember { mutableStateOf(com.roastbattle.app.battle.Progress.ideasLeft(context)) }
    val isPro by com.roastbattle.app.premium.Pro.active.collectAsState()
    val errLimit = stringResource(R.string.err_limit)
    val errGeneric = stringResource(R.string.err_offline)
    val noAd = stringResource(R.string.out_ad_failed)

    fun fetch() {
        loading = true
        message = null
        scope.launch {
            when (val r = RoastAi.ideas(context, language, request.opponent, request.about, request.theirLastRoast, request.theme)) {
                is AiResult.Ok -> {
                    ideas = r.value
                    if (!isPro) com.roastbattle.app.battle.Progress.useIdea(context)
                    left = com.roastbattle.app.battle.Progress.ideasLeft(context)
                    Telemetry.event("ideas_shown", "lang" to language.code)
                }
                is AiResult.DailyLimit -> message = errLimit
                else -> message = errGeneric
            }
            loading = false
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (idea in ideas) {
            androidx.compose.material3.SuggestionChip(
                onClick = {
                    Telemetry.event("idea_picked")
                    onPick(idea)
                },
                label = { Text(idea, style = MaterialTheme.typography.bodySmall) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        when {
            loading -> CircularProgressIndicator(Modifier.size(24.dp))
            isPro || left > 0 -> TextButton(onClick = { fetch() }, enabled = enabled) {
                Text("💡 " + stringResource(R.string.ideas_button))
            }
            else -> {
                LaunchedEffect(Unit) { com.roastbattle.app.ads.RewardedAds.offerShown("ideas") }
                TextButton(
                    onClick = {
                        val activity = context.findActivity()
                        val shown = activity != null && com.roastbattle.app.ads.RewardedAds.show(
                            activity,
                            onReward = {
                                com.roastbattle.app.battle.Progress.rewardIdeas(context)
                                left = com.roastbattle.app.battle.Progress.ideasLeft(context)
                            },
                            placement = "ideas",
                        )
                        if (!shown) message = noAd
                    },
                    enabled = enabled,
                ) { Text("▶ " + stringResource(R.string.ideas_more_ad, com.roastbattle.app.battle.Progress.AD_IDEAS)) }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    }
}
