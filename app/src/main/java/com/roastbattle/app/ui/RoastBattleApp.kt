package com.roastbattle.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.roastbattle.app.AppEvents
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.ui.screens.BattleScreen
import com.roastbattle.app.ui.screens.ChallengeScreen
import com.roastbattle.app.ui.screens.GroupCreateScreen
import com.roastbattle.app.ui.screens.GroupHomeScreen
import com.roastbattle.app.ui.screens.GroupLocalScreen
import com.roastbattle.app.ui.screens.GroupOnlineScreen
import com.roastbattle.app.ui.screens.GroupSavedScreen
import com.roastbattle.app.ui.screens.HomeScreen
import com.roastbattle.app.ui.screens.LocalBattleScreen
import com.roastbattle.app.ui.screens.PassPhoneScreen
import com.roastbattle.app.ui.screens.RulesScreen
import com.roastbattle.app.ui.screens.SettingsScreen
import com.roastbattle.app.ui.screens.VsAiScreen

private object Routes {
    const val RULES = "rules"
    const val RULES_VIEW = "rules/view"
    const val HOME = "home"
    const val CHALLENGE = "challenge?to={to}"
    const val BATTLE = "battle/{code}"
    const val LOCAL = "local/{id}"
    const val PASS = "pass"
    const val AI = "ai"
    const val AI_DAILY = "ai/daily"
    const val SETTINGS = "settings"
    const val GROUP = "group"
    const val GROUP_LOCAL = "grouplocal"
    const val GROUP_NEW = "groupnew"
    const val GROUP_CODE = "groupcode/{code}"
    const val GROUP_SAVED = "groupsaved/{id}"

    fun groupCode(code: String) = "groupcode/$code"
    fun groupSaved(id: String) = "groupsaved/$id"

    fun challenge(to: String?) = if (to.isNullOrBlank()) "challenge" else "challenge?to=${Uri.encode(to)}"
    fun battle(code: String) = "battle/$code"
    fun local(id: String) = "local/$id"
}

@Composable
fun RoastBattleApp() {
    val nav = rememberNavController()
    val settings = (LocalContext.current.applicationContext as RoastBattleApplication).settings
    val start = remember { if (settings.rulesAccepted) Routes.HOME else Routes.RULES }
    val backStack by nav.currentBackStackEntryAsState()

    // A challenge link or install referrer: open that battle (after the rules on a first launch).
    val openBattle by AppEvents.openBattle.collectAsState()
    val route = backStack?.destination?.route
    LaunchedEffect(openBattle, route) {
        val code = openBattle ?: return@LaunchedEffect
        if (route == null || route == Routes.RULES) return@LaunchedEffect
        AppEvents.openBattle.value = null
        nav.navigate(Routes.battle(code))
    }
    val openGroup by AppEvents.openGroup.collectAsState()
    LaunchedEffect(openGroup, route) {
        val code = openGroup ?: return@LaunchedEffect
        if (route == null || route == Routes.RULES) return@LaunchedEffect
        AppEvents.openGroup.value = null
        nav.navigate(Routes.groupCode(code))
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(nav, startDestination = start, modifier = Modifier.safeDrawingPadding()) {
            composable(Routes.RULES) {
                RulesScreen(onDone = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.RULES) { inclusive = true } }
                })
            }
            composable(Routes.RULES_VIEW) { RulesScreen(onDone = { nav.popBackStack() }, showSetup = false) }
            composable(Routes.HOME) {
                HomeScreen(
                    onChallenge = { nav.navigate(Routes.challenge(null)) },
                    onPassPhone = { nav.navigate(Routes.PASS) },
                    onVsAi = { nav.navigate(Routes.AI) },
                    onDaily = { nav.navigate(Routes.AI_DAILY) },
                    onOpenCode = { nav.navigate(Routes.battle(it)) },
                    onOpenLocal = { nav.navigate(Routes.local(it)) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onGroup = { nav.navigate(Routes.GROUP) },
                    onOpenGroup = { nav.navigate(Routes.groupCode(it)) },
                    onOpenSavedGroup = { nav.navigate(Routes.groupSaved(it)) },
                )
            }
            composable(Routes.GROUP) {
                GroupHomeScreen(
                    onBack = { nav.popBackStack() },
                    onLocal = { nav.navigate(Routes.GROUP_LOCAL) },
                    onOnline = { nav.navigate(Routes.GROUP_NEW) },
                    onOpenCode = { nav.navigate(Routes.groupCode(it)) },
                )
            }
            composable(Routes.GROUP_LOCAL) { GroupLocalScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.GROUP_NEW) {
                GroupCreateScreen(
                    onBack = { nav.popBackStack() },
                    onCreated = { code -> nav.navigate(Routes.groupCode(code)) { popUpTo(Routes.HOME) } },
                )
            }
            composable(Routes.GROUP_CODE, arguments = listOf(navArgument("code") { type = NavType.StringType })) { entry ->
                GroupOnlineScreen(
                    code = entry.arguments?.getString("code").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onNew = { nav.navigate(Routes.GROUP_NEW) { popUpTo(Routes.HOME) } },
                )
            }
            composable(Routes.GROUP_SAVED, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                GroupSavedScreen(id = entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
            }
            composable(
                Routes.CHALLENGE,
                arguments = listOf(navArgument("to") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                ChallengeScreen(
                    rematchName = entry.arguments?.getString("to"),
                    onBack = { nav.popBackStack() },
                    onDone = { code -> nav.navigate(Routes.battle(code)) { popUpTo(Routes.HOME) } },
                )
            }
            composable(Routes.BATTLE, arguments = listOf(navArgument("code") { type = NavType.StringType })) { entry ->
                BattleScreen(
                    code = entry.arguments?.getString("code").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onRematch = { opponent -> nav.navigate(Routes.challenge(opponent)) { popUpTo(Routes.HOME) } },
                )
            }
            composable(Routes.LOCAL, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                LocalBattleScreen(id = entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
            }
            composable(Routes.PASS) { PassPhoneScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.AI) { VsAiScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.AI_DAILY) { VsAiScreen(onBack = { nav.popBackStack() }, daily = true) }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { nav.popBackStack() }, onRules = { nav.navigate(Routes.RULES_VIEW) })
            }
        }
    }
}
