package io.jancher.launcher.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.ClockSettings
import io.jancher.launcher.data.ClockStyle
import io.jancher.launcher.data.IconSettings
import io.jancher.launcher.data.DEFAULT_ACCENT
import io.jancher.launcher.data.HomeLook
import io.jancher.launcher.data.Settings
import io.jancher.launcher.data.WidgetConfig
import io.jancher.launcher.data.activeClock
import io.jancher.launcher.data.activeIcons
import io.jancher.launcher.data.withClock
import io.jancher.launcher.data.withIcons
import io.jancher.launcher.platform.WidgetChoice
import androidx.compose.ui.graphics.SolidColor
import io.jancher.launcher.designsystem.IosCheck
import io.jancher.launcher.designsystem.IosRow
import io.jancher.launcher.designsystem.IosSection
import io.jancher.launcher.designsystem.IosSegmented
import io.jancher.launcher.designsystem.IosSwitch
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.iosPress
import io.jancher.launcher.model.App
import io.jancher.launcher.model.COLOR_FROM_WALLPAPER
import io.jancher.launcher.model.IconShape
import io.jancher.launcher.model.IconTreatment
import io.jancher.launcher.platform.IconPack

enum class SettingsPage { MAIN, CLOCK, ICONS, WIDGETS }

/** Всё, что настройки умеют делать за своими пределами. */
interface SettingsActions {
    fun open(page: SettingsPage)
    fun close()
    fun change(transform: (Settings) -> Settings)
    fun requestDefaultHome()
    fun checkUpdates()
    fun openGroups()
    fun exportConfig()
    fun importConfig()
    fun addWidget(choice: WidgetChoice)
    fun removeWidget(id: Int)
    fun resizeWidget(id: Int, heightDp: Int)
    fun raiseWidget(id: Int)
}

