package io.jancher.launcher.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.jancher.launcher.data.AppMatcher
import io.jancher.launcher.data.ComposedGroup
import io.jancher.launcher.data.Settings
import io.jancher.launcher.data.WidgetConfig
import io.jancher.launcher.data.LauncherRepository
import io.jancher.launcher.data.RuleConfig
import io.jancher.launcher.model.GroupLayout
import io.jancher.launcher.model.GroupSort
import io.jancher.launcher.model.App
import io.jancher.launcher.model.ComponentKey
import io.jancher.launcher.model.CustomIcon
import io.jancher.launcher.model.GroupRole
import io.jancher.launcher.model.UpdateGateway
import io.jancher.launcher.model.UpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val favorites: List<App> = emptyList(),
    val groups: List<ComposedGroup> = emptyList(),
    val expandedGroupId: Long? = null,
    val loaded: Boolean = false,
    val settings: Settings = Settings(),
    val settingsPage: SettingsPage? = null,
    val customIcons: Map<String, String> = emptyMap(),
    val widgets: List<WidgetConfig> = emptyList(),
    /** null — редактор закрыт; [EDITOR_LIST] — список групп; иначе id открытой группы. */
    val editor: Long? = null,
    val allGroups: List<ComposedGroup> = emptyList(),
    val allApps: List<App> = emptyList(),
)

const val EDITOR_LIST = -1L

data class MenuUiState(
    val app: App? = null,
    val isFavorite: Boolean = false,
    val groups: List<ComposedGroup> = emptyList(),
)

data class SearchUiState(
    val active: Boolean = false,
    val query: String = "",
    val results: List<App> = emptyList(),
)

