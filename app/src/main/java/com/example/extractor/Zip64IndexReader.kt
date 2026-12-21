package com.example.extractor

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/**
 * Lightweight random-access ZIP / ZIP64 central directory reader.
 * Allows inspecting 2GB–4GB+ Custom ROM ZIPs in milliseconds without unpacking,
 * and seeking directly to STORED payload.bin data offsets.
 */
object Zip64IndexReader {

    private const val EOCD_SIGNATURE = 0x06054b50
    private const val ZIP64_EOCD_LOCATOR_SIG = 0x07064b50
    private const val ZIP64_EOCD_SIG = 0x06064b50
    private const val CENTRAL_DIR_SIG = 0x02014b50
    private const val LOCAL_HEADER_SIG = 0x04034b50

    const val METHOD_STORED = 0
    const val METHOD_DEFLATED = 8

    data class ZipEntryRecord(
        val name: String,
        val method: Int,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val localHeaderOffset: Long
    )

    fun readEntries(channel: FileChannel): List<ZipEntryRecord> {
        val fileSize = channel.size()
        if (fileSize < 22) {
            throw IOException("Archivo ZIP demasiado pequeño o inválido.")
        }

        val searchLen = minOf(fileSize, 65_557L).toInt()
        val tailOffset = fileSize - searchLen
        val tailBytes = readExact(channel, tailOffset, searchLen)
        val tailBuf = ByteBuffer.wrap(tailBytes).order(ByteOrder.LITTLE_ENDIAN)

        var eocdPosInTail = -1
        for (i in searchLen - 22 downTo 0) {
            if (tailBuf.getInt(i) == EOCD_SIGNATURE) {
                val commentLen = tailBuf.getShort(i + 20).toInt() and 0xFFFF
                if (i + 22 + commentLen == searchLen) {
                    eocdPosInTail = i
                    break
                }
            }
        }
        if (eocdPosInTail < 0) {
            throw IOException("No se encontró el directorio central ZIP.")
        }

        val eocdFileOffset = tailOffset + eocdPosInTail
        var cdEntryCount = (tailBuf.getShort(eocdPosInTail + 10).toInt() and 0xFFFF).toLong()
        var cdSize = tailBuf.getInt(eocdPosInTail + 12).toLong() and 0xFFFFFFFFL
        var cdOffset = tailBuf.getInt(eocdPosInTail + 16).toLong() and 0xFFFFFFFFL

        // Check for ZIP64 End of Central Directory Locator right before EOCD
        if (eocdFileOffset >= 20) {
            val locBytes = readExact(channel, eocdFileOffset - 20, 20)
            val locBuf = ByteBuffer.wrap(locBytes).order(ByteOrder.LITTLE_ENDIAN)
            if (locBuf.getInt(0) == ZIP64_EOCD_LOCATOR_SIG) {
                val zip64EocdOffset = locBuf.getLong(8)
                val z64Bytes = readExact(channel, zip64EocdOffset, 56)
                val z64Buf = ByteBuffer.wrap(z64Bytes).order(ByteOrder.LITTLE_ENDIAN)
                if (z64Buf.getInt(0) == ZIP64_EOCD_SIG) {
                    cdEntryCount = z64Buf.getLong(32)
                    cdSize = z64Buf.getLong(40)
                    cdOffset = z64Buf.getLong(48)
                }
            }
        }

        if (cdSize <= 0 || cdSize > 32L * 1024 * 1024 || cdOffset < 0 || cdOffset + cdSize > fileSize) {
            throw IOException("Directorio central ZIP inválido o dañado.")
        }

        val cdBytes = readExact(channel, cdOffset, cdSize.toInt())
        val cdBuf = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN)

