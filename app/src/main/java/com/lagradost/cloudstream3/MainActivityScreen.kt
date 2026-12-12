package com.lagradost.cloudstream3

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter.formatFileSize
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lagradost.cloudstream3.mvvm.getStackTracePretty
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.ui.settings.ApkUpdater
import com.lagradost.cloudstream3.ui.settings.GithubReleases
import com.lagradost.cloudstream3.ui.settings.GithubReleases.APK_CONTENT_TYPE
import com.lagradost.cloudstream3.ui.settings.GithubReleases.APK_PRERELEASE
import com.lagradost.cloudstream3.ui.settings.GithubReleases.APK_REPOSITORY
import com.lagradost.cloudstream3.ui.settings.GithubReleases.APK_USERNAME
import com.lagradost.cloudstream3.utils.GitInfo.currentCommitHash
import com.lagradost.cloudstream3.utils.parseMarkdown
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.Screen
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.viewmodels.GithubAction
import com.lagradost.cloudstream4.viewmodels.GithubAction.AutoSearchForUpdate
import com.lagradost.cloudstream4.viewmodels.GithubAction.CancelDownload
import com.lagradost.cloudstream4.viewmodels.GithubAction.Dismiss
import com.lagradost.cloudstream4.viewmodels.GithubAction.SearchForUpdate
import com.lagradost.cloudstream4.viewmodels.GithubAction.Update
import com.lagradost.cloudstream4.viewmodels.GithubState
import com.lagradost.cloudstream4.viewmodels.GithubUpdateDialogState
import com.lagradost.cloudstream4.viewmodels.GithubViewModel
import com.mihon.material.padding

object MainActivityScreen : Screen {
    private var hasSearchedForUpdate: Boolean = false

    @Composable
    fun githubViewModel(): GithubViewModel? {
        // By having the ComponentActivity as the owner we can have a singleton viewmodel
        val activity = LocalActivity.current as? ComponentActivity ?: return null
        val settings = rememberAppSettings()
        return viewModel(viewModelStoreOwner = activity) {
            GithubViewModel(
                remoteUserName = APK_USERNAME,
                remoteRepository = APK_REPOSITORY,
                remotePrereleaseTag = APK_PRERELEASE,
                remoteContentType = APK_CONTENT_TYPE,
                versionName = BuildConfig.VERSION_NAME,
                isPrerelease = BuildConfig.FLAVOR == "prerelease",
                isDebug = BuildConfig.DEBUG,
                buildSha = activity.currentCommitHash(),
                settings = settings,
                updater = ApkUpdater,
                repository = GithubReleases,
            ).apply {
                /** Only search once per session when not in safe mode */
                if (!hasSearchedForUpdate && !PluginManager.isSafeMode()) {
                    hasSearchedForUpdate = true
                    onAction(AutoSearchForUpdate)
                }
            }
        }
    }

    @Composable
    override fun Content() {
        GithubView()
        DisclaimerView()
    }

