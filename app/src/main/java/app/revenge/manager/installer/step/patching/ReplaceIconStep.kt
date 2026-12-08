// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
package app.revenge.manager.installer.step.patching

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import com.github.diamondminer88.zip.ZipWriter
import app.revenge.manager.BuildConfig
import app.revenge.manager.R
import app.revenge.manager.domain.manager.PreferenceManager
import app.revenge.manager.installer.step.Step
import app.revenge.manager.installer.step.StepGroup
import app.revenge.manager.installer.step.StepRunner
import app.revenge.manager.installer.step.download.DownloadBaseStep
import app.revenge.manager.installer.utils.ArscUtil
import app.revenge.manager.installer.utils.ArscUtil.addColorResource
import app.revenge.manager.installer.utils.ArscUtil.addFileResource
import app.revenge.manager.installer.utils.ArscUtil.getMainArscChunk
import app.revenge.manager.installer.utils.ArscUtil.getPackageChunk
import app.revenge.manager.installer.utils.ArscUtil.getResourceFileName
import app.revenge.manager.installer.utils.ArscUtil.getResourceName
import app.revenge.manager.installer.utils.ArscUtil.replaceFileResource
import app.revenge.manager.installer.utils.AxmlUtil
import app.revenge.manager.utils.DiscordVersion
import com.google.devrel.gmscore.tools.apk.arsc.BinaryResourceConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.component.inject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.roundToInt

/**
 * Replaces Discord's launcher icons with the gostcord logo.
 *
 * - adaptive icon foreground = logo scaled into the central ~66% safe zone;
 * - adaptive icon background = configured contrast color;
 * - both square and round adaptive icons are patched;
 * - legacy mipmap-* PNGs (Android < 8) are replaced for every density.
 *
 * The logo itself is never redrawn or recolored: it is only scaled with its
 * aspect ratio preserved and composited with padding/background.
 */
class ReplaceIconStep : Step() {

    private val preferences: PreferenceManager by inject()
    private val context: Context by inject()

    override val group = StepGroup.PATCHING
    override val nameRes = R.string.step_change_icon

    private data class IconDensity(
        val name: String,
        val legacySize: Int,
        val adaptiveSize: Int,
    )

    private val densities = listOf(
        IconDensity("mdpi", 48, 108),
        IconDensity("hdpi", 72, 162),
        IconDensity("xhdpi", 96, 216),
        IconDensity("xxhdpi", 144, 324),
        IconDensity("xxxhdpi", 192, 432),
    )