class HomeViewModel(
    private val repository: LauncherRepository,
    private val updates: UpdateGateway,
) : ViewModel() {

    val updateState: StateFlow<UpdateState> = updates.state

    init {
        // Проверка при каждом открытии лаунчера, но сам шлюз соблюдает
        // интервал: лишних запросов не будет.
        viewModelScope.launch { updates.checkIfDue() }
    }

    fun downloadUpdate() {
        viewModelScope.launch { updates.download() }
    }

    fun installUpdate() = updates.install()

    fun dismissUpdate() = updates.dismiss()

    private val expandedGroupId = MutableStateFlow<Long?>(null)
    private val searchQuery = MutableStateFlow<String?>(null)
    private val menuFor = MutableStateFlow<ComponentKey?>(null)
    private val settingsPage = MutableStateFlow<SettingsPage?>(null)
    private val editor = MutableStateFlow<Long?>(null)

    val editorActions = object : GroupEditorActions {
        private fun io(block: suspend LauncherRepository.() -> Unit) {
            viewModelScope.launch { repository.block() }
        }
        override fun close() {
            editor.value = null
            settingsPage.value = SettingsPage.MAIN
        }
        override fun open(groupId: Long?) { editor.value = groupId ?: EDITOR_LIST }
        override fun create(title: String) = io { editor.value = createGroup(title) }
        override fun move(groupId: Long, delta: Int) = io { moveGroup(groupId, delta) }
        override fun delete(groupId: Long) = io {
            deleteGroup(groupId)
            editor.value = EDITOR_LIST
        }
        override fun rename(groupId: Long, title: String) = io { updateGroup(groupId) { it.copy(title = title) } }
        override fun setRule(groupId: Long, rule: RuleConfig?) = io { updateGroup(groupId) { it.copy(rule = rule) } }
        override fun setLayout(groupId: Long, layout: GroupLayout) = io { updateGroup(groupId) { it.copy(layout = layout) } }
        override fun setSort(groupId: Long, sort: GroupSort) = io { updateGroup(groupId) { it.copy(sort = sort) } }
        override fun setHidden(groupId: Long, hidden: Boolean) = io { updateGroup(groupId) { it.copy(hidden = hidden) } }
        override fun setMember(groupId: Long, key: ComponentKey, include: Boolean) =
            io { setMembership(groupId, key, include) }
        override fun moveApp(groupId: Long, order: List<ComponentKey>, key: ComponentKey, delta: Int) =
            io { moveApp(groupId, order, key, delta) }
    }

    fun openGroupEditor() {
        settingsPage.value = null
        editor.value = EDITOR_LIST
    }

    fun setMembership(groupId: Long, key: ComponentKey, include: Boolean) {
        viewModelScope.launch { repository.setMembership(groupId, key, include) }
    }

    fun renameApp(key: ComponentKey, label: String?) {
        viewModelScope.launch { repository.renameApp(key, label) }
    }

    val uiState: StateFlow<HomeUiState> =
        combine(repository.state, expandedGroupId, settingsPage, editor) { state, expanded, settings, editorRoute ->
            val favorites = state.groups
                .firstOrNull { it.group.role == GroupRole.FAVORITES }
                ?.apps
                .orEmpty()

            HomeUiState(
                favorites = favorites,
                // Избранное показывается отдельной зоной сверху, поэтому
                // в общем списке групп его дублировать не нужно.
                groups = state.groups.filter {
                    it.group.role != GroupRole.FAVORITES && !it.group.hidden
                },
                expandedGroupId = expanded,
                loaded = true,
                settings = state.settings,
                settingsPage = settings,
                customIcons = state.customIcons,
                widgets = state.widgets,
                editor = editorRoute,
                allGroups = state.groups,
                allApps = state.allApps,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState(),
        )

    /**
     * Поиск живёт отдельным потоком состояния, а не полем в [HomeUiState]:
     * набор текста не должен перерисовывать список групп под оверлеем.
     */
    val searchState: StateFlow<SearchUiState> =
        combine(repository.state, searchQuery) { state, query ->
            SearchUiState(
                active = query != null,
                query = query.orEmpty(),
                results = if (query.isNullOrBlank()) {
                    emptyList()
                } else {
                    AppMatcher.search(state.allApps, query)
                },
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SearchUiState(),
        )

    val menuState: StateFlow<MenuUiState> =
        combine(repository.state, menuFor) { state, key ->
            if (key == null) {
                MenuUiState()
            } else {
                MenuUiState(
                    app = state.allApps.firstOrNull { it.key == key },
                    isFavorite = state.groups
                        .firstOrNull { it.group.role == GroupRole.FAVORITES }
                        ?.apps
                        ?.any { it.key == key } == true,
                    groups = state.groups.filter { it.group.role != GroupRole.FAVORITES },
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = MenuUiState(),
        )

    fun openSettings(page: SettingsPage?) {
        settingsPage.value = page
    }

    fun changeSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch { repository.updateSettings(transform) }
    }

    fun changeWidgets(transform: (List<WidgetConfig>) -> List<WidgetConfig>) {
        viewModelScope.launch { repository.updateWidgets(transform) }
    }

    fun setIcon(key: ComponentKey, icon: CustomIcon?) {
        viewModelScope.launch { repository.setCustomIcon(key, icon?.asString()) }
    }

    fun openMenu(key: ComponentKey) {
        menuFor.value = key
    }

    fun closeMenu() {
        menuFor.value = null
    }

    fun openSearch() {
        searchQuery.value = ""
    }

    fun closeSearch() {
        searchQuery.value = null
    }

    fun onQueryChange(query: String) {
        searchQuery.value = query
    }

    /**
     * Аккордеон эксклюзивный: раскрытая группа ровно одна. Иначе список
     * растёт бесконтрольно, и попасть в нужную группу с рельса становится
     * невозможно — позиции уезжают под пальцем.
     */
    fun toggleGroup(groupId: Long) {
        expandedGroupId.value = if (expandedGroupId.value == groupId) null else groupId
    }

    fun expandGroup(groupId: Long?) {
        expandedGroupId.value = groupId
    }

    /** Возврат в исходное состояние: поиск закрыт, все группы схлопнуты. */
    fun resetToHome() {
        searchQuery.value = null
        expandedGroupId.value = null
        menuFor.value = null
        settingsPage.value = null
        editor.value = null
    }

    fun toggleFavorite(key: ComponentKey) {
        viewModelScope.launch { repository.toggleFavorite(key) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
