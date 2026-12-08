// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
// https://github.com/Aliucord/Manager/blob/main/app/src/main/kotlin/com/aliucord/manager/installer/util/ArscUtil.kt
package app.revenge.manager.installer.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.github.diamondminer88.zip.ZipReader
import com.google.devrel.gmscore.tools.apk.arsc.*
import java.io.File

object ArscUtil {
    /**
     * Parse `resources.arsc` from raw bytes.
     *
     * Kept separate from the APK-reading overload so the binary logic can be
     * exercised by host-side unit tests (the zip library used here ships an
     * Android-only native component).
     */
    fun readArsc(bytes: ByteArray): BinaryResourceFile {
        return try {
            BinaryResourceFile(bytes)
        } catch (t: Throwable) {
            throw Error("Failed to parse resources.arsc", t)
        }
    }

    /**
     * Read and parse `resources.arsc` from an APK.
     */
    fun readArsc(apk: File): BinaryResourceFile {
        val bytes = ZipReader(apk).use { it.openEntry("resources.arsc")?.read() }
            ?: error("APK missing resources.arsc")

        return readArsc(bytes)
    }

    /**
     * Get the only top-level chunk in an arsc file.
     */
    fun BinaryResourceFile.getMainArscChunk(): ResourceTableChunk {
        if (this.chunks.size > 1)
            error("More than 1 top level chunk in resources.arsc")

        return this.chunks.first() as? ResourceTableChunk
            ?: error("Invalid top-level resources.arsc chunk")
    }

    /**
     * Get a singular package chunk in an arsc file.
     */
    fun BinaryResourceFile.getPackageChunk(): PackageChunk {
        return this.getMainArscChunk().packages.singleOrNull()
            ?: error("resources.arsc must contain exactly 1 package chunk")
    }

    /**
     * Adds a new color resource to all configuration variants in an arsc package.
     *
     * @param name The new resource name.
     * @param color The value of the new color resource.
     * @return The resource ID of the newly added resource.
     */
    fun PackageChunk.addColorResource(
        name: String,
        color: Color,
    ): BinaryResourceIdentifier {
        return this.addResource(
            typeName = "color",
            resourceName = name,
            configurations = { true },
            valueType = BinaryResourceValue.Type.INT_COLOR_ARGB8,
            valueData = color.toArgb(),
        )
    }

    /**
     * Adds a new color resource to the matching configuration variants in an arsc package.
     *
     * @param typeName The type of the resource (ex: `mipmap`, `drawable`, etc.)
     * @param resourceName The new resource name.
     * @param configurations A predicate whether to add the value into a matching type chunk.
     * @param valueType The type of the resource value.
     * @param valueData The raw data of the resource value.
     * @return The resource ID of the newly added resource.
     */
    fun PackageChunk.addResource(
        typeName: String,
        resourceName: String,
        configurations: (BinaryResourceConfiguration) -> Boolean,
        valueType: BinaryResourceValue.Type,
        valueData: Int,
    ): BinaryResourceIdentifier {
        // Add a new resource entry to the "type spec chunk" and,
        // a new resource entry to all matching "type chunks"

        val specChunk = this.getTypeSpecChunk(typeName)
        val typeChunks = this.getTypeChunks(typeName)

        // Add a new string to the pool to be used as a key
        val resourceNameIdx = this.keyStringPool.addString(resourceName, /* deduplicate = */ true)

        // Add a new resource entry to the type spec chunk.
        // addResource returns the 0-based index of the new entry, which is
        // exactly the entry index encoded in the resource id. Do not adjust it
        // per build type: doing so makes the id point past the new entry.
        val resourceIdx = specChunk.addResource(/* flags = */ 0)

        for (typeChunk in typeChunks) {
            // If no matching config, add a null entry and try next chunk
            if (!configurations(typeChunk.configuration)) {
                typeChunk.addEntry(null)
                continue
            }

            val entry = TypeChunk.Entry(
                /* headerSize = */ 8,
                /* flags = */ 0,
                /* keyIndex = */ resourceNameIdx,
                /* value = */
                BinaryResourceValue(
                    /* type = */ valueType,
                    /* data = */ valueData,
                ),
                /* values = */ null, // not a complex resource
                /* parentEntry = */ 0, // not a complex resource
                /* parent = */ typeChunk,
            )

            typeChunk.addEntry(entry)
        }

        return BinaryResourceIdentifier.create(
            /* packageId = */ this.id,
            /* typeId = */ specChunk.id,
            /* entryId = */ resourceIdx,
        )
    }

