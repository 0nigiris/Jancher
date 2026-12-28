package io.jancher.launcher.home

import androidx.compose.runtime.staticCompositionLocalOf
import io.jancher.launcher.platform.AppLauncher
import io.jancher.launcher.platform.IconCache
import io.jancher.launcher.platform.ShortcutSource
import io.jancher.launcher.platform.Widgets

/**
 * Кеш иконок и запуск приложений нужны почти в каждом элементе списка.
 * Прокидывать их параметрами через десяток composable-функций — шум,
 * который ничего не даёт: реализация в приложении ровно одна.
 */
val LocalIconCache = staticCompositionLocalOf<IconCache> {
    error("IconCache не предоставлен")
}

val LocalAppLauncher = staticCompositionLocalOf<AppLauncher> {
    error("AppLauncher не предоставлен")
}

val LocalShortcutSource = staticCompositionLocalOf<ShortcutSource> {
    error("ShortcutSource не предоставлен")
}

val LocalWidgets = staticCompositionLocalOf<Widgets> {
    error("Widgets не предоставлен")
}

/** Размер иконок из настроек. Действует на главном экране и в поиске, но не в самих настройках. */
val LocalIconScale = staticCompositionLocalOf { 1f }