    override suspend fun run(runner: StepRunner) {
        val baseApk = runner.getCompletedStep<DownloadBaseStep>().workingCopy

        runner.logger.i("Reading resources.arsc")
        val arsc = ArscUtil.readArsc(baseApk)
        val arscChunk = arsc.getMainArscChunk()
        val packageChunk = arsc.getPackageChunk()

        val iconRscIds = AxmlUtil.readManifestIconInfo(baseApk)
        val squareIconFile = arscChunk.getResourceFileName(iconRscIds.squareIcon, "anydpi-v26")
        val roundIconFile = arscChunk.getResourceFileName(iconRscIds.roundIcon, "anydpi-v26")

        runner.logger.i(
            "Patching icon assets (squareIcon=$squareIconFile, roundIcon=$roundIconFile, " +
                "background=#${Integer.toHexString(BuildConfig.MODDED_APP_ICON_BACKGROUND)}" +
                ", safeZone=66%)"
        )

        val postfix = when (preferences.channel) {
            DiscordVersion.Type.BETA -> "beta"
            DiscordVersion.Type.ALPHA -> "canary"
            else -> null
        }

        val apkEntries = withContext(Dispatchers.IO) {
            ZipFile(baseApk).use { zip -> zip.entries().asSequence().map { it.name }.toSet() }
        }

        val standardIcon = withContext(Dispatchers.IO) {
            context.assets.open(STANDARD_ICON_ASSET).use { BitmapFactory.decodeStream(it) }
        } ?: error("Missing $STANDARD_ICON_ASSET in manager assets")
        val roundIcon = withContext(Dispatchers.IO) {
            context.assets.open(ROUND_ICON_ASSET).use { BitmapFactory.decodeStream(it) }
        } ?: error("Missing $ROUND_ICON_ASSET in manager assets")

        val backgroundArgb = averageEdgeColor(standardIcon)
        val backgroundColor = packageChunk.addColorResource("brand", Color(backgroundArgb))

        val squareForegroundFiles = mutableMapOf<String, String>()
        val roundForegroundFiles = mutableMapOf<String, String>()
        val legacyFiles = mutableMapOf<String, ByteArray>()
        val foregroundBytes = mutableMapOf<String, ByteArray>()

        withContext(Dispatchers.IO) {
            val mipmapChunks = packageChunk.getTypeChunks("mipmap")

            for (density in densities) {
                val squareForegroundPath = "res/mipmap-${density.name}/gostcord_foreground.png"
                val roundForegroundPath = "res/mipmap-${density.name}/gostcord_foreground_round.png"
                foregroundBytes[squareForegroundPath] =
                    encodePng(renderAdaptiveForeground(standardIcon, density.adaptiveSize))
                foregroundBytes[roundForegroundPath] =
                    encodePng(renderAdaptiveForeground(roundIcon, density.adaptiveSize))

                val squarePath = "res/mipmap-${density.name}/gostcord_launcher.png"
                val roundPath = "res/mipmap-${density.name}/gostcord_launcher_round.png"
                legacyFiles[squarePath] = encodePng(renderLegacyIcon(standardIcon, density.legacySize))
                legacyFiles[roundPath] = encodePng(renderLegacyIcon(roundIcon, density.legacySize))

                for (typeChunk in mipmapChunks) {
                    if (densityOf(typeChunk.configuration) != density.name) continue
                    val config = typeChunk.configuration.toString()
                    squareForegroundFiles[config] = squareForegroundPath
                    roundForegroundFiles[config] = roundForegroundPath
                }
            }
        }

        val squareForegroundIcon = packageChunk.addFileResource(
            typeName = "mipmap",
            resourceName = "gostcord_foreground",
            fileNamesByConfig = squareForegroundFiles,
            stringPool = arscChunk.stringPool,
        )
        val roundForegroundIcon = packageChunk.addFileResource(
            typeName = "mipmap",
            resourceName = "gostcord_foreground_round",
            fileNamesByConfig = roundForegroundFiles,
            stringPool = arscChunk.stringPool,
        )

        // Replace the legacy density entries of the same resource IDs the
        // manifest already points at. The anydpi-v26 XML entries stay intact
        // and are patched below.
        val squareName = arscChunk.getResourceName(iconRscIds.squareIcon)
        val roundName = arscChunk.getResourceName(iconRscIds.roundIcon)
        runner.logger.i("Legacy icon resources: $squareName, $roundName")

        withContext(Dispatchers.IO) {
            val mipmapChunks = packageChunk.getTypeChunks("mipmap")

            val squareFiles = mutableMapOf<String, String>()
            val roundFiles = mutableMapOf<String, String>()
            for (typeChunk in mipmapChunks) {
                val density = densityOf(typeChunk.configuration) ?: continue
                val config = typeChunk.configuration.toString()
                squareFiles[config] = "res/mipmap-$density/gostcord_launcher.png"
                roundFiles[config] = "res/mipmap-$density/gostcord_launcher_round.png"
            }

            packageChunk.replaceFileResource(iconRscIds.squareIcon, squareFiles, arscChunk.stringPool)
            packageChunk.replaceFileResource(iconRscIds.roundIcon, roundFiles, arscChunk.stringPool)
        }

        val adaptiveIcons = buildList {
            add(squareIconFile to squareForegroundIcon)
            if (roundIconFile != squareIconFile) add(roundIconFile to roundForegroundIcon)
        }
        for ((rscFile, foregroundIcon) in adaptiveIcons) {
            // Discord recently enabled resource shrinking, which strips the other channels' icons,
            // so some icons may not exist
            val referencePath = postfix
                ?.let { rscFile.replace("_$it.xml", ".xml") }
                ?.takeIf { it in apkEntries }
                ?: rscFile

            runner.logger.i("Patching adaptive icon ($rscFile <- $referencePath)")

            AxmlUtil.patchAdaptiveIcon(
                apk = baseApk,
                resourcePath = rscFile,
                referencePath = referencePath,
                backgroundColor = backgroundColor,
                foregroundIcon = foregroundIcon,
            )
        }

        runner.logger.i("Writing PNG resources and compiling resources.arsc")
        ZipWriter(baseApk, /* append = */ true).use { zip ->
            for ((path, bytes) in foregroundBytes) {
                // These are new entries; ZipWriter.deleteEntry throws when the
                // entry does not exist (e.g. on the first patch of an APK).
                if (path in apkEntries) zip.deleteEntry(path)
                zip.writeEntry(path, bytes)
            }
            for ((path, bytes) in legacyFiles) {
                if (path in apkEntries) zip.deleteEntry(path)
                zip.writeEntry(path, bytes)
            }

            zip.deleteEntry("resources.arsc")
            zip.writeEntry("resources.arsc", arsc.toByteArray())
        }

        standardIcon.recycle()
        roundIcon.recycle()
    }

