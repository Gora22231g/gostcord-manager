// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
package app.revenge.manager.installer.step.download

import android.content.Context
import androidx.compose.runtime.Stable
import app.revenge.manager.BuildConfig
import app.revenge.manager.R
import app.revenge.manager.installer.step.StepRunner
import app.revenge.manager.installer.step.StepStatus
import app.revenge.manager.installer.step.download.base.DownloadStep
import kotlinx.coroutines.CancellationException
import org.koin.core.component.inject
import java.io.File

/**
 * Downloads the gostcord Xposed/LSPatch loader.
 *
 * For distribution the loader is downloaded from the gostcord-loader release.
 * For local testing (debug builds) an APK can be embedded as
 * `app/src/debug/assets/gostcord-loader.apk`; it is used only when the release
 * download fails. A release build without the asset still requires the URL.
 */
@Stable
class DownloadModStep(
    workingDir: File
): DownloadStep() {

    private val context: Context by inject()

    override val nameRes = R.string.step_dl_mod

    override val downloadFullUrl: String =
        "https://github.com/Gora22231g/gostcord-loader/releases/latest/download/gostcord-loader.apk"
    override val destination = preferenceManager.moduleLocation
    override val workingCopy = workingDir.resolve("xposed.apk")

    override suspend fun run(runner: StepRunner) {
        // Debug builds always use the loader embedded in this APK. The module
        // cache can otherwise keep an older loader across manager updates.
        if (BuildConfig.DEBUG) {
            val embedded = runCatching {
                context.assets.open(EMBEDDED_LOADER_ASSET).use { it.readBytes() }
            }.getOrNull()
            if (embedded != null) {
                val cached = destination
                    .takeIf { it.exists() && it.length() == embedded.size.toLong() }
                    ?.let { runCatching { it.readBytes() }.getOrNull() }
                if (cached == null || !cached.contentEquals(embedded)) {
                    workingCopy.parentFile?.mkdirs()
                    workingCopy.writeBytes(embedded)
                    destination.parentFile?.mkdirs()
                    destination.writeBytes(embedded)
                    runner.logger.i("Using embedded gostcord loader (debug build, ${embedded.size} bytes)")
                } else {
                    destination.copyTo(workingCopy, true)
                    runner.logger.i("Using cached embedded gostcord loader (debug build)")
                }
                status = StepStatus.SUCCESSFUL
                return
            }
        }

        try {
            super.run(runner)
            runner.logger.i("Using downloaded gostcord loader: ${destination.absolutePath}")
        } catch (t: Throwable) {
            if (t is CancellationException) throw t

            runner.logger.e("gostcord loader download failed; trying embedded local-test asset", t)

            val bytes = runCatching {
                context.assets.open(EMBEDDED_LOADER_ASSET).use { it.readBytes() }
            }.getOrNull() ?: throw t

            workingCopy.parentFile?.mkdirs()
            workingCopy.writeBytes(bytes)
            destination.parentFile?.mkdirs()
            destination.writeBytes(bytes)

            runner.logger.i(
                "Using embedded gostcord loader fallback " +
                    "($EMBEDDED_LOADER_ASSET, ${bytes.size} bytes)"
            )
            // The remote download failed, but the embedded loader made the
            // install possible; don't leave the install screen in an error state.
            runner.downloadErrored = false
            status = StepStatus.SUCCESSFUL
        }
    }

    companion object {
        private const val EMBEDDED_LOADER_ASSET = "gostcord-loader.apk"
    }
}
