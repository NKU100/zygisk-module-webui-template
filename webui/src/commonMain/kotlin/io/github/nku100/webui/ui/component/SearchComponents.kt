package io.github.nku100.webui.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.zIndex
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.cancel
import io.github.nku100.webui.generated.resources.clear
import io.github.nku100.webui.generated.resources.search
import io.github.nku100.webui.platform.isAndroidPlatform
import io.github.nku100.webui.platform.statusBarTopPadding
import io.github.nku100.webui.ui.util.defaultBlurEffect
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.basic.SearchCleanup
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun SearchAnchor(
    state: SearchPanelState,
    label: String,
    isActive: Boolean = true,
    topPadding: () -> Dp = { 12.dp },
    contentPadding: PaddingValues = PaddingValues(0.dp),
    blurBackdrop: LayerBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") enableBlur: Boolean = false,
    onExpand: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (MutableState<Dp>) -> Unit,
) {
    val density = LocalDensity.current
    val boxHeight = remember { mutableStateOf(0.dp) }
    val currentOnExpand by rememberUpdatedState(onExpand)
    val phase = state.phase
    val anchorOffsetPx = with(density) {
        (state.anchorOffsetY.value * density.density * 0.9f).toInt()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(10f)
            .alpha(if (phase == SearchPanelPhase.Collapsed) 1f else 0f)
            .offset(y = contentPadding.calculateTopPadding())
            .onGloballyPositioned { coordinates ->
                val y = coordinates.positionInWindow().y
                with(density) {
                    state.updateAnchorOffset(y.toDp())
                    boxHeight.value = coordinates.size.height.toDp()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    state.expand()
                    currentOnExpand()
                }
            }
            .then(
                if (blurBackdrop != null) {
                    Modifier.defaultBlurEffect(blurBackdrop)
                } else {
                    Modifier.background(colorScheme.surface)
                }
            )
    ) {
        SearchBarFake(
            label = label,
            searchBarTopPadding = topPadding,
            innerPadding = contentPadding,
        )
        if (isActive && (phase == SearchPanelPhase.Collapsed || phase == SearchPanelPhase.Expanding)) {
            WebViewImeFocusPrimer(
                active = phase == SearchPanelPhase.Collapsed,
                onActivate = {
                    state.expand()
                    currentOnExpand()
                },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
    Box {
        AnimatedVisibility(
            visible = phase == SearchPanelPhase.Collapsed || phase == SearchPanelPhase.Collapsing,
            enter = fadeIn(tween(300, easing = LinearOutSlowInEasing)) +
                slideInVertically(tween(300, easing = LinearOutSlowInEasing)) { -anchorOffsetPx },
            exit = fadeOut(tween(300, easing = LinearOutSlowInEasing)) +
                slideOutVertically(tween(300, easing = LinearOutSlowInEasing)) { -anchorOffsetPx },
        ) {
            content(boxHeight)
        }
    }
}

@Composable
fun SearchPanelOverlay(
    state: SearchPanelState,
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    resultStatus: SearchResultStatus,
    isActive: Boolean,
    onCancel: () -> Unit,
    defaultContent: @Composable () -> Unit,
    resultContent: @Composable () -> Unit,
    onCloseCompleted: () -> Unit,
    topPadding: () -> Dp = { 12.dp },
) {
    val phase = state.phase
    val expandedTarget = phase == SearchPanelPhase.Expanding || phase == SearchPanelPhase.Expanded
    val currentOnCloseCompleted by rememberUpdatedState(onCloseCompleted)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnQueryChange by rememberUpdatedState(onQueryChange)

    val systemBarsPadding = if (isAndroidPlatform) {
        WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    } else {
        statusBarTopPadding()
    }
    val animatedTopPadding by animateDpAsState(
        targetValue = if (expandedTarget) {
            systemBarsPadding + 5.dp
        } else {
            max(state.anchorOffsetY, 0.dp)
        },
        animationSpec = tween(300, easing = LinearOutSlowInEasing),
        label = "SearchPagerTopPadding",
    ) {
        if (state.onAnimationSettled()) {
            currentOnCloseCompleted()
        }
    }
    val surfaceAlpha by animateFloatAsState(
        targetValue = if (expandedTarget) 1f else 0f,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "SearchPagerSurfaceAlpha",
    )
    val surfaceColor = colorScheme.surface
    val noOpDragState = rememberDraggableState { }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(5f)
            .drawBehind { drawRect(surfaceColor.copy(alpha = surfaceAlpha)) }
            .then(
                if (isActive && phase != SearchPanelPhase.Collapsed) {
                    Modifier
                        .semantics { onClick { false } }
                        .pointerInput(Unit) { detectTapGestures { } }
                        .draggable(
                            state = noOpDragState,
                            orientation = Orientation.Horizontal,
                        )
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = animatedTopPadding)
                .then(
                    if (phase != SearchPanelPhase.Collapsed) {
                        Modifier.background(colorScheme.surface)
                    } else {
                        Modifier
                    }
                ),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (phase != SearchPanelPhase.Collapsed) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(colorScheme.surface),
                ) {
                    SearchQueryField(
                        label = label,
                        query = query,
                        onQueryChange = { currentOnQueryChange(it) },
                        expanded = expandedTarget,
                        onExpandedChange = { expanded ->
                            if (expanded) {
                                if (state.phase == SearchPanelPhase.Collapsed ||
                                    state.phase == SearchPanelPhase.Collapsing
                                ) {
                                    state.expand()
                                }
                            } else if (state.phase == SearchPanelPhase.Expanding ||
                                state.phase == SearchPanelPhase.Expanded
                            ) {
                                currentOnCancel()
                            }
                        },
                        searchBarTopPadding = topPadding,
                    )
                }
            }
            AnimatedVisibility(
                visible = expandedTarget,
                enter = expandHorizontally() + slideInHorizontally(initialOffsetX = { it }),
                exit = shrinkHorizontally() + slideOutHorizontally(targetOffsetX = { it }),
            ) {
                Text(
                    text = stringResource(Res.string.cancel),
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 4.dp, end = 16.dp, bottom = 6.dp)
                        .deferredTopPadding(topPadding)
                        .clickable(
                            interactionSource = null,
                            enabled = phase == SearchPanelPhase.Expanded,
                            indication = null,
                        ) {
                            currentOnCancel()
                        },
                )
            }
        }
        AnimatedVisibility(
            visible = phase == SearchPanelPhase.Expanded,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            when (resultStatus) {
                SearchResultStatus.Default -> defaultContent()
                SearchResultStatus.Empty,
                SearchResultStatus.Loading,
                -> Unit
                SearchResultStatus.Results -> resultContent()
            }
        }
    }
}