    /**
     * Map an arsc configuration to a density folder name. anydpi-v26 and other
     * non-density configurations return null.
     */
    private fun densityOf(configuration: BinaryResourceConfiguration): String? =
        when (configuration.density()) {
            120, 160 -> "mdpi"
            240 -> "hdpi"
            320 -> "xhdpi"
            480 -> "xxhdpi"
            640 -> "xxxhdpi"
            else -> null
        }

    private fun renderAdaptiveForeground(icon: Bitmap, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Scale the complete icon into the adaptive safe zone. The transparent
        // margin is filled by the adaptive-icon background color.
        val side = (size * ADAPTIVE_ICON_SCALE).roundToInt()
        drawIcon(canvas, icon, side, size)
        return bitmap
    }

    private fun renderLegacyIcon(icon: Bitmap, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawIcon(canvas, icon, size, size)
        return bitmap
    }

    private fun drawIcon(canvas: Canvas, icon: Bitmap, side: Int, canvasSize: Int) {
        val scaled = Bitmap.createScaledBitmap(icon, side, side, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val offset = (canvasSize - side) / 2f
        canvas.drawBitmap(scaled, offset, offset, paint)
        if (scaled !== icon) scaled.recycle()
    }

    private fun averageEdgeColor(bitmap: Bitmap): Int {
        val width = bitmap.width
        val height = bitmap.height
        val inset = (minOf(width, height) * 0.04f).roundToInt().coerceAtLeast(1)
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0L

        fun add(x: Int, y: Int) {
            val color = bitmap.getPixel(x, y)
            if ((color ushr 24) < 128) return
            red += (color shr 16) and 0xFF
            green += (color shr 8) and 0xFF
            blue += color and 0xFF
            count++
        }

        for (d in intArrayOf(inset, inset * 2)) {
            if (d >= width / 2 || d >= height / 2) continue
            for (x in d until width - d step 4) {
                add(x, d)
                add(x, height - 1 - d)
            }
            for (y in d until height - d step 4) {
                add(d, y)
                add(width - 1 - d, y)
            }
        }

        if (count == 0L) return BuildConfig.MODDED_APP_ICON_BACKGROUND
        return (0xFF shl 24) or
            ((red / count).toInt() shl 16) or
            ((green / count).toInt() shl 8) or
            (blue / count).toInt()
    }

    private fun encodePng(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Failed to encode PNG" }
            bitmap.recycle()
            out.toByteArray()
        }

    companion object {
        private const val STANDARD_ICON_ASSET = "gostcord-standard.png"
        private const val ROUND_ICON_ASSET = "gostcord-round.png"
        private const val ADAPTIVE_ICON_SCALE = 0.66f
    }
}
