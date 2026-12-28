package io.jancher.launcher.home

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.ComposedGroup
import io.jancher.launcher.data.RuleConfig
import io.jancher.launcher.designsystem.IosCheck
import io.jancher.launcher.designsystem.IosRow
import io.jancher.launcher.designsystem.IosSection
import io.jancher.launcher.designsystem.IosSegmented
import io.jancher.launcher.designsystem.IosSwitch
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.iosPress
import io.jancher.launcher.model.App
import io.jancher.launcher.model.ComponentKey
import io.jancher.launcher.model.GroupLayout
import io.jancher.launcher.model.GroupRole
import io.jancher.launcher.model.GroupRule
import io.jancher.launcher.model.GroupSort

/** Что умеет делать редактор. Один объект вместо дюжины лямбд в сигнатурах. */
interface GroupEditorActions {
    fun close()
    fun open(groupId: Long?)
    fun create(title: String)
    fun move(groupId: Long, delta: Int)
    fun delete(groupId: Long)
    fun rename(groupId: Long, title: String)
    fun setRule(groupId: Long, rule: RuleConfig?)
    fun setLayout(groupId: Long, layout: GroupLayout)
    fun setSort(groupId: Long, sort: GroupSort)
    fun setHidden(groupId: Long, hidden: Boolean)
    fun setMember(groupId: Long, key: ComponentKey, include: Boolean)
    fun moveApp(groupId: Long, order: List<ComponentKey>, key: ComponentKey, delta: Int)
}

/**
 * Редактор групп: список групп и экран одной группы, переход между ними —
 * сдвигом вбок, как навигация UINavigationController.
 */
@Composable
fun GroupEditor(
    groups: List<ComposedGroup>,
    allApps: List<App>,
    openGroupId: Long?,
    actions: GroupEditorActions,
) {
    val ios = LocalIos.current
    BackHandler { if (openGroupId != null) actions.open(null) else actions.close() }

    Box(
        Modifier
            .fillMaxSize()
            .background(ios.groupedBackground)
            // Перехватываем касания, чтобы они не доходили до главного экрана.
            .iosPress(onClick = {}),
    ) {
        AnimatedContent(
            targetState = openGroupId,
            transitionSpec = {
                val forward = targetState != null
                val dur = 380
                (slideInHorizontally(tween(dur)) { if (forward) it else -it / 3 } + fadeIn(tween(dur)))
                    .togetherWith(
                        slideOutHorizontally(tween(dur)) { if (forward) -it / 3 else it } + fadeOut(tween(dur)),
                    )
            },
            label = "editor",
        ) { id ->
            val group = groups.firstOrNull { it.group.id == id }
            if (id == null || group == null) {
                GroupList(groups, actions)
            } else {
                GroupDetail(group, allApps, actions)
            }
        }
    }
}

@Composable
internal fun NavBar(back: String, onBack: () -> Unit, trailing: String? = null, onTrailing: () -> Unit = {}) {
    val ios = LocalIos.current
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "‹ $back",
            style = IosType.body,
            color = ios.tint,
            modifier = Modifier.iosPress(onClick = onBack).padding(8.dp),
        )
        Spacer(Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing,
                style = IosType.headline,
                color = ios.tint,
                modifier = Modifier.iosPress(onClick = onTrailing).padding(8.dp),
            )
        }
    }
}

@Composable
internal fun LargeTitle(text: String) {
    Text(
        text,
        style = IosType.largeTitle,
        color = LocalIos.current.label,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp),
    )
}

