package com.lagradost.cloudstream4.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.utils.Coroutines.ioSafe
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.state.ActionHandler
import com.lagradost.cloudstream4.state.DefaultStateContainer
import com.lagradost.cloudstream4.state.SingleActiveQuery
import com.lagradost.cloudstream4.state.StateContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class GithubState(
    val dialog: GithubDialog? = null,
)

@Immutable
sealed class GithubUpdateDialogState {
    data class Error(val error: Throwable) : GithubUpdateDialogState()
    data class DownloadProgress(val progress: Long, val total: Long?) : GithubUpdateDialogState()
    object Loading : GithubUpdateDialogState()
    object NoUpdateFound : GithubUpdateDialogState()
    data class UpdateFound(
        val file: GithubFile,
        val newSha: String?,
        val oldSha: String?,
    ) : GithubUpdateDialogState()
}

@Immutable
data class GithubDialog(
    val isPrerelease: Boolean,
    val isFromUser: Boolean,
    val state: GithubUpdateDialogState,
    /** AwiFlix: true once a newer version is found; the dialog then blocks the app until updated. */
    val forceUpdate: Boolean = false,
)

/** GitHub file update package */
@Immutable
data class GithubFile(
    /** File digest, sha:xxx */
    val digest: String?,
    /** File url for download */
    val downloadUrl: String,
    /** Filename without the extension */
    val displayName: String,
    /** Changelog, aka the commit message */
    val changeLog: String,
    /** Name of the tag, aka unique release name like vX.X.X or pre-release */
    val tagName: String,
    /** Unique node id */
    val nodeId: String,
)

@Immutable
sealed class GithubAction {
    object AutoSearchForUpdate : GithubAction()
    object SearchForUpdate : GithubAction()
    object Dismiss : GithubAction()
    /** AwiFlix: cancel the download but return to the blocking update dialog. */
    object CancelDownload : GithubAction()
    data class SkipThisUpdate(val file: GithubFile) : GithubAction()
    data class Update(val file: GithubFile) : GithubAction()
    data class SkipUpdate(val file: GithubFile) : GithubAction()
}

interface AppUpdater {
    @Throws
    suspend fun update(
        settings: AppSettings,
        url: String,
        digest: DigestPair?,
        downloadProgress: (Long, Long?) -> Unit,
    )
}

interface GithubRepository {
    @Throws
    suspend fun getRelease(
        userName: String,
        repository: String,
        prerelease: Boolean,
        prereleaseTag: String,
        contentType: String,
    ): GithubFile

    @Throws
    suspend fun getSha(
        userName: String,
        repository: String,
        tag: String,
    ): String
}

