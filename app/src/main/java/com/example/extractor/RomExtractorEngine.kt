package com.example.extractor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

/**
 * Coordinates ROM inspection and IMG extraction from SAF content URIs.
 * Handles:
 *  1) Modern A/B OTA ROM ZIPs containing payload.bin (fast random access when STORED, streaming fallback when DEFLATED)
 *  2) Standalone payload.bin files
 *  3) ZIP archives containing direct .img files (e.g., boot.img, vendor_boot.img, dtbo.img)
 */
class RomExtractorEngine(private val context: Context) {

    suspend fun inspectRom(uri: Uri): InspectedRom = withContext(Dispatchers.IO) {
        val (displayName, fileSize) = queryDisplayNameAndSize(uri)
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")

        if (pfd != null) {
            pfd.use { descriptor ->
                val channel = FileInputStream(descriptor.fileDescriptor).channel
                val channelSize = runCatching { channel.size() }.getOrDefault(0L)
                if (channelSize > 24L) {
                    val magic = String(Zip64IndexReader.readExact(channel, 0L, 4), StandardCharsets.US_ASCII)
                    if (magic == PayloadManifestParser.MAGIC) {
                        val manifest = PayloadManifestParser.parseFromRandomAccess { offset, len ->
                            Zip64IndexReader.readExact(channel, offset, len)
                        }
                        return@withContext InspectedRom(
                            displayName = displayName,
                            fileSizeBytes = channelSize,
                            format = RomSourceFormat.STANDALONE_PAYLOAD,
                            payloadEntryOffset = 0L,
                            payloadEntrySize = channelSize,
                            payloadIsStored = true,
                            metadata = RomMetadata(),
                            partitions = buildCandidatesFromManifest(manifest)
                        )
                    }

                    // Otherwise try reading as ZIP / ZIP64
                    val entries = Zip64IndexReader.readEntries(channel)
                    val metadata = parseMetadataFromZip(channel, entries)
                    val payloadEntry = entries.firstOrNull {
                        it.name.equals("payload.bin", ignoreCase = true) ||
                            it.name.endsWith("/payload.bin", ignoreCase = true)
                    }

                    if (payloadEntry != null) {
                        val isStored = payloadEntry.method == Zip64IndexReader.METHOD_STORED
                        if (isStored) {
                            val dataOffset = Zip64IndexReader.computeDataOffset(channel, payloadEntry)
                            val manifest = PayloadManifestParser.parseFromRandomAccess { offset, len ->
                                Zip64IndexReader.readExact(channel, dataOffset + offset, len)
                            }
                            return@withContext InspectedRom(
                                displayName = displayName,
                                fileSizeBytes = channelSize,
                                format = RomSourceFormat.PAYLOAD_IN_ZIP,
                                payloadEntryOffset = dataOffset,
                                payloadEntrySize = payloadEntry.uncompressedSize,
                                payloadIsStored = true,
                                metadata = metadata,
                                partitions = buildCandidatesFromManifest(manifest)
                            )
                        } else {
                            // DEFLATED payload.bin -> inspect manifest via ZipInputStream
                            val manifest = inspectDeflatedPayloadFromUri(uri)
                            return@withContext InspectedRom(
                                displayName = displayName,
                                fileSizeBytes = channelSize,
                                format = RomSourceFormat.PAYLOAD_IN_ZIP,
                                payloadEntryOffset = null,
                                payloadEntrySize = payloadEntry.uncompressedSize,
                                payloadIsStored = false,
                                metadata = metadata,
                                partitions = buildCandidatesFromManifest(manifest)
                            )
                        }
                    }

                    // Fallback: direct .img entries inside the ZIP
                    val directImgs = findDirectImgEntries(entries)
                    if (directImgs.isNotEmpty()) {
                        val candidates = directImgs.map { entry ->
                            val cleanName = entry.name.substringAfterLast('/').removeSuffix(".img").lowercase()
                            PartitionCandidate(
                                name = cleanName,
                                sizeBytes = entry.uncompressedSize.coerceAtLeast(0L),
                                operationCount = 1,
                                expectedSha256Hex = null,
                                isRedwoodCore = RedwoodPartitions.isCore(cleanName),
                                description = RedwoodPartitions.descriptionFor(cleanName)
                            )
                        }.sortedWith(partitionSortComparator())

                        return@withContext InspectedRom(
                            displayName = displayName,
                            fileSizeBytes = channelSize,
                            format = RomSourceFormat.DIRECT_IMG_ZIP,
                            metadata = metadata,
                            partitions = candidates,
                            directImgPaths = directImgs.associate { entry ->
                                val cleanName = entry.name.substringAfterLast('/').removeSuffix(".img").lowercase()
                                cleanName to entry.name
                            }
                        )
                    }

                    throw IOException(
                        "No se encontró payload.bin ni archivos .img compatibles dentro de este ZIP. " +
                            "Asegúrate de seleccionar el archivo completo de la Custom ROM."
                    )
                }
            }
        }

        // Pure streaming fallback (e.g., remote DocumentProvider without seekable FD)
        inspectViaStreaming(uri, displayName, fileSize)
    }

