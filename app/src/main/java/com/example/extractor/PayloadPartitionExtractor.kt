package com.example.extractor

import com.github.luben.zstd.ZstdInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * Extracts individual partitions (boot.img, vendor_boot.img, dtbo.img, etc.)
 * from a parsed payload.bin manifest using either fast random access or streaming.
 */
object PayloadPartitionExtractor {

    interface RandomBlobSource {
        fun openSlice(offsetFromPayloadStart: Long, length: Long): InputStream
    }

    class FileChannelBlobSource(
        private val channel: FileChannel,
        private val payloadBaseOffset: Long
    ) : RandomBlobSource {
        override fun openSlice(offsetFromPayloadStart: Long, length: Long): InputStream {
            return ChannelBoundedInputStream(
                channel = channel,
                startOffset = payloadBaseOffset + offsetFromPayloadStart,
                length = length
            )
        }
    }

    /**
     * Extracts selected partitions via fast random access (seeks directly to each operation blob).
     */
    suspend fun extractPartitionsRandomAccess(
        manifest: PayloadManifestParser.ParsedPayloadManifest,
        source: RandomBlobSource,
        partitionNames: List<String>,
        outputDir: File,
        onProgress: (ExtractionProgress) -> Unit
    ): List<ExtractedImageResult> {
        outputDir.mkdirs()
        val results = mutableListOf<ExtractedImageResult>()
        val targetUpdates = partitionNames.mapNotNull { name ->
            manifest.partitions.firstOrNull { it.partitionName == name }
        }
        val total = targetUpdates.size.coerceAtLeast(1)

        targetUpdates.forEachIndexed { index, partition ->
            currentCoroutineContext().ensureActive()
            val outFile = File(outputDir, "${partition.partitionName}.img")
            if (outFile.exists()) outFile.delete()

            val resolvedSize = partition.resolvedSizeBytes(manifest.blockSize)
            val totalOps = partition.operations.size.coerceAtLeast(1)

            onProgress(
                ExtractionProgress(
                    currentPartition = partition.partitionName,
                    currentPartitionIndex = index,
                    totalPartitions = total,
                    partitionFraction = 0f,
                    overallFraction = index.toFloat() / total.toFloat(),
                    statusMessage = "Extrayendo ${partition.partitionName}.img…"
                )
            )

            RandomAccessFile(outFile, "rw").use { raf ->
                if (resolvedSize > 0L) {
                    raf.setLength(resolvedSize)
                }

                partition.operations.forEachIndexed { opIndex, op ->
                    currentCoroutineContext().ensureActive()
                    applyOperationFromRandomAccess(
                        raf = raf,
                        op = op,
                        blockSize = manifest.blockSize,
                        dataBlobOffset = manifest.dataBlobOffset,
                        source = source
                    )
                    val partFrac = (opIndex + 1).toFloat() / totalOps.toFloat()
                    val overallFrac = (index + partFrac * 0.9f) / total.toFloat()
                    if (opIndex % 4 == 0 || opIndex == totalOps - 1) {
                        onProgress(
                            ExtractionProgress(
                                currentPartition = partition.partitionName,
                                currentPartitionIndex = index,
                                totalPartitions = total,
                                partitionFraction = partFrac * 0.9f,
                                overallFraction = overallFrac.coerceIn(0f, 0.99f),
                                statusMessage = "${partition.partitionName}.img • bloque ${opIndex + 1}/$totalOps (${op.type.name})"
                            )
                        )
                    }
                }

                if (resolvedSize > 0L) {
                    raf.setLength(resolvedSize)
                }
            }

            onProgress(
                ExtractionProgress(
                    currentPartition = partition.partitionName,
                    currentPartitionIndex = index,
                    totalPartitions = total,
                    partitionFraction = 0.95f,
                    overallFraction = ((index + 0.95f) / total.toFloat()).coerceIn(0f, 0.99f),
                    statusMessage = "Verificando SHA-256 de ${partition.partitionName}.img…"
                )
            )

            val actualHash = computeSha256Hex(outFile)
            val expectedHash = partition.newPartitionInfo?.hash?.toHexString()
            val verified = expectedHash?.let { it.equals(actualHash, ignoreCase = true) }

            results.add(
                ExtractedImageResult(
                    partitionName = partition.partitionName,
                    fileName = outFile.name,
                    localFilePath = outFile.absolutePath,
                    sizeBytes = outFile.length(),
                    sha256Hex = actualHash,
                    sha256Verified = verified
                )
            )
        }

        return results
    }

