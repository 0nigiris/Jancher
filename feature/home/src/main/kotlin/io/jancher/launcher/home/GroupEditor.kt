package io.jancher.launcher.home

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
    fun create()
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
            NavBar("Настройки", actions::close, if (editing) "Готово" else "Порядок") { editing = !editing }
            LargeTitle("Группы")
        }
        // Сверху: под списком из шестидесяти букв кнопку не найти.
        item {
            IosSection {
                IosRow(title = "Новая группа", titleColor = ios.tint, last = true, onClick = actions::create)
            }
        }
        item {
            IosSection(
                footer = "Группа сама собирает приложения по правилу, а ручные решения важнее правила. " +
                    "Одно приложение может лежать в нескольких группах.",
            ) {
                groups.forEachIndexed { i, composed ->
                    val g = composed.group
                    IosRow(
                        title = g.title,
                        value = buildString {
                            if (g.hidden) append("скрыта · ")
                            append(composed.apps.size)
                        },
                        chevron = !editing,
                        last = i == groups.lastIndex,
                        onClick = if (editing) null else ({ actions.open(g.id) }),
                        trailing = if (editing) {
                            {
                                ArrowButton("↑", "Выше", enabled = i > 0) { actions.move(g.id, -1) }
                                ArrowButton("↓", "Ниже", enabled = i < groups.lastIndex) { actions.move(g.id, 1) }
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
    0 to "Игры", 1 to "Музыка и аудио", 2 to "Видео", 3 to "Фото",
    4 to "Общение", 5 to "Новости", 6 to "Карты", 7 to "Работа", 8 to "Специальные возможности",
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
            NavBar("Группы", { actions.open(null) })
            LargeTitle(g.title)
        }

        item {
            IosSection(header = "Название") {
                IosTextField(
                    initial = g.title,
                    key = g.id,
                    placeholder = "Название группы",
                    onCommit = { actions.rename(g.id, it) },
                )
            }
        }

        if (g.role != GroupRole.FAVORITES) {
            item { RuleSection(g.id, g.rule, actions) }
        }

        if (g.role != GroupRole.FAVORITES) item {
            IosSection(header = "Вид") {
                Box(Modifier.padding(12.dp)) {
                    IosSegmented(
                        options = listOf("Список", "Просторно", "Сетка", "Кнопки"),
                        selected = g.layout.ordinal,
                        onSelect = { actions.setLayout(g.id, GroupLayout.entries[it]) },
                    )
                }
            }
        }

        item {
            IosSection(
                header = "Порядок",
                footer = "«Часто» считает только запуски из Jancher, прямо на телефоне. " +
                    "Разрешение на статистику не нужно, наружу ничего не уходит.",
            ) {
                Box(Modifier.padding(12.dp)) {
                    IosSegmented(
                        options = listOf("Вручную", "А–Я", "Часто", "Новые"),
                        selected = g.sort.ordinal,
                        onSelect = { actions.setSort(g.id, GroupSort.entries[it]) },
                    )
                }
            }
        }

        item {
            IosSection {
                IosRow(
                    title = "Скрыть с главного экрана",
                    last = true,
                    trailing = { IosSwitch(g.hidden, { actions.setHidden(g.id, it) }) },
                )
            }
        }

        item {
            IosSection(header = "В группе · ${composed.apps.size}") {
                if (composed.apps.isEmpty()) {
                    IosRow(title = "Пока пусто", titleColor = ios.secondaryLabel, last = true)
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
            IosSection(header = "Добавить") {
                IosTextField(
                    initial = query,
                    key = "q${g.id}",
                    placeholder = "Поиск приложения",
                    onChange = { query = it },
                )
            }
        }
        addList(g.id, allApps.filter { it.key !in inGroup }, query, actions)

        if (g.role != GroupRole.FAVORITES) {
            item {
                IosSection(
                    footer = if (confirmDelete) "Приложения останутся в других группах и в поиске." else null,
                ) {
                    IosRow(
                        title = if (confirmDelete) "Точно удалить «${g.title}»" else "Удалить группу",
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
                    .semantics {
                        contentDescription = if (included) "Убрать ${app.displayLabel}" else "Добавить ${app.displayLabel}"
                    },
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
                ArrowButton("↑", "Выше", canUp) { onMove(-1) }
                ArrowButton("↓", "Ниже", canDown) { onMove(1) }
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
        header = "Само попадает",
        footer = when (rule) {
            is GroupRule.Category -> "Категорию указывает разработчик приложения, и у многих её нет. " +
                "Недостающее добавьте вручную ниже."
            GroupRule.Unassigned -> "Страховка: здесь всё, что не попало ни в одну другую группу."
            else -> null
        },
    ) {
        IosRow("Ничего, только вручную", trailing = { IosCheck(rule == null) }) {
            actions.setRule(groupId, null)
        }
        IosRow("По первой букве", trailing = { IosCheck(rule is GroupRule.AlphaRange) }) {
            if (rule !is GroupRule.AlphaRange) actions.setRule(groupId, RuleConfig.Alpha('A', 'D'))
        }
        if (rule is GroupRule.AlphaRange) {
            Row(
                Modifier.fillMaxWidth().background(ios.cell).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("от", style = IosType.body, color = ios.secondaryLabel)
                LetterField(rule.from) { actions.setRule(groupId, RuleConfig.Alpha(it, maxOf(it, rule.to))) }
                Text("до", style = IosType.body, color = ios.secondaryLabel)
                LetterField(rule.to) { actions.setRule(groupId, RuleConfig.Alpha(minOf(it, rule.from), it)) }
            }
        }
        IosRow("По категории", trailing = { IosCheck(rule is GroupRule.Category) }) {
            if (rule !is GroupRule.Category) actions.setRule(groupId, RuleConfig.Category(0))
        }
        if (rule is GroupRule.Category) {
            CATEGORIES.forEach { (value, title) ->
                IosRow(
                    "    $title",
                    titleColor = ios.secondaryLabel,
                    trailing = { IosCheck(rule.playCategory == value) },
                ) { actions.setRule(groupId, RuleConfig.Category(value)) }
            }
        }
        IosRow("Всё, что не попало в другие", trailing = { IosCheck(rule == GroupRule.Unassigned) }) {
            actions.setRule(groupId, RuleConfig.Unassigned)
        }
        IosRow("Все приложения", last = true, trailing = { IosCheck(rule == GroupRule.AllApps) }) {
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