    /**
     * AwiFlix: popup sekali saja saat pertama kali aplikasi dibuka setelah instal,
     * berisi keterangan bahwa aplikasi ini hanya player dan ekstensi bukan
     * tanggung jawab Mang Awi.
     */
    @Composable
    fun DisclaimerView() {
        val context = LocalContext.current
        val prefs = remember {
            context.getSharedPreferences("awiflix_prefs", Context.MODE_PRIVATE)
        }
        var shown by remember { mutableStateOf(prefs.getBoolean("disclaimer_shown", false)) }
        if (shown) return

        AlertDialog(
            properties = DialogProperties(usePlatformDefaultWidth = false),
            containerColor = MaterialTheme.colorScheme.background,
            onDismissRequest = { /* wajib tekan Saya Mengerti */ },
            title = { Text(text = "Selamat Datang di AwiFlix") },
            text = {
                Column {
                    Text(
                        text = "Aplikasi ini hanya pemutar (player) untuk memutar film. " +
                            "Ekstensi yang kamu pasang dan konten yang diakses lewat ekstensi " +
                            "tersebut bukan tanggung jawab Mang Awi.\n\n" +
                            "Aplikasi ini milik Mang Awi."
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.padding.medium))
                    Text(
                        text = "https://awicodes.com/",
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://awicodes.com/"))
                            )
                        }
                    )
                }
            },
            confirmButton = {
                WhiteButton(text = "Saya Mengerti", onClick = {
                    prefs.edit().putBoolean("disclaimer_shown", true).apply()
                    shown = true
                })
            },
            dismissButton = {}
        )
    }

    @Composable
    fun GithubView() {
        val updateViewModel = githubViewModel() ?: return
        val state by updateViewModel.state.collectAsState()
        GithubState(state, updateViewModel::onAction)
    }

    @Composable
    fun GithubState(updaterState: GithubState, onAction: (GithubAction) -> Unit) {
        val dialog = updaterState.dialog ?: return

        val title: String
        val body: @Composable () -> Unit
        val confirmButton: @Composable () -> Unit
        val dismissButton: @Composable () -> Unit
        val cancelable: Boolean

        when (val state = dialog.state) {
            is GithubUpdateDialogState.Error -> {
                if (dialog.forceUpdate) {
                    // AwiFlix: a failed forced update stays blocking, retry or exit.
                    val activity = LocalActivity.current
                    cancelable = false
                    title = "Update Gagal"
                    body = {
                        Text(
                            text = "Gagal mengunduh update. Periksa koneksi internet kamu, " +
                                "lalu coba lagi. Versi ini tidak bisa digunakan sebelum update."
                        )
                    }
                    confirmButton = {
                        WhiteButton(text = "Coba Lagi", onClick = {
                            onAction(SearchForUpdate)
                        })
                    }
                    dismissButton = {
                        BlackButton(text = "Keluar", onClick = {
                            activity?.finish()
                        })
                    }
                } else {
                    // Only show error if it is initialized by the user
                    if (!dialog.isFromUser) return

                    cancelable = true
                    title = stringResource(R.string.download_failed)
                    body = { Text(text = state.error.getStackTracePretty()) }
                    confirmButton = {
                        WhiteButton(text = stringResource(R.string.check_for_update), onClick = {
                            onAction(SearchForUpdate)
                        })
                    }
                    dismissButton = {
                        BlackButton(text = stringResource(R.string.ok), onClick = {
                            onAction(Dismiss)
                        })
                    }
                }
            }

            GithubUpdateDialogState.Loading -> {
                // Only show loading if it is initialized by the user,
                // or while retrying a forced update
                if (!dialog.isFromUser && !dialog.forceUpdate) return

                cancelable = !dialog.forceUpdate
                title = if (dialog.forceUpdate) "Memeriksa Update..." else stringResource(R.string.loading)
                body = {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onBackground,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
                confirmButton = {}
                dismissButton = {
                    if (!dialog.forceUpdate) {
                        BlackButton(text = stringResource(R.string.cancel), onClick = {
                            onAction(Dismiss)
                        })
                    }
                }
            }

            GithubUpdateDialogState.NoUpdateFound -> {
                // Only show error if it is initialized by the user
                if (!dialog.isFromUser) return

                cancelable = true
                title = stringResource(R.string.no_update_found)
                body = {}
                confirmButton = {
                    WhiteButton(text = stringResource(R.string.ok), onClick = {
                        onAction(Dismiss)
                    })
                }
                dismissButton = {}
            }

            is GithubUpdateDialogState.UpdateFound -> {
                // AwiFlix: force update. The old version cannot be used anymore,
                // the user must update from Mang Awi's GitHub or exit the app.
                val activity = LocalActivity.current
                val context = LocalContext.current
                cancelable = false
                title = "Wajib Update ke Versi Terbaru"
                body = {
                    Column {
                        Text(
                            text = "Versi baru AwiFlix (${state.file.tagName}) sudah tersedia " +
                                "di GitHub Mang Awi. Versi yang kamu pakai " +
                                "(${BuildConfig.VERSION_NAME}) sudah tidak bisa digunakan lagi. " +
                                "Update sekarang untuk melanjutkan."
                        )
                        Spacer(modifier = Modifier.height(MaterialTheme.padding.medium))
                        Text(
                            text = parseMarkdown(state.file.changeLog),
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                    }
                }
                confirmButton = {
                    WhiteButton(text = "Update Sekarang", onClick = {
                        onAction(Update(state.file))
                    })
                }
                dismissButton = {
                    BlackButton(text = "Buka GitHub", onClick = {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/$APK_USERNAME/$APK_REPOSITORY/releases/latest")
                            )
                        )
                    })
                    BlackButton(text = "Keluar", onClick = {
                        activity?.finish()
                    })
                }
            }

            is GithubUpdateDialogState.DownloadProgress -> {
                cancelable = false
                title = stringResource(R.string.update_notification_downloading)
                body = {
                    val total = state.total
                    if (total != null) {
                        val progress =
                            (state.progress.toFloat() / total.toFloat()).coerceIn(0.0f, 1.0f)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                color = MaterialTheme.colorScheme.onBackground,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                // Round down the progress to avoid 100%
                                text = "${(progress * 100.0f).toInt()}% (${
                                    formatFileSize(
                                        LocalContext.current,
                                        state.progress
                                    )
                                } / ${
                                    formatFileSize(
                                        LocalContext.current,
                                        total
                                    )
                                })"
                            )
                            Spacer(modifier = Modifier.height(MaterialTheme.padding.medium))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.onBackground,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                progress = { progress }
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                color = MaterialTheme.colorScheme.onBackground,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                text = formatFileSize(
                                    LocalContext.current,
                                    state.progress
                                )
                            )
                            Spacer(modifier = Modifier.height(MaterialTheme.padding.medium))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.onBackground,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }
                    }
                }
                confirmButton = {}
                dismissButton = {
                    // AwiFlix: cancelling the download returns to the blocking
                    // update dialog, it does not unlock the old version.
                    BlackButton(text = stringResource(R.string.cancel), onClick = {
                        onAction(CancelDownload)
                    })
                }
            }
        }

        AlertDialog(
            properties = DialogProperties(usePlatformDefaultWidth = false),
            containerColor = MaterialTheme.colorScheme.background,
            onDismissRequest = {
                if (cancelable) {
                    onAction(Dismiss)
                }
            },
            title = { Text(text = title) },
            text = body,
            confirmButton = confirmButton,
            dismissButton = dismissButton
        )
    }
}