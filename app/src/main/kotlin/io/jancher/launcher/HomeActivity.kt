package io.jancher.launcher

import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.Intent as AndroidIntent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.jancher.launcher.designsystem.JancherTheme
import io.jancher.launcher.home.HomeScreen
import io.jancher.launcher.home.HomeViewModel
import io.jancher.launcher.data.Settings as LauncherSettings
import io.jancher.launcher.home.ICON_SCALE_RANGE
import io.jancher.launcher.home.LocalAppLauncher
import io.jancher.launcher.home.LocalIconScale
import io.jancher.launcher.home.R as HomeR
import io.jancher.launcher.home.SettingsActions
import io.jancher.launcher.home.SettingsPage
import io.jancher.launcher.home.LocalIconCache
import io.jancher.launcher.home.LocalShortcutSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

class HomeActivity : ComponentActivity() {

    private val container: AppContainer by lazy { (application as JancherApp).container }

    private var viewModelRef: HomeViewModel? = null

    private val exportFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) exportTo(uri) }

    // Файловые менеджеры часто не знают тип .json, поэтому выбор не ограничен:
    // содержимое всё равно проверяется при чтении.
    private val importFile = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) importFrom(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Первый запуск создаёт группы по алфавиту локали. Делается вне
        // критического пути отрисовки: экран умеет показывать пустое состояние.
        lifecycleScope.launch { container.repository.initialiseIfEmpty() }

        setContent {
            val viewModel: HomeViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { HomeViewModel(container.repository, container.updates) }
                },
            )
            viewModelRef = viewModel
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val searchState by viewModel.searchState.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val menuState by viewModel.menuState.collectAsStateWithLifecycle()

            JancherTheme(trueBlack = state.settings.trueBlack) {
                CompositionLocalProvider(
                    LocalIconCache provides container.iconCache,
                    LocalAppLauncher provides container.appLauncher,
                    LocalShortcutSource provides container.shortcutSource,
                    LocalIconScale provides state.settings.icons.scale.coerceIn(ICON_SCALE_RANGE),
                ) {
                    HomeScreen(
                        state = state,
                        searchState = searchState,
                        onToggleGroup = viewModel::toggleGroup,
                        onExpandGroup = viewModel::expandGroup,
                        onLongClickApp = { viewModel.openMenu(it.key) },
                        onOpenSearch = viewModel::openSearch,
                        onQueryChange = viewModel::onQueryChange,
                        onCloseSearch = viewModel::closeSearch,
                        menuState = menuState,
                        onCloseMenu = viewModel::closeMenu,
                        onToggleFavorite = {
                            menuState.app?.let { viewModel.toggleFavorite(it.key) }
                        },
                        onOpenAppInfo = {
                            menuState.app?.let { container.appLauncher.openAppInfo(it.key, null) }
                        },
                        updateState = updateState,
                        onDownloadUpdate = viewModel::downloadUpdate,
                        onInstallUpdate = viewModel::installUpdate,
                        onDismissUpdate = viewModel::dismissUpdate,
                        settingsActions = remember(viewModel) { settingsActions(viewModel) },
                        isDefaultHome = isDefaultHome(),
                        versionName = BuildConfig.VERSION_NAME,
                        updatesSupported = container.updates.supported,
                        editorActions = viewModel.editorActions,
                        onSetMembership = viewModel::setMembership,
                        onRenameApp = viewModel::renameApp,
                        onSetIcon = viewModel::setIcon,
                    )
                }
            }
        }
    }

    private fun settingsActions(viewModel: HomeViewModel) = object : SettingsActions {
        override fun open(page: SettingsPage) = viewModel.openSettings(page)
        override fun close() = viewModel.openSettings(null)
        override fun change(transform: (LauncherSettings) -> LauncherSettings) = viewModel.changeSettings(transform)
        override fun requestDefaultHome() = this@HomeActivity.requestDefaultHome()
        override fun checkUpdates() = container.checkUpdatesNow()
        override fun openGroups() = viewModel.openGroupEditor()
        override fun exportConfig() {
            runCatching { exportFile.launch("jancher-settings.json") }.onFailure { toast(HomeR.string.export_failed) }
        }
        override fun importConfig() {
            runCatching { importFile.launch(arrayOf("*/*")) }.onFailure { toast(HomeR.string.import_failed) }
        }
    }

    private fun exportTo(uri: Uri) {
        lifecycleScope.launch {
            val ok = runCatching {
                val text = container.repository.exportConfig()
                withContext(Dispatchers.IO) {
                    // «wt» обрезает прежнее содержимое: иначе от длинного файла остался бы хвост.
                    checkNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(text.encodeToByteArray()) }
                }
            }.isSuccess
            toast(if (ok) HomeR.string.export_done else HomeR.string.export_failed)
        }
    }

    private fun importFrom(uri: Uri) {
        lifecycleScope.launch {
            val ok = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    checkNotNull(contentResolver.openInputStream(uri)).use { it.readAtMost(MAX_IMPORT_BYTES + 1) }
                }
                bytes.size <= MAX_IMPORT_BYTES && container.repository.importConfig(bytes.decodeToString())
            }.getOrDefault(false)
            toast(if (ok) HomeR.string.import_done else HomeR.string.import_failed)
        }
    }

    /** `InputStream.readNBytes` появился только в Android 13. */
    private fun InputStream.readAtMost(limit: Int): ByteArray {
        val buffer = ByteArray(limit)
        var size = 0
        while (size < limit) {
            val read = read(buffer, size, limit - size)
            if (read < 0) break
            size += read
        }
        return buffer.copyOf(size)
    }

    private fun toast(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /**
     * Активность помечена singleTask, поэтому повторное нажатие Home приходит
     * сюда, а не создаёт новый экземпляр. Пользователь ждёт, что экран
     * вернётся в исходное состояние — это главное назначение кнопки Home.
     */
    override fun onNewIntent(intent: AndroidIntent) {
        super.onNewIntent(intent)
        viewModelRef?.resetToHome()
    }

    /**
     * ROLE_HOME даёт системный диалог вместо блуждания по настройкам,
     * но роль доступна не на всех прошивках — отсюда запасной путь.
     */
    fun requestDefaultHome() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager != null &&
            roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
            !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        ) {
            startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }

    fun isDefaultHome(): Boolean {
        val resolved = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        return resolved?.activityInfo?.packageName == packageName
    }

    private companion object {
        const val MAX_IMPORT_BYTES = 4 * 1024 * 1024
    }
}