/** The digest pair to verify that a file is correctly downloaded */
data class DigestPair(
    val algorithm: String,
    val digest: ByteArray,
) {
    companion object {
        // "sha256:XXXX" or "sha256-XXXX" -> "sha256", bytearray(XXXX)
        fun parse(digestPair: String?): DigestPair? {
            if (digestPair == null) return null

            var split = digestPair.split(":", limit = 2)
            if (split.size != 2) {
                split = digestPair.split("-", limit = 2)
            }
            if (split.size != 2) {
                return null
            }

            val digestAlgorithm = split.getOrNull(0) ?: return null
            val digestByteArray = safe { split.getOrNull(1)?.hexToByteArray() } ?: return null

            return DigestPair(digestAlgorithm, digestByteArray)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        val other = other as? DigestPair ?: return false

        if (algorithm != other.algorithm) return false
        if (!digest.contentEquals(other.digest)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = algorithm.hashCode()
        result = 31 * result + digest.contentHashCode()
        return result
    }
}

/**
 * Cross-platform downloader for updates served by GitHub.
 *
 * To allow this Cross-platform behavior work we split up the UI from the Viewmodel,
 * and the Viewmodel from the installer.
 * ```
 * UI:          Renders the current viewmodel state
 * Viewmodel:   Searches for updates on GitHub
 * AppUpdater:  Installs the update from the raw GitHub url
 *
 * UI -(onAction)-> Viewmodel -(invokes)-> AppUpdater
 *   <---(state)---/        <--(callback)--/
 * ```
 * */
class GithubViewModel(
    val remoteUserName: String,
    val remoteRepository: String,
    val remotePrereleaseTag: String,
    val remoteContentType: String,
    val versionName: String,
    val isPrerelease: Boolean,
    val isDebug: Boolean,
    val buildSha: String,
    val settings: AppSettings,
    val updater: AppUpdater,
    val repository: GithubRepository,
) : ViewModel(), StateContainer<GithubState> by DefaultStateContainer(GithubState()),
    ActionHandler<GithubAction> {
    private val updateDispatcher = SingleActiveQuery(Dispatchers.IO)

    /** AwiFlix: last update found, used to restore the blocking dialog. */
    private var lastUpdateFile: GithubFile? = null

    override fun onAction(action: GithubAction) {
        when (action) {
            GithubAction.SearchForUpdate -> {
                ioSafe {
                    searchForUpdate(prerelease = isPrerelease, fromUser = true)
                }
            }

            GithubAction.Dismiss -> {
                viewModelScope.launch {
                    updateDispatcher.cancel()
                    updateState { copy(dialog = null) }
                }
            }

            is GithubAction.SkipThisUpdate -> {
                settings.updates.skipUpdate.set(action.file.nodeId)
            }

            GithubAction.AutoSearchForUpdate -> {
                // AwiFlix: update check is mandatory (force update), it cannot be disabled in settings.
                if (!isDebug) {
                    ioSafe {
                        searchForUpdate(prerelease = isPrerelease, fromUser = false)
                    }
                }
            }

            GithubAction.CancelDownload -> {
                viewModelScope.launch {
                    updateDispatcher.cancel()
                    val file = lastUpdateFile
                    updateState {
                        copy(
                            dialog = if (file != null) {
                                GithubDialog(
                                    isPrerelease = isPrerelease,
                                    isFromUser = false,
                                    state = GithubUpdateDialogState.UpdateFound(
                                        file = file,
                                        newSha = null,
                                        oldSha = null
                                    ),
                                    forceUpdate = true
                                )
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            is GithubAction.SkipUpdate -> {
                settings.updates.skipUpdate.set(action.file.nodeId)
            }

            is GithubAction.Update -> {
                lastUpdateFile = action.file
                ioSafe {
                    installUpdate(action.file)
                }
            }
        }
    }

    /** Cancel the old update, and catch possible errors from the block and show as a new state */
    private suspend fun dispatchUpdate(block: /* @Throws */ suspend () -> Unit) {
        updateDispatcher.launch {
            try {
                block()
            } catch (t: Throwable) {
                // If it was canceled ignore it as we probably launched another update check
                if (!isActive) {
                    return@launch
                }
                // Otherwise we display the error
                updateState {
                    copy(dialog = dialog?.copy(state = GithubUpdateDialogState.Error(t)))
                }
            }
        }
    }

    private suspend fun installUpdate(file: GithubFile) = dispatchUpdate {
        updater.update(
            settings = settings,
            url = file.downloadUrl,
            digest = DigestPair.parse(file.digest),
        ) { progress, total ->
            updateState {
                copy(
                    dialog = dialog?.copy(
                        state = GithubUpdateDialogState.DownloadProgress(
                            progress = progress,
                            total = total
                        )
                    )
                )
            }
        }
        // AwiFlix: force update. If the installer was cancelled the old version
        // must stay blocked, so restore the update dialog instead of dismissing.
        // (If the install succeeded this process is replaced anyway.)
        updateState {
            copy(
                dialog = GithubDialog(
                    isPrerelease = isPrerelease,
                    isFromUser = false,
                    state = GithubUpdateDialogState.UpdateFound(
                        file = file,
                        newSha = null,
                        oldSha = null
                    ),
                    forceUpdate = true
                )
            )
        }
    }

    private fun parseVersionParts(value: String): List<Int>? {
        val match = Regex("""(\d+)\.(\d+)(?:\.(\d+))?""").find(value) ?: return null
        return listOf(
            match.groupValues[1].toInt(),
            match.groupValues[2].toInt(),
            match.groupValues[3].toIntOrNull() ?: 0,
        )
    }

    private fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val remote = parseVersionParts(remoteTag) ?: return false
        val local = parseVersionParts(localVersion) ?: return false
        for (i in remote.indices) {
            if (remote[i] != local[i]) return remote[i] > local[i]
        }
        return false
    }

    private suspend fun searchForUpdate(
        prerelease: Boolean,
        fromUser: Boolean,
    ) = dispatchUpdate {
        val baseDialog = GithubDialog(
            isPrerelease = prerelease,
            isFromUser = fromUser,
            state = GithubUpdateDialogState.Loading,
            // AwiFlix: keep blocking while retrying after a failed forced update.
            forceUpdate = state.value.dialog?.forceUpdate == true
        )

        updateState {
            copy(dialog = baseDialog)
        }

        // If on pre-release check if the sha matches, as we do not look at the version
        var oldSha: String? = null
        var newSha: String? = null
        if (prerelease) {
            val sha = repository.getSha(
                tag = remotePrereleaseTag,
                userName = remoteUserName,
                repository = remoteRepository,
            )
            oldSha = buildSha.take(7)
            newSha = sha.take(7)

            // Only match the first 7 chars, as that is what is saved
            if (oldSha == newSha) {
                updateState {
                    copy(dialog = baseDialog.copy(state = GithubUpdateDialogState.NoUpdateFound))
                }
                return@dispatchUpdate
            }
        }

        val release = repository.getRelease(
            prerelease = prerelease,
            userName = remoteUserName,
            repository = remoteRepository,
            prereleaseTag = remotePrereleaseTag,
            contentType = remoteContentType
        )

        // AwiFlix: bandingkan versi numerik tag rilis vs versi terpasang.
        // Hanya tawarkan update kalau versi di GitHub memang lebih baru,
        // supaya tidak muncul prompt update palsu/downgrade.
        if (!prerelease && !isNewerVersion(release.tagName, versionName)) {
            updateState {
                copy(dialog = baseDialog.copy(state = GithubUpdateDialogState.NoUpdateFound))
            }
            return@dispatchUpdate
        }

        // AwiFlix: force update, there is no "skip this update" anymore.
        lastUpdateFile = release
        updateState {
            copy(
                dialog = baseDialog.copy(
                    state = GithubUpdateDialogState.UpdateFound(
                        file = release,
                        newSha = newSha,
                        oldSha = oldSha
                    ),
                    forceUpdate = true
                )
            )
        }
    }
}