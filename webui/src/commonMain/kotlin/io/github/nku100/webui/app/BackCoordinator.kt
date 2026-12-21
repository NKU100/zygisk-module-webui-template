package io.github.nku100.webui.app

data class BackSnapshot(
    val routeDepth: Int,
    val selectedTab: Int,
    val searchOpen: Boolean,
    val imeVisible: Boolean = false,
    val overlayDepth: Int = 0,
)

enum class BackAction {
    HideIme,
    PopRoute,
    CollapseSearch,
    GoHome,
    Exit,
}

fun resolveBack(snapshot: BackSnapshot): BackAction = when {
    snapshot.imeVisible -> BackAction.HideIme
    snapshot.routeDepth > 1 -> BackAction.PopRoute
    snapshot.searchOpen -> BackAction.CollapseSearch
    snapshot.selectedTab != 0 -> BackAction.GoHome
    else -> BackAction.Exit
}

fun canHandleBack(snapshot: BackSnapshot): Boolean =
    resolveBack(snapshot) != BackAction.Exit || snapshot.overlayDepth > 0

fun pendingBackDepth(snapshot: BackSnapshot): Int =
    (snapshot.routeDepth - 1).coerceAtLeast(0) +
        snapshot.overlayDepth.coerceAtLeast(0) +
        (if (snapshot.searchOpen) 1 else 0) +
        (if (snapshot.selectedTab != 0) 1 else 0)