@Composable
private fun GroupList(groups: List<ComposedGroup>, actions: GroupEditorActions) {
    val ios = LocalIos.current
    var editing by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        item {
            NavBar(stringResource(R.string.settings), actions::close, stringResource(if (editing) R.string.done else R.string.order)) { editing = !editing }
            LargeTitle(stringResource(R.string.groups))
        }
        // Сверху: под списком из шестидесяти букв кнопку не найти.
        item {
            val newGroup = stringResource(R.string.group_new)
            IosSection {
                IosRow(title = newGroup, titleColor = ios.tint, last = true, onClick = { actions.create(newGroup) })
            }
        }
        item {
            IosSection(
                footer = stringResource(R.string.groups_note),
            ) {
                groups.forEachIndexed { i, composed ->
                    val g = composed.group
                    IosRow(
                        title = g.title,
                        value = if (g.hidden) {
                            stringResource(R.string.group_hidden, composed.apps.size)
                        } else {
                            composed.apps.size.toString()
                        },
                        chevron = !editing,
                        last = i == groups.lastIndex,
                        onClick = if (editing) null else ({ actions.open(g.id) }),
                        trailing = if (editing) {
                            {
                                ArrowButton("↑", stringResource(R.string.move_up), enabled = i > 0) { actions.move(g.id, -1) }
                                ArrowButton("↓", stringResource(R.string.move_down), enabled = i < groups.lastIndex) { actions.move(g.id, 1) }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArrowButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val ios = LocalIos.current
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(ios.fill)
            .iosPress(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = IosType.headline, color = if (enabled) ios.tint else ios.tertiaryLabel)
    }
}

private val CATEGORIES = listOf(
    0 to R.string.category_games, 1 to R.string.category_audio, 2 to R.string.category_video,
    3 to R.string.category_photo, 4 to R.string.category_social, 5 to R.string.category_news,
    6 to R.string.category_maps, 7 to R.string.category_work, 8 to R.string.category_accessibility,
)

@Composable
private fun GroupDetail(composed: ComposedGroup, allApps: List<App>, actions: GroupEditorActions) {
    val ios = LocalIos.current
    val g = composed.group
    var query by rememberSaveable(g.id) { mutableStateOf("") }
    var confirmDelete by remember(g.id) { mutableStateOf(false) }
    val inGroup = composed.apps.map { it.key }.toSet()

    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        item {
            NavBar(stringResource(R.string.groups), { actions.open(null) })
            LargeTitle(g.title)
        }

        item {
            IosSection(header = stringResource(R.string.name)) {
                IosTextField(
                    initial = g.title,
                    key = g.id,
                    placeholder = stringResource(R.string.group_name),
                    onCommit = { actions.rename(g.id, it) },
                )
            }
        }

        if (g.role != GroupRole.FAVORITES) {
            item { RuleSection(g.id, g.rule, actions) }
        }

        if (g.role != GroupRole.FAVORITES) item {
            IosSection(header = stringResource(R.string.layout)) {
                Box(Modifier.padding(12.dp)) {
                    IosSegmented(
                        options = listOf(
                            stringResource(R.string.layout_list), stringResource(R.string.layout_comfort),
                            stringResource(R.string.layout_grid), stringResource(R.string.layout_buttons),
                        ),
                        selected = g.layout.ordinal,
                        onSelect = { actions.setLayout(g.id, GroupLayout.entries[it]) },
                    )
                }
            }
        }

        item {
            IosSection(
                header = stringResource(R.string.order),
                footer = stringResource(R.string.order_note),
            ) {
                Box(Modifier.padding(12.dp)) {
                    IosSegmented(
                        options = listOf(
                            stringResource(R.string.sort_manual), stringResource(R.string.sort_alpha),
                            stringResource(R.string.sort_often), stringResource(R.string.sort_new),
                        ),
                        selected = g.sort.ordinal,
                        onSelect = { actions.setSort(g.id, GroupSort.entries[it]) },
                    )
                }
            }
        }

        item {
            IosSection {
                IosRow(
                    title = stringResource(R.string.group_hide),
                    last = true,
                    trailing = { IosSwitch(g.hidden, { actions.setHidden(g.id, it) }) },
                )
            }
        }

        item {
            IosSection(header = stringResource(R.string.in_group, composed.apps.size)) {
                if (composed.apps.isEmpty()) {
                    IosRow(title = stringResource(R.string.group_empty), titleColor = ios.secondaryLabel, last = true)
                }
                val order = composed.apps.map { it.key }
                composed.apps.forEachIndexed { i, app ->
                    AppEditRow(
                        app = app,
                        included = true,
                        last = i == composed.apps.lastIndex,
                        onToggle = { actions.setMember(g.id, app.key, false) },
                        reorder = g.sort == GroupSort.MANUAL,
                        canUp = i > 0,
                        canDown = i < composed.apps.lastIndex,
                        onMove = { actions.moveApp(g.id, order, app.key, it) },
                    )
                }
            }
        }

        item {
            IosSection(header = stringResource(R.string.widget_add)) {
                IosTextField(
                    initial = query,
                    key = "q${g.id}",
                    placeholder = stringResource(R.string.app_search),
                    onChange = { query = it },
                )
            }
        }
        addList(g.id, allApps.filter { it.key !in inGroup }, query, actions)

        if (g.role != GroupRole.FAVORITES) {
            item {
                IosSection(
                    footer = if (confirmDelete) stringResource(R.string.group_delete_note) else null,
                ) {
                    IosRow(
                        title = if (confirmDelete) {
                            stringResource(R.string.group_delete_confirm, g.title)
                        } else {
                            stringResource(R.string.group_delete)
                        },
                        titleColor = ios.red,
                        last = true,
                        onClick = {
                            if (confirmDelete) actions.delete(g.id) else confirmDelete = true
                        },
                    )
                }
            }
        }
    }
}

private fun LazyListScope.addList(groupId: Long, apps: List<App>, query: String, actions: GroupEditorActions) {
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) apps else apps.filter { it.displayLabel.lowercase().contains(q) }
    items(shown.size, key = { "add-${shown[it].key.asString()}" }) { i ->
        val app = shown[i]
        val first = i == 0
        val last = i == shown.lastIndex
        Box(Modifier.padding(horizontal = 16.dp)) {
            Box(
                Modifier.clip(
                    RoundedCornerShape(
                        topStart = if (first) 10.dp else 0.dp, topEnd = if (first) 10.dp else 0.dp,
                        bottomStart = if (last) 10.dp else 0.dp, bottomEnd = if (last) 10.dp else 0.dp,
                    ),
                ),
            ) {
                AppEditRow(app = app, included = false, last = last, onToggle = {
                    actions.setMember(groupId, app.key, true)
                })
            }
        }
    }
}

@Composable
private fun AppEditRow(
    app: App,
    included: Boolean,
    last: Boolean,
    onToggle: () -> Unit,
    reorder: Boolean = false,
    canUp: Boolean = false,
    canDown: Boolean = false,
    onMove: (Int) -> Unit = {},
) {
    val ios = LocalIos.current
    val toggleLabel = stringResource(if (included) R.string.app_remove else R.string.app_add, app.displayLabel)
    IosRow(
        title = app.displayLabel,
        last = last,
        leading = {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (included) ios.red else ios.green)
                    .iosPress(onClick = onToggle)
                    .semantics { contentDescription = toggleLabel },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (included) "−" else "+",
                    style = IosType.headline.copy(fontWeight = FontWeight.Bold),
                    color = androidx.compose.ui.graphics.Color.White,
                )
            }
            AppIcon(key = app.key, size = 30.dp)
        },
        trailing = if (reorder) {
            {
                ArrowButton("↑", stringResource(R.string.move_up), canUp) { onMove(-1) }
                ArrowButton("↓", stringResource(R.string.move_down), canDown) { onMove(1) }
            }
        } else {
            null
        },
    )
}

