package com.roastbattle.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roastbattle.app.R
import com.roastbattle.app.ads.RewardedAds
import com.roastbattle.app.growth.CrossPromo
import com.roastbattle.app.premium.Allowance
import com.roastbattle.app.premium.AllowanceState
import com.roastbattle.app.premium.Pro
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.theme.Gold
import com.roastbattle.app.ui.theme.Panel

/** The Activity behind a Compose context (needed by Play Billing and ads). */
fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Gate for starting a battle: uses one of today's free battles, or (when they're gone) asks the player to
 * watch an ad or go Pro, then runs the battle once allowed.
 */
class BattleGate internal constructor() {
    internal var pending by mutableStateOf<(() -> Unit)?>(null)

    fun start(context: Context, onAllowed: () -> Unit) {
        if (Allowance.tryConsume(context)) {
            com.roastbattle.app.ads.InterstitialAds.beforeBattle(context.findActivity(), onAllowed)
        } else {
            Telemetry.event("out_of_battles")
            pending = onAllowed
        }
    }
}

@Composable
fun rememberBattleGate(): BattleGate {
    val gate = remember { BattleGate() }
    val context = LocalContext.current
    gate.pending?.let { action ->
        OutOfBattlesDialog(
            onDismiss = { gate.pending = null },
            onUnlocked = {
                gate.pending = null
                if (Allowance.tryConsume(context)) action()
            },
        )
    }
    return gate
}

@Composable
private fun OutOfBattlesDialog(onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val isPro by Pro.active.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var showPro by remember { mutableStateOf(false) }
    val state = remember { Allowance.state(context) }
    val noAd = stringResource(R.string.out_ad_failed)
    LaunchedEffect(isPro) { if (isPro) onUnlocked() }

    if (showPro) {
        ProDialog(onDismiss = { showPro = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.out_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.out_body, AllowanceState.FREE_PER_DAY, AllowanceState.AD_BONUS))
                if (!state.canWatchAd) Text(stringResource(R.string.out_ads_used), color = MaterialTheme.colorScheme.secondary)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (state.canWatchAd) {
                    Button(onClick = {
                        val activity = context.findActivity()
                        val shown = activity != null && RewardedAds.show(
                            activity,
                            onReward = { Allowance.reward(context) },
                            onClosed = { rewarded -> if (rewarded) onUnlocked() },
                            placement = "out_of_battles",
                        )
                        if (!shown) message = noAd
                    }) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.out_watch_ad, AllowanceState.AD_BONUS))
                    }
                }
                TextButton(onClick = { showPro = true }) { Text(stringResource(R.string.pro_go)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Roast Battle Pro: monthly / yearly buttons with Play prices, restore and manage. */
@Composable
fun ProDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val plans by Pro.plans.collectAsState()
    val isPro by Pro.active.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    val unavailable = stringResource(R.string.pro_unavailable)
    val thanks = stringResource(R.string.pro_thanks)
    val pending = stringResource(R.string.pro_pending)
    val failed = stringResource(R.string.pro_failed)
    LaunchedEffect(Unit) {
        Pro.outcomes.collect { o ->
            message = when (o) {
                Pro.Outcome.COMPLETED -> thanks
                Pro.Outcome.PENDING -> pending
                Pro.Outcome.FAILED -> failed
                Pro.Outcome.CANCELLED -> null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = Gold) },
        title = { Text(stringResource(R.string.pro_name), fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isPro) {
                    Text(stringResource(R.string.pro_active), fontWeight = FontWeight.Bold, color = Gold)
                } else {
                    Text(stringResource(R.string.pro_benefits))
                    val yearly = plans[Pro.YEARLY]
                    val monthly = plans[Pro.MONTHLY]
                    if (yearly == null && monthly == null) Text(unavailable, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    yearly?.let { plan ->
                        Button(
                            onClick = { context.findActivity()?.let { if (!Pro.buy(it, Pro.YEARLY)) message = unavailable } },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.pro_yearly, plan.price), fontWeight = FontWeight.Bold) }
                    }
                    monthly?.let { plan ->
                        OutlinedButton(
                            onClick = { context.findActivity()?.let { if (!Pro.buy(it, Pro.MONTHLY)) message = unavailable } },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.pro_monthly, plan.price)) }
                    }
                    Text(stringResource(R.string.pro_terms), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
        dismissButton = {
            if (isPro) {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?sku=${Pro.PRODUCT}&package=${context.packageName}")),
                        )
                    }
                }) { Text(stringResource(R.string.pro_manage)) }
            } else {
                TextButton(onClick = {
                    Pro.refresh { ok -> Toast.makeText(context, if (ok) thanks else unavailable, Toast.LENGTH_SHORT).show() }
                }) { Text(stringResource(R.string.pro_restore)) }
            }
        },
    )
}

