package com.example.extractor

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin parser for Android A/B OTA payload.bin (CrAU v2 format)
 * and its embedded Protocol Buffers DeltaArchiveManifest (update_metadata.proto).
 */
object PayloadManifestParser {

    const val MAGIC = "CrAU"

    enum class OperationType(val code: Int) {
        REPLACE(0),
        REPLACE_BZ(1),
        ZERO(6),
        DISCARD(7),
        REPLACE_XZ(8),
        ZSTD(14),
        UNSUPPORTED(-1);

        companion object {
            fun fromCode(code: Int): OperationType =
                entries.firstOrNull { it.code == code } ?: UNSUPPORTED
        }
    }

    data class Extent(
        val startBlock: Long,
        val numBlocks: Long
    )

    data class InstallOperation(
        val type: OperationType,
        val rawTypeCode: Int,
        val dataOffset: Long,
        val dataLength: Long,
        val dstExtents: List<Extent>,
        val dataSha256Hash: ByteArray? = null
    )

    data class PartitionInfo(
        val size: Long,
        val hash: ByteArray?
    )

    data class PartitionUpdate(
        val partitionName: String,
        val newPartitionInfo: PartitionInfo?,
        val operations: List<InstallOperation>
    ) {
        fun resolvedSizeBytes(blockSize: Int): Long {
            val infoSize = newPartitionInfo?.size
            if (infoSize != null && infoSize > 0L) return infoSize
            var maxEndBlock = 0L
            for (op in operations) {
                for (ext in op.dstExtents) {
                    val end = ext.startBlock + ext.numBlocks
                    if (end > maxEndBlock) maxEndBlock = end
                }
            }
            return maxEndBlock * blockSize.toLong()
        }
    }

    data class ParsedPayloadManifest(
        val version: Long,
        val blockSize: Int,
        val dataBlobOffset: Long,
        val partitions: List<PartitionUpdate>
    )

    fun parseFromInputStream(input: InputStream): ParsedPayloadManifest {
        val header = readFully(input, 24)
        val magic = String(header, 0, 4, StandardCharsets.US_ASCII)
        if (magic != MAGIC) {
            throw IOException("Firma inválida en payload.bin (esperado CrAU, encontrado '$magic').")
        }

        val headerBuf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val version = headerBuf.getLong(4)
        if (version != 2L) {
            throw IOException("Versión de payload.bin no soportada: $version (se esperaba v2).")
        }
        val manifestSize = headerBuf.getLong(12)
        val metadataSigSize = headerBuf.getInt(20).toLong() and 0xFFFFFFFFL

        if (manifestSize <= 0L || manifestSize > 64L * 1024 * 1024) {
            throw IOException("Tamaño de manifiesto inválido: $manifestSize bytes.")
        }

        val manifestBytes = readFully(input, manifestSize.toInt())
        if (metadataSigSize > 0L) {
            skipFully(input, metadataSigSize)
        }

        val dataBlobOffset = 24L + manifestSize + metadataSigSize
        return decodeDeltaArchiveManifest(version, dataBlobOffset, manifestBytes)
    }

    fun parseFromRandomAccess(readAt: (offset: Long, length: Int) -> ByteArray): ParsedPayloadManifest {
        val header = readAt(0L, 24)
        val magic = String(header, 0, 4, StandardCharsets.US_ASCII)
        if (magic != MAGIC) {
            throw IOException("Firma inválida en payload.bin (esperado CrAU, encontrado '$magic').")
        }

        val headerBuf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val version = headerBuf.getLong(4)
        if (version != 2L) {
            throw IOException("Versión de payload.bin no soportada: $version (se esperaba v2).")
        }
        val manifestSize = headerBuf.getLong(12)
        val metadataSigSize = headerBuf.getInt(20).toLong() and 0xFFFFFFFFL

        if (manifestSize <= 0L || manifestSize > 64L * 1024 * 1024) {
            throw IOException("Tamaño de manifiesto inválido: $manifestSize bytes.")
        }

        val manifestBytes = readAt(24L, manifestSize.toInt())
        val dataBlobOffset = 24L + manifestSize + metadataSigSize
        return decodeDeltaArchiveManifest(version, dataBlobOffset, manifestBytes)
    }

    private fun decodeDeltaArchiveManifest(
        version: Long,
        dataBlobOffset: Long,
        bytes: ByteArray
    ): ParsedPayloadManifest {
        val reader = ProtoWireReader(bytes, 0, bytes.size)
        var blockSize = 4096
        val partitions = mutableListOf<PartitionUpdate>()

        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()

            when {
                fieldNumber == 3 && wireType == 0 -> {
                    blockSize = reader.readVarint().toInt().coerceAtLeast(512)
                }
                fieldNumber == 13 && wireType == 2 -> {
                    val sub = reader.readSubMessage()
                    parsePartitionUpdate(sub)?.let { partitions.add(it) }
                }
                else -> reader.skipField(wireType)
            }
        }

