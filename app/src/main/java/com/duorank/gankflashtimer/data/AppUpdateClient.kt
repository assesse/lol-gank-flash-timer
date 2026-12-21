package com.duorank.gankflashtimer.data

import android.content.Context
import com.duorank.gankflashtimer.domain.AppReleaseInfo
import com.duorank.gankflashtimer.domain.AppUpdateVersion
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private data class GitHubReleaseDto(
    @SerializedName("tag_name") val tagName: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("body") val body: String? = null,
    @SerializedName("html_url") val htmlUrl: String? = null,
    @SerializedName("draft") val draft: Boolean? = null,
    @SerializedName("prerelease") val prerelease: Boolean? = null,
    @SerializedName("assets") val assets: List<GitHubAssetDto>? = null
)

private data class GitHubAssetDto(
    @SerializedName("name") val name: String? = null,
    @SerializedName("browser_download_url") val browserDownloadUrl: String? = null,
    @SerializedName("size") val size: Long? = null
)

class AppUpdateClient {
    private val gson = Gson()
    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkLatestRelease(currentVersionName: String): Result<AppReleaseInfo?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(LATEST_RELEASE_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "LoLGankFlashTimer-Android/$currentVersionName")
                    .get()
                    .build()

                apiClient.newCall(req).execute().use { resp ->
                    if (resp.code == 404) return@runCatching null
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("업데이트 확인 실패 (HTTP ${resp.code})")
                    }
                    val raw = resp.body?.string().orEmpty()
                    val dto = gson.fromJson(raw, GitHubReleaseDto::class.java) ?: return@runCatching null
                    if (dto.draft == true || dto.prerelease == true) return@runCatching null

                    val tag = dto.tagName?.trim().orEmpty()
                    if (tag.isEmpty() || !AppUpdateVersion.isNewer(tag, currentVersionName)) {
                        return@runCatching null
                    }

                    val assets = dto.assets.orEmpty()
                    val pairs = assets.map { it.name.orEmpty() to it.browserDownloadUrl.orEmpty() }
                    val apkUrl = AppUpdateVersion.selectApkDownloadUrl(pairs) ?: return@runCatching null
                    val matchedAsset = assets.firstOrNull { it.browserDownloadUrl == apkUrl }
                    val versionName = AppUpdateVersion.normalize(tag)

                    AppReleaseInfo(
                        tagName = tag,
                        versionName = versionName,
                        title = dto.name?.trim().takeUnless { it.isNullOrEmpty() } ?: tag,
                        notes = dto.body?.trim().orEmpty(),
                        apkUrl = apkUrl,
                        apkSizeBytes = matchedAsset?.size ?: 0L,
                        htmlUrl = dto.htmlUrl?.trim().orEmpty()
                    )
                }
            }
        }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".apk", ignoreCase = true) ||
                    file.name.endsWith(".part", ignoreCase = true)
                ) {
                    runCatching { file.delete() }
                }
            }

            val safeVer = release.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val target = File(updatesDir, "lol-gank-flash-timer-$safeVer.apk")
            val temp = File(updatesDir, "lol-gank-flash-timer-$safeVer.apk.part")

            try {
                val req = Request.Builder()
                    .url(release.apkUrl)
                    .header("User-Agent", "LoLGankFlashTimer-Android/${release.versionName}")
                    .get()
                    .build()

                downloadClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("APK 다운로드 실패 (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IllegalStateException("다운로드 응답이 비어 있습니다.")
                    val contentLength = body.contentLength()
                    val totalBytes = if (contentLength > 0L) contentLength else release.apkSizeBytes

                    var downloaded = 0L
                    var lastReportedPct = -1
                    val buffer = ByteArray(16 * 1024)

                    body.byteStream().use { input ->
                        FileOutputStream(temp).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    if (pct != lastReportedPct) {
                                        lastReportedPct = pct
                                        onProgress(pct)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!temp.exists() || temp.length() < MIN_VALID_APK_BYTES) {
                        throw IllegalStateException("다운로드한 APK 파일이 손상되었거나 불완전합니다.")
                    }
                    if (contentLength > 0L && temp.length() != contentLength) {
                        throw IllegalStateException("APK 파일 크기가 일치하지 않습니다.")
                    }
                }

                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                onProgress(100)
                target
            } catch (e: Throwable) {
                runCatching { temp.delete() }
                throw e
            }
        }
    }

    companion object {
        const val REPO_OWNER = "assesse"
        const val REPO_NAME = "lol-gank-flash-timer"
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
        private const val MIN_VALID_APK_BYTES = 100_000L
    }
}
