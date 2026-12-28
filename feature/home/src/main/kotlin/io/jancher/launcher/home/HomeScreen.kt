package io.jancher.launcher.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.platform.LocalConfiguration
import io.jancher.launcher.designsystem.WallpaperType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.ComposedGroup
import io.jancher.launcher.model.App
import android.app.Activity
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.jancher.launcher.data.HomeLook
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.Mono
import io.jancher.launcher.model.UpdateState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    searchState: SearchUiState,
    onToggleGroup: (Long) -> Unit,
    onExpandGroup: (Long?) -> Unit,
    onLongClickApp: (App) -> Unit,
    onOpenSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    menuState: MenuUiState,
    onCloseMenu: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAppInfo: () -> Unit,
    updateState: UpdateState,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    settingsActions: SettingsActions,
    isDefaultHome: Boolean,
    versionName: String,
    updatesSupported: Boolean,
    editorActions: GroupEditorActions,
    onSetMembership: (Long, io.jancher.launcher.model.ComponentKey, Boolean) -> Unit,
    onRenameApp: (io.jancher.launcher.model.ComponentKey, String?) -> Unit,
    onSetIcon: (io.jancher.launcher.model.ComponentKey, io.jancher.launcher.model.CustomIcon?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val instrument = state.settings.look == HomeLook.INSTRUMENT
    val accent = resolveColor(state.settings.accent)
    var railPreview by remember { mutableStateOf<Int?>(null) }

    // Рельс: звезда (избранное), затем только непустые группы — «#» и буквы.
    val railGroups = remember(state.groups) {
        state.groups.filter { it.apps.isNotEmpty() && it.group.showOnRail }
    }
    fun groupAt(index: Int): ComposedGroup? = if (index == 0) null else railGroups.getOrNull(index - 1)

    // Пока палец на рельсе, в фокусе группа под пальцем; потом — открытая.
    // Звезда (индекс 0) возвращает к часам и избранному.
    val focusId: Long? = railPreview?.let { groupAt(it)?.group?.id }
    val openId = state.expandedGroupId?.takeIf { id -> railGroups.any { it.group.id == id } }
    val lettersMode = if (railPreview != null) railPreview != 0 else openId != null
    val targetId = focusId ?: openId
    val dim by animateFloatAsState(if (lettersMode) 0.42f else 0f, tween(240), label = "dim")
    val screenH = LocalConfiguration.current.screenHeightDp
    val topGap = (screenH * 0.17f).dp

    // Все буквы — один сплошной список: при ведении по рельсу он только
    // прокручивается к нужной букве, соседние видны выше и ниже.
    val lines = remember(railGroups) { buildLetterLines(railGroups) }
    val headerIndex = remember(lines) {
        lines.withIndex().filter { it.value is LetterLine.Header }
            .associate { (it.value as LetterLine.Header).group.group.id to it.index }
    }
    var pickY by remember { mutableStateOf<Float?>(null) }
    var pickedKey by remember { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()
    val launcher = LocalAppLauncher.current
    val view = LocalView.current
    // Для лаунчера «назад» — это не выход, а возврат к исходному состоянию
    // главного экрана. Выходить некуда: это и есть корень системы.
    BackHandler(
        enabled = searchState.active || menuState.app != null ||
            state.expandedGroupId != null,
    ) {
        when {
            state.editor != null -> Unit
            menuState.app != null -> onCloseMenu()
            searchState.active -> onCloseSearch()
            else -> onExpandGroup(null)
        }
    }

    // Главный экран тёмный в любой теме, и значки состояния на нём светлые.
    // Настройки и редактор групп следуют теме.
    val ios = LocalIos.current
    val lightPage = (state.settingsPage != null || state.editor != null) && !ios.dark
    LaunchedEffect(lightPage) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightPage
            isAppearanceLightNavigationBars = lightPage
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .swipeUpFromBottom(enabled = !searchState.active, onTriggered = onOpenSearch)
            // Долгое нажатие по пустому месту — вход в настройки. Модификатор
            // стоит на контейнере под списком, поэтому строки приложений
            // забирают своё долгое нажатие раньше и меню не конфликтует.
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (state.expandedGroupId != null) onExpandGroup(null) },
                    onLongPress = { settingsActions.open(SettingsPage.MAIN) },
                )
            },
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (instrument) 1f else dim)))

        AnimatedContent(
            targetState = lettersMode,
            transitionSpec = {
                (fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.85f, stiffness = 520f), initialScale = 0.98f))
                    .togetherWith(fadeOut(tween(90)))
            },
            label = "home",
        ) { letters ->
            if (!letters) {
                if (instrument) {
                    InstrumentHome(state, accent, onLongClickApp, settingsActions::open)
                } else {
                    GlassHome(state, onLongClickApp, onOpenSearch, settingsActions::open)
                }
            } else {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = headerIndex[targetId] ?: 0)
                var listTop by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(targetId) {
                    headerIndex[targetId]?.let { listState.animateScrollToItem(it) }
                }
                // Палец ушёл с рельса на список: подсвечивается строка под ним.
                LaunchedEffect(pickY) {
                    val y = pickY
                    val key = if (y == null) null else {
                        val local = y - listTop - listState.layoutInfo.beforeContentPadding
                        listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { local >= it.offset && local < it.offset + it.size }
                            ?.key as? String
                    }?.takeIf { it.startsWith("a-") }
                    if (key != pickedKey) {
                        pickedKey = key
                        if (key != null) haptics.tick()
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .onGloballyPositioned { listTop = it.positionInRoot().y },
                    contentPadding = PaddingValues(
                        start = 24.dp, end = 72.dp,
                        top = (screenH * 0.26f).dp, bottom = (screenH * 0.62f).dp,
                    ),
                ) {
                    items(lines, key = { it.key }) { line ->
                        val gid = line.group.group.id
                        val alpha by animateFloatAsState(
                            if (focusId == null || focusId == gid) 1f else 0.28f,
                            spring(stiffness = 900f), label = "focus",
                        )
                        when (line) {
                            is LetterLine.Header -> Text(
                                text = line.group.group.title,
                                style = if (instrument) {
                                    WallpaperType.letter.copy(fontFamily = Mono, fontSize = 15.sp, lineHeight = 20.sp, color = accent)
                                } else {
                                    WallpaperType.letter
                                },
                                modifier = Modifier
                                    .padding(top = 18.dp, bottom = 4.dp)
                                    .graphicsLayer { this.alpha = alpha },
                            )
                            is LetterLine.Apps -> {
                                val picked = line.key == pickedKey
                                // Пружина проскакивает ниже нуля, а отрицательный отступ роняет приложение.
                                val spring by animateFloatAsState(if (picked) 1f else 0f, spring(0.7f, 700f), label = "pick")
                                val lift = spring.coerceAtLeast(0f)
                                Box(
                                    Modifier
                                        .graphicsLayer {
                                            this.alpha = alpha
                                            val s = 1f + 0.05f * lift
                                            scaleX = s; scaleY = s
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (instrument) accent.copy(alpha = lift.coerceIn(0f, 1f)) else Color.White.copy(alpha = 0.14f * lift))
                                        .padding(horizontal = (8 * lift).dp),
                                ) {
                                    AppLine(
                                        line.apps, line.group.group.layout, onLongClickApp,
                                        // На ярком цвете белый текст читается плохо.
                                        textColor = if (instrument && picked) Color.Black else Color.White,
                                    )
                                 }
                            }
                        }
                    }
                }
            }
        }

        GroupRail(
            labels = listOf("☆") + railGroups.map { it.group.title },
            onPreview = { railPreview = it },
            onCommit = { index -> onExpandGroup(groupAt(index)?.group?.id) },
            onPick = { pickY = it },
            onPickRelease = {
                val app = lines.firstOrNull { it.key == pickedKey }
                    ?.let { (it as? LetterLine.Apps)?.apps?.singleOrNull() }
                if (app != null) {
                    haptics.confirm()
                    launcher.launch(app.key, view, null)
                }
                pickedKey = null
            },
            scaleColor = if (instrument) accent else null,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .systemBarsPadding()
                .padding(top = topGap / 2, end = RAIL_EDGE_INSET),
        )

        state.settingsPage?.let { page ->
            SettingsOverlay(
                page = page,
                settings = state.settings,
                widgets = state.widgets,
                sampleApps = (state.favorites + state.allApps).distinct(),
                isDefaultHome = isDefaultHome,
                versionName = versionName,
                updatesSupported = updatesSupported,
                actions = settingsActions,
            )
        }

        state.editor?.let { route ->
            GroupEditor(
                groups = state.allGroups,
                allApps = state.allApps,
                openGroupId = route.takeIf { it != EDITOR_LIST },
                actions = editorActions,
            )
        }

        menuState.app?.let { app ->
            AppMenu(
                app = app,
                isFavorite = menuState.isFavorite,
                groups = menuState.groups,
                onSetMembership = { id, include -> onSetMembership(id, app.key, include) },
                customIcon = state.customIcons[app.key.asString()],
                onSetIcon = { onSetIcon(app.key, it) },
                onRename = { onRenameApp(app.key, it) },
                onToggleFavorite = onToggleFavorite,
                onOpenAppInfo = onOpenAppInfo,
                onDismiss = onCloseMenu,
            )
        }

        UpdateBanner(
            state = updateState,
            onDownload = onDownloadUpdate,
            onInstall = onInstallUpdate,
            onDismiss = onDismissUpdate,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding(),
        )

        if (searchState.active) {
            SearchOverlay(
                state = searchState,
                onQueryChange = onQueryChange,
                onDismiss = onCloseSearch,
                onLongClickApp = onLongClickApp,
                instrument = instrument,
            )
        }

    }
}

/**
 * Рельс отодвинут от края: последние ~20dp экрана принадлежат системному
 * жесту «назад», и попытка их отобрать ломает навигацию всей системы.
 */
private val RAIL_EDGE_INSET = 20.dp

/** Строка сплошного списка букв: заголовок буквы или строка приложений. */
private sealed interface LetterLine {
    val key: String
    val group: ComposedGroup

    data class Header(override val group: ComposedGroup) : LetterLine {
        override val key = "h-" + group.group.id
    }

    data class Apps(override val group: ComposedGroup, val apps: List<App>) : LetterLine {
        override val key = "a-" + group.group.id + "-" + apps.first().key.asString()
    }
}

private fun buildLetterLines(groups: List<ComposedGroup>): List<LetterLine> = groups.flatMap { g ->
    listOf(LetterLine.Header(g)) + g.apps.chunked(g.group.layout.columns()).map { LetterLine.Apps(g, it) }
}
