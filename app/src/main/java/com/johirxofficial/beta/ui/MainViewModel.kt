package com.johirxofficial.beta.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.johirxofficial.beta.BuildConfig
import com.johirxofficial.beta.data.AppUpdate
import com.johirxofficial.beta.data.Category
import com.johirxofficial.beta.data.Channel
import com.johirxofficial.beta.data.Repository
import com.johirxofficial.beta.data.Settings
import com.johirxofficial.beta.data.UpdateManager
import com.johirxofficial.beta.data.UserDataStore
import com.johirxofficial.beta.data.compareVersions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val favorites: List<Channel> = emptyList(),
    val recent: List<Channel> = emptyList(),
    val supportTelegram: String = BuildConfig.TELEGRAM_USERNAME,
    val autoPlay: Boolean = true,
    val showLogos: Boolean = true,
    val theme: String = Settings.THEME_SYSTEM,
    val gridColumns: Int = 0,
    val homeLayout: String = Settings.LAYOUT_GRID,
    val channelLayout: String = Settings.LAYOUT_LIST,
    val channelGridColumns: Int = 2,
    val message: String? = null,
    val notices: List<String> = emptyList(),
    val update: AppUpdate? = null,
)

data class ChannelsUiState(
    val category: Category? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val channels: List<Channel> = emptyList(),
    val query: String = "",
    val group: String? = null,
)

data class UpdateUiState(
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val file: File? = null,
    val error: String? = null,
    val message: String? = null,
)

