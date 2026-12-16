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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlinx.coroutines.delay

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
        FirstOpenPopups()
    }

    /**
     * AwiFlix: popup sekali saja saat pertama kali aplikasi dibuka setelah instal.
     * Tahap 1: keterangan bahwa aplikasi ini hanya player dan ekstensi bukan
     * tanggung jawab Mang Awi. Tahap 2: ajakan donasi kopi lewat Saweria.
     */
    @Composable
    fun FirstOpenPopups() {
        val context = LocalContext.current
        val prefs = remember {
            context.getSharedPreferences("awiflix_prefs", Context.MODE_PRIVATE)
        }
        // AwiFlix: dialog "Apa yang baru" sekali per versi setelah update.
        // Instal baru (disclaimer belum pernah tampil) tidak ditampilkan,
        // versi saat ini langsung ditandai sudah ditampilkan.
        val currentVersion = BuildConfig.VERSION_NAME
        val whatsNewPending = prefs.getBoolean("disclaimer_shown", false) &&
            prefs.getString("whats_new_shown_version", null) != currentVersion
        if (!prefs.getBoolean("disclaimer_shown", false)) {
            prefs.edit().putString("whats_new_shown_version", currentVersion).apply()
        }
        // 1 = disclaimer, 2 = donasi, 3 = apa yang baru, 0 = selesai.
        // Urutannya berurutan supaya tidak bertabrakan dengan popup lain;
        // dialog force-update tetap di GithubView dan tidak diubah.
        var stage by remember {
            mutableIntStateOf(
                when {
                    !prefs.getBoolean("disclaimer_shown", false) -> 1
                    !prefs.getBoolean("donation_shown", false) -> 2
                    whatsNewPending -> 3
                    else -> 0
                }
            )
        }

        if (stage == 3) {
            AlertDialog(
                properties = DialogProperties(usePlatformDefaultWidth = false),
                containerColor = MaterialTheme.colorScheme.background,
                onDismissRequest = {
                    prefs.edit().putString("whats_new_shown_version", currentVersion).apply()
                    stage = 0
                },
                title = { Text(text = "Apa yang baru di v$currentVersion") },
                text = {
                    Text(
                        text = "1. Repository NSFW sekarang tampil saat NSFW " +
                            "diaktifkan. Kalau toggle \"Aktifkan NSFW pada ekstensi " +
                            "yang didukung\" di Pengaturan > Umum sudah menyala, " +
                            "ekstensi NSFW di repository mana pun langsung muncul " +
                            "di daftar, lengkap dengan chip kategorinya. Sebelumnya " +
                            "repository NSFW tampil kosong walau toggle sudah menyala.\n\n" +
                            "2. Perbaikan dari versi sebelumnya tetap berlaku: tombol " +
                            "Download Semua di layar repository, aplikasi tidak balik " +
                            "ke setup awal saat ganti jaringan/VPN, beranda kosong ada " +
                            "keterangan pasang repository, dan pilihan Acak menampilkan " +
                            "konten dari repository acak."
                    )
                },
                confirmButton = {
                    WhiteButton(text = "OK", onClick = {
                        prefs.edit().putString("whats_new_shown_version", currentVersion).apply()
                        stage = 0
                    })
                },
                dismissButton = {}
            )
            return
        }

        if (stage == 2) {
            AlertDialog(
                properties = DialogProperties(usePlatformDefaultWidth = false),
                containerColor = MaterialTheme.colorScheme.background,
                onDismissRequest = { /* wajib pilih salah satu */ },
                title = { Text(text = "Traktir Mang Awi Kopi ☕") },
                text = {
                    Text(
                        text = "AwiFlix gratis dan dikembangkan Mang Awi di waktu luang. " +
                            "Kalau kamu terbantu dan mau mendukung pemeliharaan serta " +
                            "pengembangannya biar terus update, traktir Mang Awi kopi " +
                            "lewat Saweria ya. Dukungan sekecil apa pun sangat berarti " +
                            "dan bikin makin semangat ngembangin AwiFlix. Terima kasih banyak! 🙏"
                    )
                },
                confirmButton = {
                    WhiteButton(text = "Iya, Aku Kasih Kopi ☕", onClick = {
                        prefs.edit().putBoolean("donation_shown", true).apply()
                        stage = if (whatsNewPending) 3 else 0
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://saweria.co/mangawi"))
                        )
                    })
                },
                dismissButton = {
                    BlackButton(text = "Nanti Deh Ya", onClick = {
                        prefs.edit().putBoolean("donation_shown", true).apply()
                        stage = if (whatsNewPending) 3 else 0
                    })
                }
            )
            return
        }
        if (stage != 1) return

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
                    stage = when {
                        !prefs.getBoolean("donation_shown", false) -> 2
                        whatsNewPending -> 3
                        else -> 0
                    }
                })
            },
            dismissButton = {}
        )
    }

    @Composable
    fun GithubView() {
        val updateViewModel = githubViewModel() ?: return
        val state by updateViewModel.state.collectAsState()
        val activity = LocalActivity.current

        // AwiFlix: wajib update. Kalau popup update tidak ditindaklanjuti,
        // aplikasi keluar sendiri setelah hitung mundur habis.
        val dialog = state.dialog
        val countingDown = dialog?.forceUpdate == true &&
            (dialog.state is GithubUpdateDialogState.UpdateFound ||
                dialog.state is GithubUpdateDialogState.Error)
        var secondsLeft by remember(dialog?.state, countingDown) { mutableIntStateOf(30) }
        LaunchedEffect(dialog?.state, countingDown) {
            if (countingDown) {
                while (secondsLeft > 0) {
                    delay(1000)
                    secondsLeft--
                }
                activity?.finish()
            }
        }

        GithubState(state, secondsLeft, updateViewModel::onAction)
    }

    @Composable
    fun GithubState(
        updaterState: GithubState,
        secondsLeft: Int,
        onAction: (GithubAction) -> Unit
    ) {
        val dialog = updaterState.dialog ?: return
        val activity = LocalActivity.current

        val title: String
        val body: @Composable () -> Unit
        val confirmButton: @Composable () -> Unit
        val dismissButton: @Composable () -> Unit
        val cancelable: Boolean

        when (val state = dialog.state) {
            is GithubUpdateDialogState.Error -> {
                if (dialog.forceUpdate) {
                    // AwiFlix: a failed forced update stays blocking; retry,
                    // or the app exits itself when the countdown ends.
                    cancelable = false
                    title = "Update Gagal"
                    body = {
                        Text(
                            text = "Gagal mengunduh update. Periksa koneksi internet kamu, " +
                                "lalu coba lagi. Versi ini tidak bisa digunakan sebelum update.\n\n" +
                                "Aplikasi akan keluar otomatis dalam $secondsLeft detik " +
                                "jika tidak update."
                        )
                    }
                    confirmButton = {
                        WhiteButton(text = "Coba Lagi", onClick = {
                            onAction(SearchForUpdate)
                        })
                    }
                    dismissButton = {}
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
                // AwiFlix: force update. The old version cannot be used anymore;
                // update from Mang Awi's GitHub or the app exits itself.
                val context = LocalContext.current
                cancelable = false
                title = "Wajib Update ke Versi Terbaru"
                body = {
                    Column {
                        Text(
                            text = "Versi baru AwiFlix (${state.file.tagName}) sudah tersedia " +
                                "di GitHub Mang Awi. Versi yang kamu pakai " +
                                "(${BuildConfig.VERSION_NAME}) sudah tidak bisa digunakan lagi. " +
                                "Update sekarang untuk melanjutkan.\n\n" +
                                "Aplikasi akan keluar otomatis dalam $secondsLeft detik " +
                                "jika tidak update."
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
                if (dialog.forceUpdate) {
                    // AwiFlix: menutup popup wajib update = keluar aplikasi.
                    activity?.finish()
                } else if (cancelable) {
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