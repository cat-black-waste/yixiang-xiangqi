package com.yixiang.xiangqi.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.yixiang.xiangqi.AppController
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions

sealed interface Route : NavKey {
    data object Home : Route
    data object Game : Route
    data object Review : Route
    data object Settings : Route
    data object About : Route
}

/**
 * Single navigation stack with the Miuix NavDisplay: predictive back, slide/parallax
 * transitions and edge swipe-to-dismiss on secondary pages. The game screen is a
 * secondary page too, so swiping back saves the game (state lives in GameController).
 */
@Composable
fun YixiangNav(controller: AppController) {
    val backStack = remember { navBackStackOf(Route.Home) }
    fun push(route: Route) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }

    fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    NavDisplay(
        backStack = backStack,
        onBack = { pop() },
        transition = NavTransitions.MiuixDefault,
    ) {
        entry<Route.Home> {
            HomeScreen(
                controller = controller,
                onOpenGame = { push(Route.Game) },
                onOpenReview = { push(Route.Review) },
                onOpenSettings = { push(Route.Settings) },
                onOpenAbout = { push(Route.About) },
            )
        }
        entry<Route.Game>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            GameScreen(
                controller = controller,
                onBack = { pop() },
                onOpenReview = { push(Route.Review) },
            )
        }
        entry<Route.Review>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            ReviewScreen(controller = controller, onBack = { pop() })
        }
        entry<Route.Settings>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            SettingsScreen(controller = controller, onBack = { pop() })
        }
        entry<Route.About>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            AboutScreen(controller = controller, onBack = { pop() })
        }
    }
}