    suspend fun extractPartitions(
        uri: Uri,
        inspected: InspectedRom,
        selectedPartitions: List<String>,
        outputDir: File,
        onProgress: (ExtractionProgress) -> Unit
    ): List<ExtractedImageResult> = withContext(Dispatchers.IO) {
        if (selectedPartitions.isEmpty()) {
            throw IOException("Selecciona al menos una partición para extraer.")
        }
        outputDir.mkdirs()

        when (inspected.format) {
            RomSourceFormat.STANDALONE_PAYLOAD -> {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IOException("No se pudo abrir payload.bin")
                pfd.use { descriptor ->
                    val channel = FileInputStream(descriptor.fileDescriptor).channel
                    val manifest = PayloadManifestParser.parseFromRandomAccess { offset, len ->
                        Zip64IndexReader.readExact(channel, offset, len)
                    }
                    val source = PayloadPartitionExtractor.FileChannelBlobSource(channel, 0L)
                    PayloadPartitionExtractor.extractPartitionsRandomAccess(
                        manifest = manifest,
                        source = source,
                        partitionNames = selectedPartitions,
                        outputDir = outputDir,
                        onProgress = onProgress
                    )
                }
            }

            RomSourceFormat.PAYLOAD_IN_ZIP -> {
                val payloadOffset = inspected.payloadEntryOffset
                if (inspected.payloadIsStored && payloadOffset != null) {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw IOException("No se pudo abrir el archivo ZIP de la ROM")
                    pfd.use { descriptor ->
                        val channel = FileInputStream(descriptor.fileDescriptor).channel
                        val manifest = PayloadManifestParser.parseFromRandomAccess { offset, len ->
                            Zip64IndexReader.readExact(channel, payloadOffset + offset, len)
                        }
                        val source = PayloadPartitionExtractor.FileChannelBlobSource(channel, payloadOffset)
                        PayloadPartitionExtractor.extractPartitionsRandomAccess(
                            manifest = manifest,
                            source = source,
                            partitionNames = selectedPartitions,
                            outputDir = outputDir,
                            onProgress = onProgress
                        )
                    }
                } else {
                    extractDeflatedPayloadViaZipStream(uri, selectedPartitions, outputDir, onProgress)
                }
            }

            RomSourceFormat.DIRECT_IMG_ZIP -> {
                extractDirectImgsFromZip(uri, inspected, selectedPartitions, outputDir, onProgress)
            }
        }
    }

