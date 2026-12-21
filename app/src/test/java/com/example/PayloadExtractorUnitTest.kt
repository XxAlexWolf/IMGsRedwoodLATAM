package com.example

import com.example.extractor.PayloadManifestParser
import com.example.extractor.PayloadPartitionExtractor
import com.example.extractor.Zip64IndexReader
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PayloadExtractorUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractsBootVendorBootAndDtboFromStoredPayloadInZipWithSha256Verification() = runTest {
        val blockSize = 4096
        val bootRaw = ByteArray(blockSize * 2) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val vendorBootRaw = ByteArray(blockSize * 2) { idx -> ((idx * 17 + 3) and 0xFF).toByte() }
        val dtboRaw = ByteArray(blockSize * 2) { idx ->
            if (idx < blockSize) ((idx * 13 + 5) and 0xFF).toByte() else 0
        }

        val bootXz = compressXz(bootRaw)
        val vendorBootBz2 = compressBz2(vendorBootRaw)
        val dtboFirstBlock = dtboRaw.copyOfRange(0, blockSize)

        val payloadBytes = buildSyntheticCrAuV2Payload(
            blockSize = blockSize,
            partitions = listOf(
                SyntheticPartition(
                    name = "boot",
                    expectedRaw = bootRaw,
                    ops = listOf(
                        SyntheticOp(type = 8 /* REPLACE_XZ */, blob = bootXz, startBlock = 0, numBlocks = 2)
                    )
                ),
                SyntheticPartition(
                    name = "vendor_boot",
                    expectedRaw = vendorBootRaw,
                    ops = listOf(
                        SyntheticOp(type = 1 /* REPLACE_BZ */, blob = vendorBootBz2, startBlock = 0, numBlocks = 2)
                    )
                ),
                SyntheticPartition(
                    name = "dtbo",
                    expectedRaw = dtboRaw,
                    ops = listOf(
                        SyntheticOp(type = 0 /* REPLACE */, blob = dtboFirstBlock, startBlock = 0, numBlocks = 1),
                        SyntheticOp(type = 6 /* ZERO */, blob = ByteArray(0), startBlock = 1, numBlocks = 1)
                    )
                )
            )
        )

        // Package payload.bin (STORED) + META-INF/com/android/metadata inside a real ROM .zip
        val romZip = tempFolder.newFile("EvolutionX_redwood_test.zip")
        ZipOutputStream(FileOutputStream(romZip)).use { zos ->
            val metaText = "pre-device=redwood\npost-security-patch-level=2026-12-05\n"
            zos.putNextEntry(ZipEntry("META-INF/com/android/metadata"))
            zos.write(metaText.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            val crc = CRC32().apply { update(payloadBytes) }.value
            val payloadEntry = ZipEntry("payload.bin").apply {
                method = ZipEntry.STORED
                size = payloadBytes.size.toLong()
                compressedSize = payloadBytes.size.toLong()
                this.crc = crc
            }
            zos.putNextEntry(payloadEntry)
            zos.write(payloadBytes)
            zos.closeEntry()
        }

        // 1) Inspect via Zip64IndexReader + PayloadManifestParser
        val outputDir = tempFolder.newFolder("extracted_random")
        FileInputStream(romZip).channel.use { channel ->
            val entries = Zip64IndexReader.readEntries(channel)
            val metaEntry = entries.first { it.name == "META-INF/com/android/metadata" }
            val metaStr = String(Zip64IndexReader.readSmallEntryBytes(channel, metaEntry)!!, StandardCharsets.UTF_8)
            assertTrue(metaStr.contains("pre-device=redwood"))

            val payloadEntry = entries.first { it.name == "payload.bin" }
            assertEquals(Zip64IndexReader.METHOD_STORED, payloadEntry.method)
            val payloadOffset = Zip64IndexReader.computeDataOffset(channel, payloadEntry)

            val manifest = PayloadManifestParser.parseFromRandomAccess { offset, len ->
                Zip64IndexReader.readExact(channel, payloadOffset + offset, len)
            }
            assertEquals(3, manifest.partitions.size)

            val source = PayloadPartitionExtractor.FileChannelBlobSource(channel, payloadOffset)
            val results = PayloadPartitionExtractor.extractPartitionsRandomAccess(
                manifest = manifest,
                source = source,
                partitionNames = listOf("boot", "vendor_boot", "dtbo"),
                outputDir = outputDir,
                onProgress = {}
            )

            assertEquals(3, results.size)
            assertTrue(results.all { it.sha256Verified == true })
            assertArrayEquals(bootRaw, File(outputDir, "boot.img").readBytes())
            assertArrayEquals(vendorBootRaw, File(outputDir, "vendor_boot.img").readBytes())
            assertArrayEquals(dtboRaw, File(outputDir, "dtbo.img").readBytes())
        }

        // 2) Verify sequential streaming fallback mode too
        val seqDir = tempFolder.newFolder("extracted_seq")
        ByteArrayInputStream(payloadBytes).use { stream ->
            val manifest = PayloadManifestParser.parseFromInputStream(stream)
            val results = PayloadPartitionExtractor.extractPartitionsSequential(
                manifest = manifest,
                payloadDataStream = stream,
                partitionNames = listOf("boot", "vendor_boot", "dtbo"),
                outputDir = seqDir,
                onProgress = {}
            )
            assertEquals(3, results.size)
            assertTrue(results.all { it.sha256Verified == true })
            assertArrayEquals(bootRaw, File(seqDir, "boot.img").readBytes())
            assertArrayEquals(vendorBootRaw, File(seqDir, "vendor_boot.img").readBytes())
            assertArrayEquals(dtboRaw, File(seqDir, "dtbo.img").readBytes())
        }
    }

    private data class SyntheticOp(
        val type: Int,
        val blob: ByteArray,
        val startBlock: Long,
        val numBlocks: Long
    )

    private data class SyntheticPartition(
        val name: String,
        val expectedRaw: ByteArray,
        val ops: List<SyntheticOp>
    )

    private fun buildSyntheticCrAuV2Payload(
        blockSize: Int,
        partitions: List<SyntheticPartition>
    ): ByteArray {
        val blobStream = ByteArrayOutputStream()
        val manifestStream = ByteArrayOutputStream()

        // Field 3: block_size
        writeTag(manifestStream, 3, 0)
        writeVarint(manifestStream, blockSize.toLong())

        for (part in partitions) {
            val partMsg = ByteArrayOutputStream()
            // Field 1: partition_name
            writeBytesField(partMsg, 1, part.name.toByteArray(StandardCharsets.UTF_8))

            // Field 7: new_partition_info
            val infoMsg = ByteArrayOutputStream()
            writeTag(infoMsg, 1, 0)
            writeVarint(infoMsg, part.expectedRaw.size.toLong())
            val sha = MessageDigest.getInstance("SHA-256").digest(part.expectedRaw)
            writeBytesField(infoMsg, 2, sha)
            writeBytesField(partMsg, 7, infoMsg.toByteArray())

            // Field 8: repeated operations
            for (op in part.ops) {
                val dataOffset = blobStream.size().toLong()
                if (op.blob.isNotEmpty()) {
                    blobStream.write(op.blob)
                }

                val opMsg = ByteArrayOutputStream()
                writeTag(opMsg, 1, 0)
                writeVarint(opMsg, op.type.toLong())
                if (op.blob.isNotEmpty()) {
                    writeTag(opMsg, 2, 0)
                    writeVarint(opMsg, dataOffset)
                    writeTag(opMsg, 3, 0)
                    writeVarint(opMsg, op.blob.size.toLong())
                }
                val extMsg = ByteArrayOutputStream()
                writeTag(extMsg, 1, 0)
                writeVarint(extMsg, op.startBlock)
                writeTag(extMsg, 2, 0)
                writeVarint(extMsg, op.numBlocks)
                writeBytesField(opMsg, 6, extMsg.toByteArray())

                writeBytesField(partMsg, 8, opMsg.toByteArray())
            }

            writeBytesField(manifestStream, 13, partMsg.toByteArray())
        }

        val manifestBytes = manifestStream.toByteArray()
        val blobs = blobStream.toByteArray()

        val payload = ByteArrayOutputStream()
        payload.write("CrAU".toByteArray(StandardCharsets.US_ASCII))
        val headerNums = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN).apply {
            putLong(2L) // version
            putLong(manifestBytes.size.toLong()) // manifest size
            putInt(0) // metadata sig size
        }
        payload.write(headerNums.array())
        payload.write(manifestBytes)
        payload.write(blobs)
        return payload.toByteArray()
    }

    private fun writeTag(out: ByteArrayOutputStream, fieldNumber: Int, wireType: Int) {
        writeVarint(out, ((fieldNumber shl 3) or wireType).toLong())
    }

    private fun writeBytesField(out: ByteArrayOutputStream, fieldNumber: Int, data: ByteArray) {
        writeTag(out, fieldNumber, 2)
        writeVarint(out, data.size.toLong())
        out.write(data)
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7FL).toInt())
    }

    private fun compressXz(raw: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        XZOutputStream(baos, LZMA2Options(LZMA2Options.PRESET_MIN)).use { it.write(raw) }
        return baos.toByteArray()
    }

    private fun compressBz2(raw: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        BZip2CompressorOutputStream(baos).use { it.write(raw) }
        return baos.toByteArray()
    }
}