class MainViewModel(
    private val repository: Repository,
    private val settings: Settings,
    private val userData: UserDataStore,
    private val updateManager: UpdateManager,
) : ViewModel() {

    var home by mutableStateOf(
        HomeUiState(
            autoPlay = settings.autoPlay,
            showLogos = settings.showLogos,
            theme = settings.theme,
            gridColumns = settings.gridColumns,
            homeLayout = settings.homeLayout,
            channelLayout = settings.channelLayout,
            channelGridColumns = settings.channelGridColumns,
            favorites = userData.favorites(),
            recent = userData.recent(),
            supportTelegram = BuildConfig.TELEGRAM_USERNAME,
        ),
    )
        private set

    var channels by mutableStateOf(ChannelsUiState())
        private set

    var currentChannel by mutableStateOf<Channel?>(null)
        private set

    var updateState by mutableStateOf(UpdateUiState())
        private set

    private var releaseCheckJob: Job? = null

    val updateAvailable: Boolean
        get() {
            val update = home.update ?: return false
            if (update.versionCode?.let { it > BuildConfig.VERSION_CODE } == true) return true
            return update.isNewerThanVersion(BuildConfig.VERSION_NAME)
        }

    init {
        loadCategories()
        checkForReleaseUpdate()
    }

    fun refresh() {
        loadCategories()
        checkForReleaseUpdate()
    }

    fun openCategory(category: Category) {
        channels = ChannelsUiState(category = category, loading = true)
        loadChannels(category)
    }

    fun retryChannels() {
        val category = channels.category ?: return
        channels = channels.copy(loading = true, error = null)
        loadChannels(category)
    }

    fun setQuery(query: String) {
        channels = channels.copy(query = query)
    }

    fun setGroup(group: String?) {
        channels = channels.copy(group = group)
    }

    fun play(channel: Channel) {
        currentChannel = channel
        home = home.copy(recent = userData.addRecent(channel))
    }

    /** Play from Home so the player queue is the channel, favorites and history. */
    fun playFromHome(channel: Channel) {
        channels = ChannelsUiState()
        play(channel)
    }

    fun toggleFavorite(channel: Channel) {
        val favorites = userData.toggleFavorite(channel)
        val added = favorites.any { it.url == channel.url }
        home = home.copy(
            favorites = favorites,
            message = if (added) "${channel.name} added to favorites" else "${channel.name} removed from favorites",
        )
    }

    fun setAutoPlay(enabled: Boolean) {
        settings.autoPlay = enabled
        home = home.copy(autoPlay = enabled)
    }

    fun setShowLogos(enabled: Boolean) {
        settings.showLogos = enabled
        home = home.copy(showLogos = enabled)
    }

    fun setTheme(theme: String) {
        settings.theme = theme
        home = home.copy(theme = settings.theme)
    }

    fun setGridColumns(columns: Int) {
        settings.gridColumns = columns
        home = home.copy(gridColumns = settings.gridColumns)
    }

    fun setHomeLayout(layout: String) {
        settings.homeLayout = layout
        home = home.copy(homeLayout = settings.homeLayout)
    }

    fun setChannelLayout(layout: String) {
        settings.channelLayout = layout
        home = home.copy(channelLayout = settings.channelLayout)
    }

    fun setChannelGridColumns(columns: Int) {
        settings.channelGridColumns = columns
        home = home.copy(channelGridColumns = settings.channelGridColumns)
    }

    fun clearHistory() {
        home = home.copy(recent = userData.clearHistory(), message = "Watch history cleared")
    }

    fun consumeMessage() {
        if (home.message != null) home = home.copy(message = null)
    }

    fun downloadUpdate() {
        val update = home.update ?: return
        val apkUrl = update.apkUrl ?: run {
            updateState = UpdateUiState(error = "No download link is available yet.")
            return
        }
        if (updateState.downloading) return

        updateState = UpdateUiState(downloading = true)
        viewModelScope.launch {
            try {
                val file = updateManager.download(apkUrl) { progress ->
                    updateState = updateState.copy(progress = progress)
                }
                updateState = UpdateUiState(file = file, progress = 1f)
                updateManager.install(file, apkUrl)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                updateState = UpdateUiState(error = throwable.readableMessage())
            }
        }
    }

    fun installUpdate() {
        val file = updateState.file ?: return
        val started = updateManager.install(file, home.update?.apkUrl)
        updateState = updateState.copy(
            message = if (started) null else "Could not open the installer — download the APK in a browser.",
        )
    }

    fun openUpdateLink() {
        val url = home.update?.releaseUrl
            ?: home.update?.apkUrl
            ?: "${BuildConfig.PROJECT_URL}/releases/latest"
        updateManager.openInBrowser(url)
    }

    fun consumeUpdateMessage() {
        if (updateState.message != null || updateState.error != null) {
            updateState = updateState.copy(message = null, error = null)
        }
    }

    private fun loadCategories() {
        viewModelScope.launch {
            home = if (home.categories.isEmpty()) {
                home.copy(loading = true, refreshing = false, error = null)
            } else {
                home.copy(loading = false, refreshing = true, error = null)
            }

            try {
                val catalog = repository.catalog(settings.apiUrl)
                home = home.copy(
                    loading = false,
                    refreshing = false,
                    error = null,
                    categories = catalog.categories,
                    notices = catalog.notices,
                    update = preferredUpdate(home.update, catalog.update),
                    supportTelegram = catalog.supportTelegram
                        ?.takeIf { it.isNotBlank() }
                        ?: BuildConfig.TELEGRAM_USERNAME,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                val message = throwable.readableMessage()
                home = home.copy(
                    loading = false,
                    refreshing = false,
                    error = message,
                    message = if (home.categories.isEmpty()) null else message,
                )
            }
        }
    }

    private fun checkForReleaseUpdate() {
        releaseCheckJob?.cancel()
        releaseCheckJob = viewModelScope.launch {
            val release = runCatching { repository.latestRelease() }.getOrNull() ?: return@launch
            home = home.copy(update = preferredUpdate(home.update, release))
        }
    }

    private fun preferredUpdate(current: AppUpdate?, candidate: AppUpdate?): AppUpdate? {
        if (candidate == null) return current
        if (current == null) return candidate
        if (candidate.versionCode != null && current.versionCode == null) {
            return if (candidate.isNewerThanVersion(current.latestVersion.orEmpty())) candidate else current
        }
        val currentVersion = current.latestVersion.orEmpty()
        val candidateVersion = candidate.latestVersion.orEmpty()
        return if (compareVersions(candidateVersion, currentVersion) > 0) candidate else current
    }

    private fun loadChannels(category: Category) {
        viewModelScope.launch {
            try {
                val loaded = repository.channels(category)
                this@MainViewModel.channels = this@MainViewModel.channels.copy(
                    loading = false,
                    error = null,
                    channels = loaded,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                this@MainViewModel.channels = this@MainViewModel.channels.copy(
                    loading = false,
                    error = throwable.readableMessage(),
                )
            }
        }
    }

    class Factory(
        private val repository: Repository,
        private val settings: Settings,
        private val userData: UserDataStore,
        private val updateManager: UpdateManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(repository, settings, userData, updateManager) as T
    }
}

private fun Throwable.readableMessage(): String = when (this) {
    is UnknownHostException -> "The data service could not be reached. Check your internet connection."
    is SocketTimeoutException -> "The data service took too long to respond. Please try again."
    is IOException -> "The service could not be reached. Check your internet connection."
    else -> "Something went wrong while loading the data service."
}