        val entries = ArrayList<ZipEntryRecord>(cdEntryCount.coerceAtMost(4096).toInt())
        var pos = 0
        var count = 0L
        while (pos + 46 <= cdBytes.size && count < cdEntryCount) {
            if (cdBuf.getInt(pos) != CENTRAL_DIR_SIG) break
            val method = cdBuf.getShort(pos + 10).toInt() and 0xFFFF
            var compSize = cdBuf.getInt(pos + 20).toLong() and 0xFFFFFFFFL
            var uncompSize = cdBuf.getInt(pos + 24).toLong() and 0xFFFFFFFFL
            val nameLen = cdBuf.getShort(pos + 28).toInt() and 0xFFFF
            val extraLen = cdBuf.getShort(pos + 30).toInt() and 0xFFFF
            val commentLen = cdBuf.getShort(pos + 32).toInt() and 0xFFFF
            var localOffset = cdBuf.getInt(pos + 42).toLong() and 0xFFFFFFFFL

            val nameStart = pos + 46
            if (nameStart + nameLen + extraLen + commentLen > cdBytes.size) break
            val name = String(cdBytes, nameStart, nameLen, StandardCharsets.UTF_8)

            // Parse ZIP64 extended information extra field (header ID 0x0001)
            val extraStart = nameStart + nameLen
            val extraEnd = extraStart + extraLen
            if (compSize == 0xFFFFFFFFL || uncompSize == 0xFFFFFFFFL || localOffset == 0xFFFFFFFFL) {
                var ePos = extraStart
                while (ePos + 4 <= extraEnd) {
                    val headerId = cdBuf.getShort(ePos).toInt() and 0xFFFF
                    val fieldSize = cdBuf.getShort(ePos + 2).toInt() and 0xFFFF
                    val dataStart = ePos + 4
                    if (headerId == 0x0001 && dataStart + fieldSize <= extraEnd) {
                        var cursor = dataStart
                        if (uncompSize == 0xFFFFFFFFL && cursor + 8 <= dataStart + fieldSize) {
                            uncompSize = cdBuf.getLong(cursor)
                            cursor += 8
                        }
                        if (compSize == 0xFFFFFFFFL && cursor + 8 <= dataStart + fieldSize) {
                            compSize = cdBuf.getLong(cursor)
                            cursor += 8
                        }
                        if (localOffset == 0xFFFFFFFFL && cursor + 8 <= dataStart + fieldSize) {
                            localOffset = cdBuf.getLong(cursor)
                        }
                        break
                    }
                    ePos = dataStart + fieldSize
                }
            }

            entries.add(
                ZipEntryRecord(
                    name = name,
                    method = method,
                    compressedSize = compSize,
                    uncompressedSize = uncompSize,
                    localHeaderOffset = localOffset
                )
            )
            pos = extraEnd + commentLen
            count++
        }
        return entries
    }

    fun computeDataOffset(channel: FileChannel, entry: ZipEntryRecord): Long {
        val header = readExact(channel, entry.localHeaderOffset, 30)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.getInt(0) != LOCAL_HEADER_SIG) {
            throw IOException("Cabecera local ZIP inválida para ${entry.name}")
        }
        val nameLen = buf.getShort(26).toInt() and 0xFFFF
        val extraLen = buf.getShort(28).toInt() and 0xFFFF
        return entry.localHeaderOffset + 30L + nameLen + extraLen
    }

    fun readSmallEntryBytes(channel: FileChannel, entry: ZipEntryRecord, maxBytes: Int = 512 * 1024): ByteArray? {
        if (entry.compressedSize <= 0 || entry.compressedSize > maxBytes) return null
        val dataOffset = computeDataOffset(channel, entry)
        val raw = readExact(channel, dataOffset, entry.compressedSize.toInt())
        return when (entry.method) {
            METHOD_STORED -> raw
            METHOD_DEFLATED -> {
                val inflater = Inflater(true)
                try {
                    InflaterInputStream(ByteArrayInputStream(raw), inflater).use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) break
                            out.write(buffer, 0, read)
                        }
                        out.toByteArray()
                    }
                } finally {
                    inflater.end()
                }
            }
            else -> null
        }
    }

    fun readExact(channel: FileChannel, offset: Long, length: Int): ByteArray {
        val array = ByteArray(length)
        val buf = ByteBuffer.wrap(array)
        var pos = offset
        while (buf.hasRemaining()) {
            val read = channel.read(buf, pos)
            if (read < 0) {
                throw IOException("Fin inesperado de archivo en offset $pos")
            }
            pos += read
        }
        return array
    }
}
