package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int
    ) : AppUpdateCheckState

    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckState
    data class Unavailable(val message: String) : AppUpdateCheckState
}

/**
 * Checks GitHub Releases for newer Cerdas Dabetes patient APK builds and opens the validated HTTPS
 * download link via Android's standard browser intent (no restricted install permissions or DCL).
 */
object AppUpdateManager {

    private const val TAG = "AppUpdateManager"
    private const val REPO_SLUG = "caturwisnu13-byte/cerdas-diabetes"
    private const val VERSION_JSON_URL =
        "https://github.com/$REPO_SLUG/releases/latest/download/version.json"
    private const val GITHUB_RELEASE_API_URL =
        "https://api.github.com/repos/$REPO_SLUG/releases/latest"
    const val DEFAULT_DIRECT_APK_URL =
        "https://github.com/$REPO_SLUG/releases/latest/download/CerdasDabetes-Pasien.apk"
    const val RELEASES_PAGE_URL =
        "https://github.com/$REPO_SLUG/releases"

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_BYTES = 64 * 1024

    val installedVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    val installedVersionName: String
        get() = BuildConfig.VERSION_NAME

    suspend fun checkForUpdate(silent: Boolean = false): AppUpdateCheckState =
        withContext(Dispatchers.IO) {
            try {
                // 1. Primary: direct version.json from latest release (no GitHub API rate limit)
                val primaryResult = fetchVersionFromManifest()
                if (primaryResult != null) {
                    return@withContext evaluateVersion(primaryResult)
                }

                // 2. Fallback: GitHub Releases JSON API
                val fallbackResult = fetchVersionFromReleasesApi()
                if (fallbackResult != null) {
                    return@withContext evaluateVersion(fallbackResult)
                }

                if (silent) {
                    AppUpdateCheckState.Idle
                } else {
                    AppUpdateCheckState.Unavailable(
                        "Belum dapat memeriksa pembaruan otomatis. Pastikan HP terhubung ke internet dan repositori GitHub rilis sudah diatur ke Public agar link update dapat diakses pasien."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed: ${e.message}")
                if (silent) {
                    AppUpdateCheckState.Idle
                } else {
                    AppUpdateCheckState.Unavailable(
                        "Gagal memeriksa pembaruan. Periksa koneksi internet Anda lalu coba lagi."
                    )
                }
            }
        }

    fun isTrustedDownloadUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return trimmed.startsWith("https://github.com/$REPO_SLUG/", ignoreCase = true) ||
            trimmed.startsWith("https://objects.githubusercontent.com/", ignoreCase = true) ||
            trimmed.startsWith("https://release-assets.githubusercontent.com/", ignoreCase = true)
    }

    fun openUpdateDownload(context: Context, downloadUrl: String): Boolean {
        val targetUrl = if (isTrustedDownloadUrl(downloadUrl)) {
            downloadUrl.trim()
        } else {
            DEFAULT_DIRECT_APK_URL
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse { err ->
            Log.w(TAG, "Failed to open update download URL: ${err.message}")
            false
        }
    }

    private fun evaluateVersion(remote: AppUpdateInfo): AppUpdateCheckState {
        return if (remote.versionCode > installedVersionCode) {
            AppUpdateCheckState.UpdateAvailable(remote)
        } else {
            AppUpdateCheckState.UpToDate(
                currentVersionName = installedVersionName,
                currentVersionCode = installedVersionCode
            )
        }
    }

    private fun fetchVersionFromManifest(): AppUpdateInfo? {
        val body = httpGetText(VERSION_JSON_URL) ?: return null
        return runCatching {
            val json = JSONObject(body)
            val versionCode = json.optInt("versionCode", -1)
            if (versionCode <= 0) return null
            val versionName = json.optString("versionName").trim().ifBlank { "1.0.$versionCode" }
            val rawUrl = json.optString("downloadUrl").trim()
            val safeUrl = if (isTrustedDownloadUrl(rawUrl)) rawUrl else DEFAULT_DIRECT_APK_URL
            val notes = json.optString("releaseNotes").trim().ifBlank {
                "Versi terbaru Cerdas Dabetes tersedia. Ketuk file APK setelah diunduh untuk memperbarui tanpa menghapus data login."
            }
            AppUpdateInfo(
                versionCode = versionCode,
                versionName = versionName,
                downloadUrl = safeUrl,
                releaseNotes = notes
            )
        }.getOrNull()
    }

    private fun fetchVersionFromReleasesApi(): AppUpdateInfo? {
        val body = httpGetText(GITHUB_RELEASE_API_URL, acceptHeader = "application/vnd.github+json")
            ?: return null
        return runCatching {
            val json = JSONObject(body)
            val releaseBody = json.optString("body")
            val versionCodeMatch = Regex("\\[versionCode:(\\d+)]").find(releaseBody)
            val versionCode = versionCodeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: return null

            val rawTitle = json.optString("name").trim()
            val versionName = Regex("v?(\\d+\\.\\d+(?:\\.\\d+)?)").find(rawTitle)?.groupValues?.getOrNull(1)
                ?: "1.0.$versionCode"

            var apkUrl = DEFAULT_DIRECT_APK_URL
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val candidateUrl = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && isTrustedDownloadUrl(candidateUrl)) {
                        apkUrl = candidateUrl
                        break
                    }
                }
            }

            val cleanNotes = releaseBody
                .replace(Regex("-?\\s*\\[versionCode:\\d+]"), "")
                .trim()
                .ifBlank {
                    "Pembaruan aplikasi pasien Cerdas Dabetes versi $versionName tersedia."
                }

            AppUpdateInfo(
                versionCode = versionCode,
                versionName = versionName,
                downloadUrl = apkUrl,
                releaseNotes = cleanNotes
            )
        }.getOrNull()
    }

    private fun httpGetText(urlString: String, acceptHeader: String? = null): String? {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "CerdasDabetes-Android/${BuildConfig.VERSION_NAME}")
                if (!acceptHeader.isNullOrBlank()) {
                    setRequestProperty("Accept", acceptHeader)
                }
            }
            try {
                val code = conn.responseCode
                if (code in 301..308) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.startsWith("https://", ignoreCase = true)) {
                        currentUrl = location
                        redirects += 1
                        continue
                    }
                    return null
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    return null
                }
                conn.inputStream.use { stream ->
                    val bytes = stream.readNBytes(MAX_RESPONSE_BYTES)
                    return bytes.toString(Charsets.UTF_8)
                }
            } finally {
                conn.disconnect()
            }
        }
        return null
    }
}
