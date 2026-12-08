// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
package app.revenge.manager

import androidx.compose.ui.graphics.Color
import app.revenge.manager.installer.utils.ArscUtil
import app.revenge.manager.installer.utils.ArscUtil.addColorResource
import app.revenge.manager.installer.utils.ArscUtil.addFileResource
import app.revenge.manager.installer.utils.ArscUtil.getMainArscChunk
import app.revenge.manager.installer.utils.ArscUtil.getPackageChunk
import app.revenge.manager.installer.utils.ArscUtil.getResourceFileName
import app.revenge.manager.installer.utils.ArscUtil.getResourceName
import app.revenge.manager.installer.utils.ArscUtil.replaceFileResource
import app.revenge.manager.installer.utils.AxmlUtil
import com.google.devrel.gmscore.tools.apk.arsc.BinaryResourceValue
import com.google.devrel.gmscore.tools.apk.arsc.XmlChunk
import com.google.devrel.gmscore.tools.apk.arsc.XmlStartElementChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * Host-side verification of the binary resource/XML patching used by
 * ReplaceIconStep. It runs on a copy of our own manager APK (which has real
 * adaptive + legacy mipmap resources), never on Discord.
 *
 * Run after building the matching variant:
 *   ./gradlew testDebugUnitTest --tests app.revenge.manager.IconPatchTest
 *   ./gradlew testReleaseUnitTest --tests app.revenge.manager.IconPatchTest
 */
class IconPatchTest {

    private val densities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")

    @Test
    fun patchAdaptiveAndLegacyIcons() {
        val apk = findApk()

        val arsc = ArscUtil.readArsc(readEntry(apk, "resources.arsc"))
        val arscChunk = arsc.getMainArscChunk()
        val packageChunk = arsc.getPackageChunk()
        val ids = AxmlUtil.readManifestIconInfo(readEntry(apk, "AndroidManifest.xml"))

        // Qualifiers are stripped by aapt2 when they are below minSdk, so derive
        // the real configuration names from the table instead of hardcoding
        // `anydpi-v26` / `xxhdpi-v4` (Discord keeps `-v26`; our test APK may not).
        val adaptiveConfig = packageChunk.getTypeChunks("mipmap")
            .first { it.configuration.density() == 0xFFFE }
            .configuration.toString()

        val squareXml = arscChunk.getResourceFileName(ids.squareIcon, adaptiveConfig)
        val roundXml = arscChunk.getResourceFileName(ids.roundIcon, adaptiveConfig)
        assertTrue(squareXml.endsWith(".xml"))
        assertTrue(roundXml.endsWith(".xml"))

        val xxhdpiConfig = packageChunk.getTypeChunks("mipmap")
            .first { it.configuration.density() == 480 }
            .configuration.toString()

        val foregroundFiles = densities.associateWith { "res/mipmap-$it/gostcord_test_foreground.png" }
        val foreground = packageChunk.addFileResource(
            typeName = "mipmap",
            resourceName = "gostcord_test_foreground",
            fileNamesByConfig = foregroundFiles,
            stringPool = arscChunk.stringPool,
        )

        val legacyFiles = densities.associateWith { "res/mipmap-$it/gostcord_test_legacy.png" }
        packageChunk.replaceFileResource(ids.squareIcon, legacyFiles, arscChunk.stringPool)
        packageChunk.replaceFileResource(ids.roundIcon, legacyFiles, arscChunk.stringPool)

        val background = packageChunk.addColorResource("gostcord_test_background", Color(0xFF100020))

        // Serialize and reparse: the IDs must still resolve after the table is
        // written out, including the release-build index adjustment.
        val patched = ArscUtil.readArsc(arsc.toByteArray())
        val patchedChunk = patched.getMainArscChunk()
        assertEquals(
            "res/mipmap-xxhdpi/gostcord_test_foreground.png",
            patchedChunk.getResourceFileName(foreground, xxhdpiConfig),
        )
        assertEquals(
            "res/mipmap-xxhdpi/gostcord_test_legacy.png",
            patchedChunk.getResourceFileName(ids.squareIcon, xxhdpiConfig),
        )
        assertEquals(
            "res/mipmap-xxhdpi/gostcord_test_legacy.png",
            patchedChunk.getResourceFileName(ids.roundIcon, xxhdpiConfig),
        )
        // The returned ids must actually name the resources that were added.
        assertEquals("gostcord_test_foreground", patchedChunk.getResourceName(foreground))
        assertEquals("gostcord_test_background", patchedChunk.getResourceName(background))

        // Verify the adaptive XML now references the new background/foreground.
        for (xmlPath in setOf(squareXml, roundXml)) {
            val patchedXml = AxmlUtil.patchAdaptiveIconXml(
                xmlBytes = readEntry(apk, xmlPath),
                backgroundColor = background,
                foregroundIcon = foreground,
            )

            val root = com.google.devrel.gmscore.tools.apk.arsc.BinaryResourceFile(patchedXml)
                .chunks.first() as XmlChunk

            val foregroundChunk = root.chunks.asList()
                .filterIsInstance<XmlStartElementChunk>()
                .first { it.getName() == "foreground" }
            val foregroundDrawable = foregroundChunk.attributes
                .first { it.name() == "drawable" }
            assertEquals(BinaryResourceValue.Type.REFERENCE, foregroundDrawable.typedValue().type())
            assertEquals(foreground.resourceId(), foregroundDrawable.typedValue().data())

            val backgroundChunk = root.chunks.asList()
                .filterIsInstance<XmlStartElementChunk>()
                .first { it.getName() == "background" }
            val backgroundDrawable = backgroundChunk.attributes
                .first { it.name() == "drawable" }
            assertEquals(BinaryResourceValue.Type.REFERENCE, backgroundDrawable.typedValue().type())
            assertEquals(background.resourceId(), backgroundDrawable.typedValue().data())
        }
    }

    private fun findApk(): File {
        val variant = if (BuildConfig.DEBUG) "debug" else "release"
        val dir = File("build/outputs/apk/$variant")
        val apk = dir.listFiles { f -> f.extension == "apk" }?.maxByOrNull { it.lastModified() }
        assertNotNull("Build the $variant APK first (assemble${variant.replaceFirstChar(Char::uppercase)})", apk)
        return apk!!
    }

    private fun readEntry(apk: File, name: String): ByteArray =
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry(name) ?: error("$name missing from ${apk.name}")
            zip.getInputStream(entry).use { it.readBytes() }
        }
}