/**
 * Opt-in "watch an ad for more battles" card, shown before the player runs out (under verdicts, and on Home
 * when only a few battles are left). Hidden for Pro and once today's ad bonuses are used.
 */
@Composable
fun BonusBattlesCard(placement: String, modifier: Modifier = Modifier, onlyWhenLeftAtMost: Int? = null) {
    val context = LocalContext.current
    val isPro by Pro.active.collectAsState()
    var state by remember { mutableStateOf(Allowance.state(context)) }
    var done by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val noAd = stringResource(R.string.out_ad_failed)
    if (isPro) return
    if (!done && (!state.canWatchAd || (onlyWhenLeftAtMost != null && state.left > onlyWhenLeftAtMost))) return
    LaunchedEffect(placement) { RewardedAds.offerShown(placement) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Panel)
            .clickable(enabled = !done) {
                val activity = context.findActivity()
                val shown = activity != null && RewardedAds.show(
                    activity,
                    onReward = { Allowance.reward(context) },
                    onClosed = { rewarded ->
                        state = Allowance.state(context)
                        if (rewarded) done = true
                    },
                    placement = placement,
                )
                message = if (shown) null else noAd
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = Gold, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (done) {
                Text(stringResource(R.string.bonus_card_done, AllowanceState.AD_BONUS), fontWeight = FontWeight.Bold, color = Gold)
            } else {
                Text(stringResource(R.string.bonus_card_title), fontWeight = FontWeight.Bold)
                Text(
                    message ?: stringResource(R.string.bonus_card_body, AllowanceState.AD_BONUS),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "N free battles left today" (nothing for Pro). */
@Composable
fun BattlesLeft(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isPro by Pro.active.collectAsState()
    if (isPro) return
    val left = remember { Allowance.state(context).left }
    Text(
        stringResource(R.string.battles_left, left),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Card under a verdict: "Make this roast talk" with TalkSticker. */
/** Kept for older call sites: one rotating "more from us" card. */
@Composable
fun TalkStickerPromo() = CrossPromoCard(placement = "verdict")

/** One of the developer's other apps the player doesn't have yet, rotating per battle (1.4.0). */
@Composable
fun CrossPromoCard(placement: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = remember { CrossPromo.pick(context, (System.currentTimeMillis() / 60_000L).toInt()) } ?: return
    LaunchedEffect(app.id) { com.roastbattle.app.telemetry.Telemetry.event("crosspromo_shown", "to" to app.id, "placement" to placement) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Panel)
            .clickable { CrossPromo.open(context, app, placement) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            app.emoji,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(app.color))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(app.name, fontWeight = FontWeight.Bold)
            Text(stringResource(app.body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.promo_get), color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
    }
}

/** "More free apps from us": every app the player doesn't have, in a scrolling row (Home, 1.4.0). */
@Composable
fun MoreAppsRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apps = remember { CrossPromo.notInstalled(context) }
    if (apps.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.promo_more_apps), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(apps.size) { i ->
                val app = apps[i]
                Column(
                    Modifier
                        .width(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Panel)
                        .clickable { CrossPromo.open(context, app, "home_row") }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        app.emoji,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(app.color))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    Text(app.name, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(stringResource(app.body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                    Text(stringResource(R.string.promo_get), color = Gold, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