    /**
     * In an arsc file, for a specific resource in a configuration, get it's value.
     *
     * @param resourceId The target resource id.
     * @param configurationName The target configuration variant of the resource. (ex: `anydpi-v26`, `xxhdpi`, `ldtrl-mpi`, etc.)
     * @return The string value of the resource, which should be a file path inside the apk.
     */
    fun ResourceTableChunk.getResourceFileName(
        resourceId: BinaryResourceIdentifier,
        configurationName: String,
    ): String {
        val packageChunk = this.packages.find { it.id == resourceId.packageId() }
            ?: error("Unable to find target resource")

        val typeChunk = packageChunk.getTypeChunks(resourceId.typeId())
            .find { it.configuration.toString() == configurationName }
            ?: error("Unable to find target resource")

        val entry = try {
            typeChunk.getEntry(resourceId.entryId())!!
        } catch (_: Throwable) {
            error("Unable to find target resource")
        }

        if (entry.isComplex || entry.value().type() != BinaryResourceValue.Type.STRING)
            error("Target resource value type is not STRING")

        val valueIdx = entry.value().data()
        val value = this.stringPool.getString(valueIdx)

        return value
    }

    /**
     * Resolve the resource name (entry key) for [resourceId] from any type chunk
     * that contains a non-null entry.
     */
    fun ResourceTableChunk.getResourceName(resourceId: BinaryResourceIdentifier): String {
        val packageChunk = this.packages.find { it.id == resourceId.packageId() }
            ?: error("Unable to find target package")

        for (typeChunk in packageChunk.getTypeChunks(resourceId.typeId())) {
            val entry = runCatching { typeChunk.getEntry(resourceId.entryId()) }.getOrNull() ?: continue
            if (!entry.isComplex) return entry.key()
        }

        error("Unable to find a non-complex entry for resource ${resourceId.resourceId()}")
    }

    /**
     * Add a new file-backed resource (for example a mipmap PNG) with a different
     * file path for each configuration.
     *
     * [fileNamesByConfig] keys are configuration names as returned by
     * [BinaryResourceConfiguration.toString] (for example `mdpi`, `xxhdpi`).
     * All other configurations receive a null entry, which keeps entry indices
     * aligned across type chunks.
     */
    fun PackageChunk.addFileResource(
        typeName: String,
        resourceName: String,
        fileNamesByConfig: Map<String, String>,
        stringPool: StringPoolChunk,
    ): BinaryResourceIdentifier {
        val specChunk = this.getTypeSpecChunk(typeName)
        val typeChunks = this.getTypeChunks(typeName)

        val resourceNameIdx = this.keyStringPool.addString(resourceName, /* deduplicate = */ true)
        val resourceIdx = specChunk.addResource(/* flags = */ 0)

        for (typeChunk in typeChunks) {
            val fileName = fileNamesByConfig[typeChunk.configuration.toString()]
            if (fileName == null) {
                typeChunk.addEntry(null)
                continue
            }

            val filePathIdx = stringPool.addString(fileName, /* deduplicate = */ true)
            val entry = TypeChunk.Entry(
                /* headerSize = */ 8,
                /* flags = */ 0,
                /* keyIndex = */ resourceNameIdx,
                /* value = */
                BinaryResourceValue(
                    /* type = */ BinaryResourceValue.Type.STRING,
                    /* data = */ filePathIdx,
                ),
                /* values = */ null,
                /* parentEntry = */ 0,
                /* parent = */ typeChunk,
            )
            typeChunk.addEntry(entry)
        }

        return BinaryResourceIdentifier.create(
            /* packageId = */ this.id,
            /* typeId = */ specChunk.id,
            /* entryId = */ resourceIdx,
        )
    }

    /**
     * Replace the file path of an existing file-backed resource in every
     * matching configuration. Adaptive-icon XML entries and other complex
     * entries are left untouched.
     */
    fun PackageChunk.replaceFileResource(
        resourceId: BinaryResourceIdentifier,
        fileNamesByConfig: Map<String, String>,
        stringPool: StringPoolChunk,
    ) {
        for (typeChunk in this.getTypeChunks(resourceId.typeId())) {
            val fileName = fileNamesByConfig[typeChunk.configuration.toString()] ?: continue
            val oldEntry = runCatching { typeChunk.getEntry(resourceId.entryId()) }.getOrNull() ?: continue
            if (oldEntry.isComplex) continue

            val filePathIdx = stringPool.addString(fileName, /* deduplicate = */ true)
            val entry = TypeChunk.Entry(
                /* headerSize = */ oldEntry.headerSize(),
                /* flags = */ oldEntry.flags(),
                /* keyIndex = */ oldEntry.keyIndex(),
                /* value = */
                BinaryResourceValue(
                    /* type = */ BinaryResourceValue.Type.STRING,
                    /* data = */ filePathIdx,
                ),
                /* values = */ null,
                /* parentEntry = */ 0,
                /* parent = */ typeChunk,
            )
            typeChunk.overrideEntry(resourceId.entryId(), entry)
        }
    }
}