    /**
     * Fallback sequential extractor when payload.bin is DEFLATED inside a ZIP or non-seekable.
     * Sorts all needed operations across the target partitions by dataOffset and streams through once.
     */
    suspend fun extractPartitionsSequential(
        manifest: PayloadManifestParser.ParsedPayloadManifest,
        payloadDataStream: InputStream,
        partitionNames: List<String>,
        outputDir: File,
        onProgress: (ExtractionProgress) -> Unit
    ): List<ExtractedImageResult> {
        outputDir.mkdirs()
        val targetUpdates = partitionNames.mapNotNull { name ->
            manifest.partitions.firstOrNull { it.partitionName == name }
        }
        val filesByPartition = mutableMapOf<String, File>()
        val rafsByPartition = mutableMapOf<String, RandomAccessFile>()

        data class ScheduledOp(
            val partitionName: String,
            val op: PayloadManifestParser.InstallOperation
        )

        try {
            val zeroOps = mutableListOf<ScheduledOp>()
            val blobOps = mutableListOf<ScheduledOp>()

            for (partition in targetUpdates) {
                val outFile = File(outputDir, "${partition.partitionName}.img")
                if (outFile.exists()) outFile.delete()
                val raf = RandomAccessFile(outFile, "rw")
                val size = partition.resolvedSizeBytes(manifest.blockSize)
                if (size > 0L) raf.setLength(size)
                filesByPartition[partition.partitionName] = outFile
                rafsByPartition[partition.partitionName] = raf

                for (op in partition.operations) {
                    if (op.type == PayloadManifestParser.OperationType.ZERO ||
                        op.type == PayloadManifestParser.OperationType.DISCARD ||
                        op.dataLength == 0L
                    ) {
                        zeroOps.add(ScheduledOp(partition.partitionName, op))
                    } else {
                        blobOps.add(ScheduledOp(partition.partitionName, op))
                    }
                }
            }

            // Apply zero/discard ops immediately
            for (item in zeroOps) {
                currentCoroutineContext().ensureActive()
                val raf = rafsByPartition.getValue(item.partitionName)
                writeZeroExtents(raf, item.op.dstExtents, manifest.blockSize)
            }

            // Sort data ops by ascending dataOffset for single forward pass
            blobOps.sortBy { it.op.dataOffset }
            var streamCursor = 0L
            val totalOps = blobOps.size.coerceAtLeast(1)

            blobOps.forEachIndexed { idx, item ->
                currentCoroutineContext().ensureActive()
                val op = item.op
                if (op.dataOffset < streamCursor) {
                    throw IOException("Operación fuera de orden en modo secuencial (${item.partitionName}).")
                }
                val skipBytes = op.dataOffset - streamCursor
                if (skipBytes > 0L) {
                    skipFully(payloadDataStream, skipBytes)
                    streamCursor += skipBytes
                }

                val bounded = LimitedInputStream(payloadDataStream, op.dataLength)
                val raf = rafsByPartition.getValue(item.partitionName)
                decodeAndWriteOperation(raf, op, manifest.blockSize, bounded)
                // Ensure any trailing unread bytes in bounded slice are consumed
                val leftover = bounded.remaining()
                if (leftover > 0L) {
                    skipFully(payloadDataStream, leftover)
                }
                streamCursor += op.dataLength

                if (idx % 4 == 0 || idx == totalOps - 1) {
                    val frac = (idx + 1).toFloat() / totalOps.toFloat()
                    onProgress(
                        ExtractionProgress(
                            currentPartition = item.partitionName,
                            currentPartitionIndex = targetUpdates.indexOfFirst { it.partitionName == item.partitionName }.coerceAtLeast(0),
                            totalPartitions = targetUpdates.size.coerceAtLeast(1),
                            partitionFraction = frac,
                            overallFraction = (frac * 0.92f).coerceIn(0f, 0.95f),
                            statusMessage = "Extrayendo ${item.partitionName}.img (modo streaming ${idx + 1}/$totalOps)…"
                        )
                    )
                }
            }

            for (partition in targetUpdates) {
                val raf = rafsByPartition.getValue(partition.partitionName)
                val size = partition.resolvedSizeBytes(manifest.blockSize)
                if (size > 0L) raf.setLength(size)
            }
        } finally {
            rafsByPartition.values.forEach { runCatching { it.close() } }
        }

        val results = mutableListOf<ExtractedImageResult>()
        for (partition in targetUpdates) {
            currentCoroutineContext().ensureActive()
            val file = filesByPartition.getValue(partition.partitionName)
            val actualHash = computeSha256Hex(file)
            val expectedHash = partition.newPartitionInfo?.hash?.toHexString()
            val verified = expectedHash?.let { it.equals(actualHash, ignoreCase = true) }
            results.add(
                ExtractedImageResult(
                    partitionName = partition.partitionName,
                    fileName = file.name,
                    localFilePath = file.absolutePath,
                    sizeBytes = file.length(),
                    sha256Hex = actualHash,
                    sha256Verified = verified
                )
            )
        }
        return results
    }

