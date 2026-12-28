package io.jancher.launcher

import android.content.Context
import android.util.TypedValue
import io.jancher.launcher.data.ConfigStore
import io.jancher.launcher.data.LauncherRepository
import io.jancher.launcher.platform.AppLauncher
import io.jancher.launcher.platform.IconCache
import io.jancher.launcher.platform.IconLook
import io.jancher.launcher.platform.InstalledAppsSource
import io.jancher.launcher.platform.ShortcutSource
import io.jancher.launcher.platform.Widgets
import io.jancher.launcher.data.activeIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Ручная сборка зависимостей.
 *
 * Hilt здесь не окупается: граф маленький, реализация у каждого сервиса одна,
 * а кодогенерация стоит времени сборки и заметного куска времени старта —
 * ровно того ресурса, который у лаунчера в дефиците.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val iconCache = IconCache(appContext, iconSizePx = dp(ICON_SIZE_DP))

    val widgets = Widgets(appContext)

    val appLauncher = AppLauncher(appContext)

    val shortcutSource = ShortcutSource(appContext)

    private val configStore = ConfigStore(appContext, scope)

    /**
     * Реализация зависит от варианта сборки: в play-сборке это заглушка,
     * и модуль обновлений в APK не попадает.
     */
    val updates = createUpdateGateway(
        context = appContext,
        scope = scope,
        versionCode = BuildConfig.VERSION_CODE,
    )

    val repository = LauncherRepository(
        source = InstalledAppsSource(appContext),
        store = configStore,
    )

    init {
        scope.launch {
            repository.state.map { state ->
                val icons = state.settings.activeIcons
                IconLook(icons.pack, icons.shape, icons.treatment, icons.color, state.customIcons)
            }.distinctUntilChanged().collect(iconCache::configure)
        }
        appLauncher.onLaunched = { key -> scope.launch { repository.recordLaunch(key) } }
    }

    /**
     * Принудительная проверка из настроек: интервал здесь не применяется,
     * иначе кнопка выглядела бы сломанной.
     */
    fun checkUpdatesNow() {
        scope.launch { updates.checkNow() }
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            appContext.resources.displayMetrics,
        ).toInt()

    private companion object {
        // Иконки растеризуются с запасом: самая крупная на экране — 56dp
        // в сетке, и её ещё можно увеличить в настройках.
        const val ICON_SIZE_DP = 64f
    }
}