@Composable
private fun RuleSection(groupId: Long, rule: GroupRule?, actions: GroupEditorActions) {
    val ios = LocalIos.current
    IosSection(
        header = stringResource(R.string.rule),
        footer = when (rule) {
            is GroupRule.Category -> stringResource(R.string.rule_category_note)
            GroupRule.Unassigned -> stringResource(R.string.rule_rest_note)
            else -> null
        },
    ) {
        IosRow(stringResource(R.string.rule_none), trailing = { IosCheck(rule == null) }) {
            actions.setRule(groupId, null)
        }
        IosRow(stringResource(R.string.rule_letter), trailing = { IosCheck(rule is GroupRule.AlphaRange) }) {
            if (rule !is GroupRule.AlphaRange) actions.setRule(groupId, RuleConfig.Alpha('A', 'D'))
        }
        if (rule is GroupRule.AlphaRange) {
            Row(
                Modifier.fillMaxWidth().background(ios.cell).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.rule_from), style = IosType.body, color = ios.secondaryLabel)
                LetterField(rule.from) { actions.setRule(groupId, RuleConfig.Alpha(it, maxOf(it, rule.to))) }
                Text(stringResource(R.string.rule_to), style = IosType.body, color = ios.secondaryLabel)
                LetterField(rule.to) { actions.setRule(groupId, RuleConfig.Alpha(minOf(it, rule.from), it)) }
            }
        }
        IosRow(stringResource(R.string.rule_category), trailing = { IosCheck(rule is GroupRule.Category) }) {
            if (rule !is GroupRule.Category) actions.setRule(groupId, RuleConfig.Category(0))
        }
        if (rule is GroupRule.Category) {
            CATEGORIES.forEach { (value, title) ->
                IosRow(
                    "    " + stringResource(title),
                    titleColor = ios.secondaryLabel,
                    trailing = { IosCheck(rule.playCategory == value) },
                ) { actions.setRule(groupId, RuleConfig.Category(value)) }
            }
        }
        IosRow(stringResource(R.string.rule_rest), trailing = { IosCheck(rule == GroupRule.Unassigned) }) {
            actions.setRule(groupId, RuleConfig.Unassigned)
        }
        IosRow(stringResource(R.string.rule_all), last = true, trailing = { IosCheck(rule == GroupRule.AllApps) }) {
            actions.setRule(groupId, RuleConfig.AllApps)
        }
    }
}