    private fun applyOperationFromRandomAccess(
        raf: RandomAccessFile,
        op: PayloadManifestParser.InstallOperation,
        blockSize: Int,
        dataBlobOffset: Long,
        source: RandomBlobSource
    ) {
        when (op.type) {
            PayloadManifestParser.OperationType.ZERO,
            PayloadManifestParser.OperationType.DISCARD -> {
                writeZeroExtents(raf, op.dstExtents, blockSize)
            }
            PayloadManifestParser.OperationType.REPLACE,
            PayloadManifestParser.OperationType.REPLACE_BZ,
            PayloadManifestParser.OperationType.REPLACE_XZ,
            PayloadManifestParser.OperationType.ZSTD -> {
                source.openSlice(dataBlobOffset + op.dataOffset, op.dataLength).use { rawStream ->
                    decodeAndWriteOperation(raf, op, blockSize, rawStream)
                }
            }
            PayloadManifestParser.OperationType.UNSUPPORTED -> {
                throw IOException(
                    "Tipo de operación OTA no soportado (código ${op.rawTypeCode}). " +
                        "Esta ROM podría ser una actualización incremental (delta) en lugar de una ROM completa."
                )
            }
        }
    }

    private fun decodeAndWriteOperation(
        raf: RandomAccessFile,
        op: PayloadManifestParser.InstallOperation,
        blockSize: Int,
        rawStream: InputStream
    ) {
        val decodedStream: InputStream = when (op.type) {
            PayloadManifestParser.OperationType.REPLACE -> rawStream
            PayloadManifestParser.OperationType.REPLACE_XZ -> XZInputStream(rawStream)
            PayloadManifestParser.OperationType.REPLACE_BZ -> BZip2CompressorInputStream(rawStream)
            PayloadManifestParser.OperationType.ZSTD -> {
                try {
                    ZstdInputStream(rawStream)
                } catch (e: Throwable) {
                    throw IOException("Error inicializando descompresor ZSTD: ${e.message}", e)
                }
            }
            else -> throw IOException("Operación no soportada: ${op.rawTypeCode}")
        }

        val buffer = ByteArray(64 * 1024)
        for (extent in op.dstExtents) {
            var remaining = extent.numBlocks * blockSize.toLong()
            raf.seek(extent.startBlock * blockSize.toLong())
            while (remaining > 0L) {
                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                val read = decodedStream.read(buffer, 0, toRead)
                if (read <= 0) break
                raf.write(buffer, 0, read)
                remaining -= read
            }
            // Pad remaining bytes in extent with zeroes if compressed stream was shorter than block boundary
            if (remaining > 0L) {
                val zeroBuf = ByteArray(minOf(remaining, 16384L).toInt())
                while (remaining > 0L) {
                    val chunk = minOf(remaining, zeroBuf.size.toLong()).toInt()
                    raf.write(zeroBuf, 0, chunk)
                    remaining -= chunk
                }
            }
        }
        if (decodedStream !== rawStream) {
            runCatching { decodedStream.close() }
        }
    }

    private fun writeZeroExtents(
        raf: RandomAccessFile,
        extents: List<PayloadManifestParser.Extent>,
        blockSize: Int
    ) {
        val zeroChunk = ByteArray(32 * 1024)
        for (extent in extents) {
            var remaining = extent.numBlocks * blockSize.toLong()
            raf.seek(extent.startBlock * blockSize.toLong())
            while (remaining > 0L) {
                val toWrite = minOf(remaining, zeroChunk.size.toLong()).toInt()
                raf.write(zeroChunk, 0, toWrite)
                remaining -= toWrite
            }
        }
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHexString()
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(32 * 1024)
        while (remaining > 0L) {
            val toRead = minOf(remaining, scratch.size.toLong()).toInt()
            val read = input.read(scratch, 0, toRead)
            if (read < 0) throw IOException("Fin inesperado durante streaming de payload.bin")
            remaining -= read
        }
    }

    private class ChannelBoundedInputStream(
        private val channel: FileChannel,
        private val startOffset: Long,
        private val length: Long
    ) : InputStream() {
        private var position = 0L

        override fun read(): Int {
            val one = ByteArray(1)
            val count = read(one, 0, 1)
            return if (count <= 0) -1 else (one[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (position >= length) return -1
            val toRead = minOf(len.toLong(), length - position).toInt()
            val buf = ByteBuffer.wrap(b, off, toRead)
            val read = channel.read(buf, startOffset + position)
            if (read > 0) position += read
            return read
        }
    }

    private class LimitedInputStream(
        private val delegate: InputStream,
        private var left: Long
    ) : InputStream() {
        fun remaining(): Long = left

        override fun read(): Int {
            if (left <= 0L) return -1
            val v = delegate.read()
            if (v >= 0) left--
            return v
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0L) return -1
            val toRead = minOf(len.toLong(), left).toInt()
            val read = delegate.read(b, off, toRead)
            if (read > 0) left -= read
            return read
        }
    }
}
