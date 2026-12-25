package io.github.nku100.webui.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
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
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchClearButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.glass.glassShadow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

private val SearchCapsuleShape = GlassShape(22.5.dp)
private val SearchBarRestTopPadding = 12.dp

@Composable
internal fun rememberSearchBarTopPadding(scrollBehavior: ScrollBehavior): () -> Dp =
    remember(scrollBehavior) {
        {
            val collapsedFraction = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
            max(
                GlassTopAppBarDefaults.BandOverhang,
                SearchBarRestTopPadding * (1f - collapsedFraction),
            )
        }
    }

@Composable
private fun Modifier.searchCapsule(backdrop: LayerBackdrop?): Modifier {
    val isDark = colorScheme.background.luminance() < 0.5f
    return glassPanel(
        backdrop = backdrop,
        shape = SearchCapsuleShape,
        style = GlassDefaults.style(isDark),
        material = GlassSearchOverlayDefaults.material(),
        stroke = GlassSearchOverlayDefaults.stroke(),
        shadow = GlassSearchOverlayDefaults.shadow(),
        shading = false,
        fallback = Modifier
            .clip(SearchCapsuleShape)
            .background(colorScheme.surfaceContainerHigh),
    )
}

@Composable
private fun SearchCapsuleSurface(
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop?,
    glassProgress: State<Float>,
    content: @Composable () -> Unit,
) {
    val isDark = colorScheme.background.luminance() < 0.5f
    val showGlass by remember(backdrop) {
        derivedStateOf { backdrop != null && glassProgress.value > 0.001f }
    }
    val stroke = GlassSearchOverlayDefaults.stroke()
    Box(
        modifier = modifier.glassShadow(
            shape = SearchCapsuleShape,
            shadow = GlassSearchOverlayDefaults.shadow(),
        )
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(SearchCapsuleShape)
                .background(colorScheme.surfaceContainerHigh)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = (1f - glassProgress.value).coerceIn(0f, 1f)
                }
                .edgeStroke(
                    shape = SearchCapsuleShape,
                    stroke = stroke,
                )
        )
        if (showGlass && backdrop != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = glassProgress.value }
                    .glass(
                        backdrop = backdrop,
                        shape = SearchCapsuleShape,
                        style = GlassDefaults.style(isDark),
                        material = GlassSearchOverlayDefaults.material(),
                        stroke = stroke,
                        shading = false,
                    )
            )
        }
        content()
    }
}

@Composable
fun SearchAnchor(
    state: SearchPanelState,
    label: String,
    isActive: Boolean = true,
    isContentScrolled: Boolean = false,
    topPadding: () -> Dp = { 12.dp },
    contentPadding: PaddingValues = PaddingValues(0.dp),
    blurBackdrop: LayerBackdrop? = null,
    enableBlur: Boolean = false,
    onExpand: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (MutableState<Dp>) -> Unit,
) {
    val density = LocalDensity.current
    val boxHeight = remember { mutableStateOf(0.dp) }
    val currentOnExpand by rememberUpdatedState(onExpand)
    val phase = state.phase
    val currentIsActive by rememberUpdatedState(isActive)
    val currentPhase by rememberUpdatedState(phase)
    val currentActivate by rememberUpdatedState {
        if (currentIsActive && currentPhase == SearchPanelPhase.Collapsed) {
            primeSearchImeFocus()
        }
        state.expand()
        currentOnExpand()
    }
    val glassProgress = animateFloatAsState(
        targetValue = if (enableBlur && isContentScrolled && blurBackdrop != null) 1f else 0f,
        animationSpec = tween(450, easing = LinearEasing),
        label = "SearchCapsuleGlass",
    )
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
                    currentActivate()
                }
            }
    ) {
        SearchBarFake(
            label = label,
            searchBarTopPadding = topPadding,
            innerPadding = contentPadding,
            blurBackdrop = blurBackdrop,
            glassProgress = glassProgress,
        )
        if (isActive && (phase == SearchPanelPhase.Collapsed || phase == SearchPanelPhase.Expanding)) {
            SearchImeFocusPrimer(
                active = phase == SearchPanelPhase.Collapsed,
                onActivate = { currentActivate() },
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
fun SearchTriggerButton(
    label: String,
    phase: SearchPanelPhase,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentIsActive by rememberUpdatedState(isActive)
    val currentPhase by rememberUpdatedState(phase)
    val currentActivate by rememberUpdatedState {
        if (currentIsActive && currentPhase == SearchPanelPhase.Collapsed) {
            primeSearchImeFocus()
        }
        currentOnClick()
    }
    Box(modifier = modifier) {
        GlassIconButton(onClick = { currentActivate() }) {
            Icon(
                imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                contentDescription = label,
                modifier = Modifier.size(28.dp),
                tint = colorScheme.onSurface,
            )
        }
        if (isActive && (phase == SearchPanelPhase.Collapsed || phase == SearchPanelPhase.Expanding)) {
            SearchImeFocusPrimer(
                active = phase == SearchPanelPhase.Collapsed,
                onActivate = { currentActivate() },
                modifier = Modifier.matchParentSize(),
            )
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
                        query = query,
                        onQueryChange = onQueryChange,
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
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp, end = 12.dp, bottom = 6.dp)
                        .deferredTopPadding(topPadding)
                ) {
                    GlassIconButton(onClick = currentOnCancel) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Close1.toImageVector(),
                            contentDescription = stringResource(Res.string.cancel),
                            modifier = Modifier.size(28.dp),
                            tint = colorScheme.onSurface,
                        )
                    }
                }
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
        color = Color.Transparent,
        leadingIcon = {
            Icon(
                imageVector = MiuixIcons.Symbol.Search.toImageVector(),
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
                    SearchClearButton(
                        onClick = clearSearch,
                        modifier = Modifier
                            .matchParentSize()
                            .padding(start = 8.dp, end = 16.dp),
                        contentDescription = stringResource(Res.string.clear),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(start = 8.dp, end = 16.dp),
                    ) {
                        SearchClearFocusGuard(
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
            .searchCapsule(backdrop = null)
            .focusRequester(focusRequester),
        onSearch = { },
        expanded = expanded,
        onExpandedChange = onExpandedChange,
    )
    LaunchedEffect(Unit) {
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
    blurBackdrop: LayerBackdrop? = null,
    glassProgress: State<Float>,
) {
    val layoutDirection = LocalLayoutDirection.current
    SearchCapsuleSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(
                start = innerPadding.calculateStartPadding(layoutDirection),
                end = innerPadding.calculateEndPadding(layoutDirection),
            )
            .deferredTopPadding(searchBarTopPadding)
            .padding(bottom = 6.dp),
        backdrop = blurBackdrop,
        glassProgress = glassProgress,
    ) {
        InputField(
            query = "",
            onQueryChange = { },
            label = label,
            color = Color.Transparent,
            leadingIcon = {
                Icon(
                    imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                    contentDescription = stringResource(Res.string.search),
                    modifier = Modifier
                        .size(44.dp)
                        .padding(start = 16.dp, end = 8.dp),
                    tint = colorScheme.onSurfaceContainerHigh,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            onSearch = { },
            enabled = false,
            expanded = false,
            onExpandedChange = { },
        )
    }
}

@Composable
fun SearchTopBarAnim(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val topAppBarAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (visible) 550 else 0, easing = FastOutSlowInEasing),
        label = "SearchTopAppBarAlpha",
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