@Composable
private fun LetterField(value: Char, onChange: (Char) -> Unit) {
    val ios = LocalIos.current
    var text by remember(value) { mutableStateOf(value.toString()) }
    BasicTextField(
        value = text,
        onValueChange = { raw ->
            val c = raw.lastOrNull()?.uppercaseChar()
            text = c?.toString().orEmpty()
            if (c != null && c.isLetter()) onChange(c)
        },
        singleLine = true,
        textStyle = IosType.title3.copy(color = ios.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        cursorBrush = SolidColor(ios.tint),
        modifier = Modifier
            .width(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ios.fill)
            .padding(vertical = 6.dp),
    )
}

/**
 * Поле ввода iOS. Название сохраняется по «Готово» на клавиатуре и при уходе
 * с экрана, а не на каждую букву: иначе каждая буква — запись на диск.
 */
@Composable
fun IosTextField(
    initial: String,
    key: Any,
    placeholder: String,
    onCommit: (String) -> Unit = {},
    onChange: (String) -> Unit = {},
) {
    val ios = LocalIos.current
    var text by remember(key) { mutableStateOf(initial) }
    val latest by androidx.compose.runtime.rememberUpdatedState(text)
    androidx.compose.runtime.DisposableEffect(key) {
        onDispose { if (latest.isNotBlank() && latest != initial) onCommit(latest.trim()) }
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
        if (text.isEmpty()) Text(placeholder, style = IosType.body, color = ios.tertiaryLabel)
        BasicTextField(
            value = text,
            onValueChange = { text = it; onChange(it) },
            singleLine = true,
            textStyle = IosType.body.copy(color = ios.label),
            cursorBrush = SolidColor(ios.tint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                if (text.isNotBlank()) onCommit(text.trim())
            }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