@Composable
fun SearchQueryField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    searchBarTopPadding: () -> Dp = { 12.dp },
) {
    val focusRequester = remember { FocusRequester() }
    var requestedFocus by rememberSaveable { mutableStateOf(false) }

    InputField(
        query = query,
        onQueryChange = onQueryChange,
        label = "",
        leadingIcon = {
            Icon(
                imageVector = MiuixIcons.Basic.Search,
                contentDescription = stringResource(Res.string.search),
                modifier = Modifier
                    .size(44.dp)
                    .padding(start = 16.dp, end = 8.dp),
                tint = colorScheme.onSurfaceContainerHigh,
            )
        },
        trailingIcon = {
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                val clearSearch = { onQueryChange("") }
                Box(modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = MiuixIcons.Basic.SearchCleanup,
                        tint = colorScheme.onSurface,
                        contentDescription = stringResource(Res.string.clear),
                        modifier = Modifier
                            .matchParentSize()
                            .padding(start = 8.dp, end = 16.dp)
                            .clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                clearSearch()
                            },
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(start = 8.dp, end = 16.dp),
                    ) {
                        WebViewClearFocusGuard(
                            active = query.isNotEmpty() && expanded,
                            onClear = clearSearch,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .deferredTopPadding(searchBarTopPadding)
            .padding(bottom = 6.dp)
            .focusRequester(focusRequester)
            .semantics { contentDescription = label },
        onSearch = { },
        expanded = expanded,
        onExpandedChange = onExpandedChange,
    )
    LaunchedEffect(expanded) {
        if (!requestedFocus && expanded) {
            focusRequester.requestFocus()
            requestedFocus = true
        }
    }
}

@Composable
private fun SearchBarFake(
    label: String,
    searchBarTopPadding: () -> Dp = { 12.dp },
    innerPadding: PaddingValues = PaddingValues(0.dp),
    enableBlur: Boolean = false,
) {
    val layoutDirection = LocalLayoutDirection.current
    InputField(
        query = "",
        onQueryChange = { },
        label = label,
        leadingIcon = {
            Icon(
                imageVector = MiuixIcons.Basic.Search,
                contentDescription = stringResource(Res.string.search),
                modifier = Modifier
                    .size(44.dp)
                    .padding(start = 16.dp, end = 8.dp),
                tint = colorScheme.onSurfaceContainerHigh,
            )
        },
        modifier = Modifier
            .let { if (!enableBlur) it.background(colorScheme.surface) else it }
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(
                start = innerPadding.calculateStartPadding(layoutDirection),
                end = innerPadding.calculateEndPadding(layoutDirection),
            )
            .deferredTopPadding(searchBarTopPadding)
            .padding(bottom = 6.dp),
        onSearch = { },
        enabled = false,
        expanded = false,
        onExpandedChange = { },
    )
}

@Composable
fun SearchTopBarAnim(
    visible: Boolean,
    modifier: Modifier = Modifier,
    blurBackdrop: LayerBackdrop? = null,
    content: @Composable () -> Unit,
) {
    val topAppBarAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (visible) 550 else 0, easing = FastOutSlowInEasing),
        label = "SearchTopAppBarAlpha",
    )
    Box {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (blurBackdrop != null) {
                        Modifier.defaultBlurEffect(blurBackdrop)
                    } else {
                        Modifier.background(colorScheme.surface)
                    }
                )
        )
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .graphicsLayer { alpha = topAppBarAlpha }
            ) {
                content()
            }
        }
    }
}

internal fun Modifier.deferredTopPadding(top: () -> Dp): Modifier = layout { measurable, constraints ->
    val topPx = (top().value * density).toInt().coerceAtLeast(0)
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.minWidth,
            maxWidth = constraints.maxWidth,
            minHeight = (constraints.minHeight - topPx).coerceAtLeast(0),
            maxHeight = if (constraints.maxHeight == Constraints.Infinity) {
                Constraints.Infinity
            } else {
                (constraints.maxHeight - topPx).coerceAtLeast(0)
            },
        )
    )
    val width = constraints.constrainWidth(placeable.width)
    val height = constraints.constrainHeight(placeable.height + topPx)
    layout(width, height) {
        placeable.place(0, topPx)
    }
}