        return ParsedPayloadManifest(
            version = version,
            blockSize = blockSize,
            dataBlobOffset = dataBlobOffset,
            partitions = partitions
        )
    }

    private fun parsePartitionUpdate(reader: ProtoWireReader): PartitionUpdate? {
        var name = ""
        var newInfo: PartitionInfo? = null
        val operations = mutableListOf<InstallOperation>()

        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()

            when {
                fieldNumber == 1 && wireType == 2 -> {
                    name = reader.readString()
                }
                fieldNumber == 7 && wireType == 2 -> {
                    newInfo = parsePartitionInfo(reader.readSubMessage())
                }
                fieldNumber == 8 && wireType == 2 -> {
                    operations.add(parseInstallOperation(reader.readSubMessage()))
                }
                else -> reader.skipField(wireType)
            }
        }
        if (name.isEmpty()) return null
        return PartitionUpdate(
            partitionName = name,
            newPartitionInfo = newInfo,
            operations = operations
        )
    }

    private fun parsePartitionInfo(reader: ProtoWireReader): PartitionInfo {
        var size = 0L
        var hash: ByteArray? = null
        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when {
                fieldNumber == 1 && wireType == 0 -> size = reader.readVarint()
                fieldNumber == 2 && wireType == 2 -> hash = reader.readBytes()
                else -> reader.skipField(wireType)
            }
        }
        return PartitionInfo(size = size, hash = hash)
    }

    private fun parseInstallOperation(reader: ProtoWireReader): InstallOperation {
        var rawType = 0
        var dataOffset = 0L
        var dataLength = 0L
        val dstExtents = mutableListOf<Extent>()
        var dataHash: ByteArray? = null

        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when {
                fieldNumber == 1 && wireType == 0 -> rawType = reader.readVarint().toInt()
                fieldNumber == 2 && wireType == 0 -> dataOffset = reader.readVarint()
                fieldNumber == 3 && wireType == 0 -> dataLength = reader.readVarint()
                fieldNumber == 6 && wireType == 2 -> dstExtents.add(parseExtent(reader.readSubMessage()))
                fieldNumber == 7 && wireType == 2 -> dataHash = reader.readBytes()
                else -> reader.skipField(wireType)
            }
        }

        return InstallOperation(
            type = OperationType.fromCode(rawType),
            rawTypeCode = rawType,
            dataOffset = dataOffset,
            dataLength = dataLength,
            dstExtents = dstExtents,
            dataSha256Hash = dataHash
        )
    }

    private fun parseExtent(reader: ProtoWireReader): Extent {
        var startBlock = 0L
        var numBlocks = 0L
        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when {
                fieldNumber == 1 && wireType == 0 -> startBlock = reader.readVarint()
                fieldNumber == 2 && wireType == 0 -> numBlocks = reader.readVarint()
                else -> reader.skipField(wireType)
            }
        }
        return Extent(startBlock = startBlock, numBlocks = numBlocks)
    }

    private class ProtoWireReader(
        private val data: ByteArray,
        private var pos: Int,
        private val end: Int
    ) {
        fun hasRemaining(): Boolean = pos < end

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (pos >= end) throw IOException("Varint truncado en manifiesto protobuf.")
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            throw IOException("Varint malformado en manifiesto protobuf.")
        }

        fun readBytes(): ByteArray {
            val len = readVarint().toInt()
            if (len < 0 || pos + len > end) {
                throw IOException("Campo bytes truncado en manifiesto protobuf.")
            }
            val copy = data.copyOfRange(pos, pos + len)
            pos += len
            return copy
        }

        fun readString(): String {
            val len = readVarint().toInt()
            if (len < 0 || pos + len > end) {
                throw IOException("Campo string truncado en manifiesto protobuf.")
            }
            val str = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            return str
        }

        fun readSubMessage(): ProtoWireReader {
            val len = readVarint().toInt()
            if (len < 0 || pos + len > end) {
                throw IOException("Submensaje truncado en manifiesto protobuf.")
            }
            val sub = ProtoWireReader(data, pos, pos + len)
            pos += len
            return sub
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> skipBytes(8)
                2 -> {
                    val len = readVarint().toInt()
                    skipBytes(len)
                }
                5 -> skipBytes(4)
                else -> throw IOException("Tipo protobuf desconocido: $wireType")
            }
        }

        private fun skipBytes(count: Int) {
            if (count < 0 || pos + count > end) {
                throw IOException("Salto fuera de límites en manifiesto protobuf.")
            }
            pos += count
        }
    }

    private fun readFully(input: InputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read < 0) throw IOException("Fin inesperado leyendo payload.bin")
            offset += read
        }
        return out
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(8192)
        while (remaining > 0L) {
            val toRead = minOf(remaining, scratch.size.toLong()).toInt()
            val read = input.read(scratch, 0, toRead)
            if (read < 0) throw IOException("Fin inesperado saltando firma de payload.bin")
            remaining -= read
        }
    }
}

fun ByteArray.toHexString(): String {
    val hexChars = CharArray(size * 2)
    val digits = "0123456789abcdef"
    for (i in indices) {
        val v = this[i].toInt() and 0xFF
        hexChars[i * 2] = digits[v ushr 4]
        hexChars[i * 2 + 1] = digits[v and 0x0F]
    }
    return String(hexChars)
}