@Composable
fun SettingsOverlay(
    page: SettingsPage,
    settings: Settings,
    widgets: List<WidgetConfig>,
    sampleApps: List<App>,
    isDefaultHome: Boolean,
    versionName: String,
    updatesSupported: Boolean,
    actions: SettingsActions,
) {
    val ios = LocalIos.current
    BackHandler { if (page == SettingsPage.MAIN) actions.close() else actions.open(SettingsPage.MAIN) }

    Box(
        Modifier
            .fillMaxSize()
            .background(ios.groupedBackground)
            // Перехватываем касания, чтобы они не доходили до главного экрана.
            .iosPress(onClick = {}),
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState != SettingsPage.MAIN
                (slideInHorizontally(tween(320)) { if (forward) it else -it / 3 } + fadeIn(tween(320)))
                    .togetherWith(slideOutHorizontally(tween(320)) { if (forward) -it / 3 else it } + fadeOut(tween(320)))
            },
            label = "settings",
        ) { current ->
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                when (current) {
                    SettingsPage.MAIN -> {
                        NavBar(stringResource(R.string.back), actions::close)
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                            MainPage(settings, isDefaultHome, versionName, updatesSupported, actions)
                        }
                    }
                    SettingsPage.CLOCK -> {
                        NavBar(stringResource(R.string.settings), { actions.open(SettingsPage.MAIN) })
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                            ClockPage(settings.activeClock) { change -> actions.change { it.withClock(change(it.activeClock)) } }
                        }
                    }
                    SettingsPage.WIDGETS -> {
                        NavBar(stringResource(R.string.settings), { actions.open(SettingsPage.MAIN) })
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                            WidgetsPage(widgets, actions)
                        }
                    }
                    SettingsPage.ICONS -> {
                        NavBar(stringResource(R.string.settings), { actions.open(SettingsPage.MAIN) })
                        LargeTitle(stringResource(R.string.icons))
                        // Образец не прокручивается: иначе не видно, что меняет настройка внизу.
                        IconSample(sampleApps, settings.activeIcons.scale)
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                            IconsPage(settings.activeIcons) { change -> actions.change { it.withIcons(change(it.activeIcons)) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainPage(
    settings: Settings,
    isDefaultHome: Boolean,
    versionName: String,
    updatesSupported: Boolean,
    actions: SettingsActions,
) {
    val ios = LocalIos.current
    LargeTitle(stringResource(R.string.settings))

    if (!isDefaultHome) {
        IosSection(footer = stringResource(R.string.default_home_note)) {
            IosRow(stringResource(R.string.default_home), titleColor = ios.tint, last = true, onClick = actions::requestDefaultHome)
        }
    }

    val instrument = settings.look == HomeLook.INSTRUMENT
    LookPicker(settings) { look -> actions.change { it.copy(look = look) } }
    if (instrument) {
        IosSection(header = stringResource(R.string.accent)) {
            ColorRow(settings.accent, ACCENTS) { value -> actions.change { it.copy(accent = value) } }
        }
    }

    IosSection(footer = if (instrument) null else stringResource(R.string.true_black_note)) {
        IosRow(
            stringResource(R.string.clock),
            value = stringResource(settings.activeClock.style.label()),
            chevron = true,
            onClick = { actions.open(SettingsPage.CLOCK) },
        )
        IosRow(stringResource(R.string.icons), chevron = true, onClick = { actions.open(SettingsPage.ICONS) })
        IosRow(stringResource(R.string.widgets), chevron = true, onClick = { actions.open(SettingsPage.WIDGETS) })
        IosRow(stringResource(R.string.groups), chevron = true, last = instrument, onClick = actions::openGroups)
        // «Прибор» и так чёрный.
        if (!instrument) IosRow(
            stringResource(R.string.true_black),
            last = true,
            trailing = { IosSwitch(settings.trueBlack, { on -> actions.change { it.copy(trueBlack = on) } }) },
        )
    }

    IosSection(header = stringResource(R.string.backup), footer = stringResource(R.string.backup_note)) {
        IosRow(stringResource(R.string.export), titleColor = ios.tint, onClick = actions::exportConfig)
        IosRow(stringResource(R.string.import_), titleColor = ios.tint, last = true, onClick = actions::importConfig)
    }

    if (updatesSupported) {
        IosSection(footer = stringResource(R.string.check_updates_note)) {
            IosRow(stringResource(R.string.check_updates), titleColor = ios.tint, last = true, onClick = actions::checkUpdates)
        }
    }

    Text(
        "Jancher, " + stringResource(R.string.version, versionName) + "\n" + stringResource(R.string.license_note),
        style = IosType.footnote,
        color = ios.secondaryLabel,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
    )
}

/** Выбор вида главного экрана по маленьким образцам. */
@Composable
private fun LookPicker(settings: Settings, onPick: (HomeLook) -> Unit) {
    val ios = LocalIos.current
    val now = rememberNow()
    val accent = resolveColor(settings.accent)
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeLook.entries.forEach { look ->
            val chosen = look == settings.look
            val glass = look == HomeLook.GLASS
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier.weight(1f).iosPress(role = Role.RadioButton) { onPick(look) }.semantics { selected = chosen },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth().height(208.dp).clip(shape)
                        .background(if (glass) SAMPLE_WALLPAPER else SolidColor(Color.Black))
                        .border(if (chosen) 3.dp else 1.dp, if (chosen) ios.tint else ios.separator, shape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val part = Modifier.clip(RoundedCornerShape(9.dp))
                        .background(if (glass) Color(0x40FFFFFF) else InstrumentColors.tile)
                    Box(
                        if (glass) Modifier.padding(vertical = 14.dp) else part.fillMaxWidth().padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ClockFace(
                            (if (glass) settings.clock else settings.instrumentClock).copy(scale = 1f, showDate = false),
                            now,
                            previewScale = (if (glass) settings.clock else settings.instrumentClock).style.previewScale() * 0.8f,
                            accent = if (glass) null else accent,
                        )
                    }
                    if (glass) {
                        Box(part.fillMaxWidth().weight(1f))
                        Box(part.fillMaxWidth().height(18.dp))
                    } else {
                        repeat(2) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(part.weight(1f).fillMaxSize())
                                Box(part.weight(1f).fillMaxSize())
                            }
                        }
                    }
                }
                Text(
                    stringResource(if (glass) R.string.look_glass else R.string.look_instrument),
                    style = IosType.subheadline,
                    color = if (chosen) ios.tint else ios.secondaryLabel,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ClockPage(clock: ClockSettings, change: ((ClockSettings) -> ClockSettings) -> Unit) {
    val ios = LocalIos.current
    val now = rememberNow()
    LargeTitle(stringResource(R.string.clock))

    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ClockStyle.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { style ->
                    val chosen = style == clock.style
                    val name = stringResource(style.label())
                    Column(
                        Modifier
                            .weight(1f)
                            .iosPress(role = Role.RadioButton) { change { it.copy(style = style) } }
                            .semantics { selected = chosen },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(112.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(SAMPLE_WALLPAPER)
                                .border(
                                    if (chosen) 3.dp else 0.dp,
                                    if (chosen) ios.tint else Color.Transparent,
                                    RoundedCornerShape(18.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            ClockFace(
                                clock.copy(style = style, scale = 1f, showDate = false),
                                now,
                                previewScale = style.previewScale(),
                            )
                        }
                        Text(
                            name,
                            style = IosType.footnote,
                            color = if (chosen) ios.tint else ios.secondaryLabel,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }

    ScaleSection(clock.scale, CLOCK_SCALES) { value -> change { it.copy(scale = value) } }
    IosSection(header = stringResource(R.string.color)) {
        ColorRow(clock.color) { value -> change { it.copy(color = value) } }
    }
    IosSection {
        IosRow(
            stringResource(R.string.show_date),
            last = true,
            trailing = { IosSwitch(clock.showDate, { on -> change { it.copy(showDate = on) } }) },
        )
    }
}

@Composable
private fun IconSample(apps: List<App>, scale: Float) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SAMPLE_WALLPAPER),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        apps.take(5).forEach { AppIcon(it.key, 44.dp * scale.coerceIn(ICON_SCALE_RANGE)) }
    }
}

@Composable
private fun IconsPage(icons: IconSettings, change: ((IconSettings) -> IconSettings) -> Unit) {
    val cache = LocalIconCache.current
    val packs by produceState(emptyList<IconPack>()) { value = cache.packs.installed() }

    IosSection(header = stringResource(R.string.pack), footer = stringResource(R.string.pack_note)) {
        IosRow(stringResource(R.string.pack_none), last = packs.isEmpty(), trailing = { IosCheck(icons.pack == null) }) {
            change { it.copy(pack = null) }
        }
        packs.forEachIndexed { i, pack ->
            IosRow(pack.label, last = i == packs.lastIndex, trailing = { IosCheck(icons.pack == pack.packageName) }) {
                change { it.copy(pack = pack.packageName) }
            }
        }
    }

    IosSection(header = stringResource(R.string.color)) {
        Box(Modifier.padding(12.dp)) {
            IosSegmented(
                options = listOf(
                    stringResource(R.string.treatment_original),
                    stringResource(R.string.treatment_grayscale),
                    stringResource(R.string.treatment_themed),
                ),
                selected = icons.treatment.ordinal,
                onSelect = { i -> change { it.copy(treatment = IconTreatment.entries[i]) } },
            )
        }
        if (icons.treatment == IconTreatment.THEMED) {
            ColorRow(icons.color) { value -> change { it.copy(color = value) } }
        }
    }

    ScaleSection(icons.scale, ICON_SCALES) { value -> change { it.copy(scale = value) } }

    IosSection(header = stringResource(R.string.shape), footer = stringResource(R.string.shape_note)) {
        IconShape.entries.forEachIndexed { i, shape ->
            IosRow(
                stringResource(shape.label()),
                last = i == IconShape.entries.lastIndex,
                trailing = { IosCheck(icons.shape == shape) },
            ) { change { it.copy(shape = shape) } }
        }
    }
}

@Composable
private fun ScaleSection(value: Float, scales: List<Float>, onChange: (Float) -> Unit) {
    IosSection(header = stringResource(R.string.size)) {
        Box(Modifier.padding(12.dp)) {
            IosSegmented(
                options = listOf(
                    stringResource(R.string.size_small),
                    stringResource(R.string.size_normal),
                    stringResource(R.string.size_large),
                ),
                selected = scales.indices.minBy { kotlin.math.abs(scales[it] - value) },
                onSelect = { onChange(scales[it]) },
            )
        }
    }
}

@Composable
private fun ColorRow(value: Int, colors: List<Pair<Int, Int>> = COLORS, onChange: (Int) -> Unit) {
    val ios = LocalIos.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        colors.forEach { (color, label) ->
            val name = stringResource(label)
            val chosen = color == value
            Box(
                Modifier
                    .size(48.dp)
                    .border(if (chosen) 2.5.dp else 0.dp, if (chosen) ios.tint else Color.Transparent, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(resolveColor(color))
                    .border(1.dp, ios.separator, CircleShape)
                    .iosPress(role = Role.RadioButton) { onChange(color) }
                    .semantics {
                        contentDescription = name
                        selected = chosen
                    },
                contentAlignment = Alignment.Center,
            ) {
                // «Из обоев» отличается от просто голубого буквой, а не только цветом.
                if (color == COLOR_FROM_WALLPAPER) Text("A", style = IosType.headline, color = Color.Black)
            }
        }
    }
}

/** Чёрный на чёрном экране не виден, поэтому среди ярких цветов его нет. */
private val ACCENTS: List<Pair<Int, Int>>
    get() = listOf(DEFAULT_ACCENT to R.string.color_signal) + COLORS.dropLast(1)

private val COLORS: List<Pair<Int, Int>> = listOf(
    -1 to R.string.color_white,
    COLOR_FROM_WALLPAPER to R.string.color_wallpaper,
    0xFFFF6961.toInt() to R.string.color_red,
    0xFFFFB340.toInt() to R.string.color_orange,
    0xFFFFD426.toInt() to R.string.color_yellow,
    0xFF63E07B.toInt() to R.string.color_green,
    0xFF70D7FF.toInt() to R.string.color_cyan,
    0xFF6AA8FF.toInt() to R.string.color_blue,
    0xFFB9A2FF.toInt() to R.string.color_violet,
    0xFFFF8FB3.toInt() to R.string.color_pink,
    0xFF000000.toInt() to R.string.color_black,
)

private val CLOCK_SCALES = listOf(0.8f, 1f, 1.15f)
private val ICON_SCALES = listOf(0.85f, 1f, 1.15f)
val ICON_SCALE_RANGE = 0.7f..1.3f

private val SAMPLE_WALLPAPER = Brush.linearGradient(listOf(Color(0xFF31485C), Color(0xFF16202B)))

/** Образцы разной величины приводятся к одной карточке. */
private fun ClockStyle.previewScale(): Float = when (this) {
    ClockStyle.STACKED -> 0.34f
    ClockStyle.COMPACT -> 0.8f
    ClockStyle.WORDS -> 0.42f
    ClockStyle.ANALOG, ClockStyle.ANALOG_NUMBERS -> 0.5f
    else -> 0.52f
}

@StringRes
private fun ClockStyle.label(): Int = when (this) {
    ClockStyle.THIN -> R.string.clock_thin
    ClockStyle.BOLD -> R.string.clock_bold
    ClockStyle.COMPACT -> R.string.clock_compact
    ClockStyle.STACKED -> R.string.clock_stacked
    ClockStyle.OUTLINE -> R.string.clock_outline
    ClockStyle.WORDS -> R.string.clock_words
    ClockStyle.DAY -> R.string.clock_day
    ClockStyle.FLIP -> R.string.clock_flip
    ClockStyle.DIGITAL -> R.string.clock_digital
    ClockStyle.DOTS -> R.string.clock_dots
    ClockStyle.ANALOG -> R.string.clock_analog
    ClockStyle.ANALOG_NUMBERS -> R.string.clock_analog_numbers
}

@StringRes
private fun IconShape.label(): Int = when (this) {
    IconShape.SYSTEM -> R.string.shape_system
    IconShape.CIRCLE -> R.string.shape_circle
    IconShape.SQUIRCLE -> R.string.shape_squircle
    IconShape.ROUNDED -> R.string.shape_rounded
    IconShape.SQUARE -> R.string.shape_square
    IconShape.TEARDROP -> R.string.shape_teardrop
    IconShape.NONE -> R.string.shape_none
}