    private suspend fun extractDeflatedPayloadViaZipStream(
        uri: Uri,
        selectedPartitions: List<String>,
        outputDir: File,
        onProgress: (ExtractionProgress) -> Unit
    ): List<ExtractedImageResult> {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("No se pudo abrir el stream del archivo ZIP.")
        stream.use { input ->
            ZipInputStream(input).use { zis ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zis.nextEntry ?: break
                    if (entry.name.equals("payload.bin", ignoreCase = true) ||
                        entry.name.endsWith("/payload.bin", ignoreCase = true)
                    ) {
                        val manifest = PayloadManifestParser.parseFromInputStream(zis)
                        return PayloadPartitionExtractor.extractPartitionsSequential(
                            manifest = manifest,
                            payloadDataStream = zis,
                            partitionNames = selectedPartitions,
                            outputDir = outputDir,
                            onProgress = onProgress
                        )
                    }
                }
            }
        }
        throw IOException("No se encontró payload.bin dentro del archivo ZIP.")
    }

    private suspend fun extractDirectImgsFromZip(
        uri: Uri,
        inspected: InspectedRom,
        selectedPartitions: List<String>,
        outputDir: File,
        onProgress: (ExtractionProgress) -> Unit
    ): List<ExtractedImageResult> {
        val targetPaths = selectedPartitions.mapNotNull { part ->
            inspected.directImgPaths[part]?.let { path -> path to part }
        }.toMap()
        val results = mutableListOf<ExtractedImageResult>()
        val total = targetPaths.size.coerceAtLeast(1)

        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("No se pudo abrir el ZIP.")
        stream.use { input ->
            ZipInputStream(input).use { zis ->
                val buffer = ByteArray(64 * 1024)
                while (results.size < targetPaths.size) {
                    currentCoroutineContext().ensureActive()
                    val entry = zis.nextEntry ?: break
                    val partName = targetPaths[entry.name] ?: continue
                    val idx = results.size
                    onProgress(
                        ExtractionProgress(
                            currentPartition = partName,
                            currentPartitionIndex = idx,
                            totalPartitions = total,
                            partitionFraction = 0.2f,
                            overallFraction = idx.toFloat() / total.toFloat(),
                            statusMessage = "Extrayendo $partName.img desde el ZIP…"
                        )
                    )
                    val outFile = File(outputDir, "$partName.img")
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            fos.write(buffer, 0, read)
                        }
                    }
                    val sha = PayloadPartitionExtractor.computeSha256Hex(outFile)
                    results.add(
                        ExtractedImageResult(
                            partitionName = partName,
                            fileName = outFile.name,
                            localFilePath = outFile.absolutePath,
                            sizeBytes = outFile.length(),
                            sha256Hex = sha,
                            sha256Verified = null
                        )
                    )
                }
            }
        }
        return results
    }

    private fun inspectDeflatedPayloadFromUri(uri: Uri): PayloadManifestParser.ParsedPayloadManifest {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("No se pudo abrir el ZIP para inspeccionar payload.bin")
        stream.use { input ->
            ZipInputStream(input).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name.equals("payload.bin", ignoreCase = true) ||
                        entry.name.endsWith("/payload.bin", ignoreCase = true)
                    ) {
                        return PayloadManifestParser.parseFromInputStream(zis)
                    }
                }
            }
        }
        throw IOException("No se encontró payload.bin dentro del archivo.")
    }

    private fun inspectViaStreaming(uri: Uri, displayName: String, fileSize: Long): InspectedRom {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("No se pudo abrir el archivo seleccionado.")
        stream.use { input ->
            val markable = input.buffered(64 * 1024)
            markable.mark(16)
            val magicBytes = ByteArray(4)
            val read = markable.read(magicBytes)
            markable.reset()
            if (read == 4 && String(magicBytes, StandardCharsets.US_ASCII) == PayloadManifestParser.MAGIC) {
                val manifest = PayloadManifestParser.parseFromInputStream(markable)
                return InspectedRom(
                    displayName = displayName,
                    fileSizeBytes = fileSize,
                    format = RomSourceFormat.STANDALONE_PAYLOAD,
                    payloadIsStored = false,
                    partitions = buildCandidatesFromManifest(manifest)
                )
            }

            ZipInputStream(markable).use { zis ->
                var metadata = RomMetadata()
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name.equals("META-INF/com/android/metadata", ignoreCase = true)) {
                        metadata = parseMetadataText(zis.readBytes().toString(StandardCharsets.UTF_8))
                    } else if (entry.name.equals("payload.bin", ignoreCase = true) ||
                        entry.name.endsWith("/payload.bin", ignoreCase = true)
                    ) {
                        val manifest = PayloadManifestParser.parseFromInputStream(zis)
                        return InspectedRom(
                            displayName = displayName,
                            fileSizeBytes = fileSize,
                            format = RomSourceFormat.PAYLOAD_IN_ZIP,
                            payloadIsStored = false,
                            metadata = metadata,
                            partitions = buildCandidatesFromManifest(manifest)
                        )
                    }
                }
            }
        }
        throw IOException("No se encontró payload.bin en el archivo seleccionado.")
    }

    private fun parseMetadataFromZip(
        channel: java.nio.channels.FileChannel,
        entries: List<Zip64IndexReader.ZipEntryRecord>
    ): RomMetadata {
        val metaEntry = entries.firstOrNull {
            it.name.equals("META-INF/com/android/metadata", ignoreCase = true)
        } ?: return RomMetadata()
        val bytes = Zip64IndexReader.readSmallEntryBytes(channel, metaEntry) ?: return RomMetadata()
        return parseMetadataText(String(bytes, StandardCharsets.UTF_8))
    }

    private fun parseMetadataText(text: String): RomMetadata {
        val props = mutableMapOf<String, String>()
        text.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                props[key] = value
            }
        }
        return RomMetadata(
            preDevice = props["pre-device"],
            postBuild = props["post-build"],
            securityPatch = props["post-security-patch-level"],
            otaType = props["ota-type"]
        )
    }

    private fun findDirectImgEntries(
        entries: List<Zip64IndexReader.ZipEntryRecord>
    ): List<Zip64IndexReader.ZipEntryRecord> {
        val wanted = (RedwoodPartitions.CORE_ORDER + RedwoodPartitions.EXTRA_RECOMMENDED).toSet()
        return entries.filter { entry ->
            if (!entry.name.endsWith(".img", ignoreCase = true)) return@filter false
            val base = entry.name.substringAfterLast('/').removeSuffix(".img").lowercase()
            base in wanted
        }.distinctBy { it.name.substringAfterLast('/').lowercase() }
    }

    private fun buildCandidatesFromManifest(
        manifest: PayloadManifestParser.ParsedPayloadManifest
    ): List<PartitionCandidate> {
        return manifest.partitions.map { part ->
            PartitionCandidate(
                name = part.partitionName,
                sizeBytes = part.resolvedSizeBytes(manifest.blockSize),
                operationCount = part.operations.size,
                expectedSha256Hex = part.newPartitionInfo?.hash?.toHexString(),
                isRedwoodCore = RedwoodPartitions.isCore(part.partitionName),
                description = RedwoodPartitions.descriptionFor(part.partitionName)
            )
        }.sortedWith(partitionSortComparator())
    }

    private fun partitionSortComparator(): Comparator<PartitionCandidate> = Comparator { a, b ->
        val aCoreIdx = RedwoodPartitions.CORE_ORDER.indexOf(a.name).let { if (it >= 0) it else 100 }
        val bCoreIdx = RedwoodPartitions.CORE_ORDER.indexOf(b.name).let { if (it >= 0) it else 100 }
        if (aCoreIdx != bCoreIdx) return@Comparator aCoreIdx.compareTo(bCoreIdx)

        val aExtraIdx = RedwoodPartitions.EXTRA_RECOMMENDED.indexOf(a.name).let { if (it >= 0) it else 100 }
        val bExtraIdx = RedwoodPartitions.EXTRA_RECOMMENDED.indexOf(b.name).let { if (it >= 0) it else 100 }
        if (aExtraIdx != bExtraIdx) return@Comparator aExtraIdx.compareTo(bExtraIdx)

        a.name.compareTo(b.name)
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "custom_rom.zip"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }
}
