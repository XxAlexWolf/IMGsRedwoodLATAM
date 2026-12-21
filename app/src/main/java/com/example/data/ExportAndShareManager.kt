package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.extractor.ExtractedImageResult
import com.example.extractor.ExtractionPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExportAndShareManager(private val context: Context) {

    fun getExtractedBaseDir(): File {
        val base = context.getExternalFilesDir("extracted") ?: File(context.filesDir, "extracted")
        base.mkdirs()
        return base
    }

    fun createPackDirectory(romDisplayName: String): Pair<String, File> {
        val cleanBase = romDisplayName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "redwood_rom" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val folderName = "${cleanBase}_$stamp"
        val dir = File(getExtractedBaseDir(), folderName)
        dir.mkdirs()
        return folderName to dir
    }

    /**
     * Copies extracted .img files into public Downloads/RedwoodIMG/<folderName>/ using zero-permission
     * MediaStore.Downloads on Android 10+ (API 29+) so they are immediately visible via USB on PC/laptop.
     */
    suspend fun exportPackToDownloads(pack: ExtractionPack): Pair<List<ExtractedImageResult>, String> =
        withContext(Dispatchers.IO) {
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/RedwoodIMG/${pack.folderName}"
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                return@withContext pack.images to "Android/data/${context.packageName}/files/extracted/${pack.folderName}"
            }

            val resolver = context.contentResolver
            val updated = pack.images.map { img ->
                val srcFile = File(img.localFilePath)
                if (!srcFile.exists()) return@map img

                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, img.fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (itemUri != null) {
                    try {
                        resolver.openOutputStream(itemUri)?.use { output ->
                            FileInputStream(srcFile).use { input ->
                                input.copyTo(output, bufferSize = 64 * 1024)
                            }
                        }
                        val publish = ContentValues().apply {
                            put(MediaStore.Downloads.IS_PENDING, 0)
                        }
                        resolver.update(itemUri, publish, null, null)
                        img.copy(downloadsUri = itemUri.toString())
                    } catch (_: Exception) {
                        runCatching { resolver.delete(itemUri, null, null) }
                        img
                    }
                } else {
                    img
                }
            }
            updated to "Descargas/RedwoodIMG/${pack.folderName}"
        }

    /**
     * Packages all extracted images plus a Fastboot README into a single shareable .zip file.
     */
    suspend fun buildShareableZipPack(pack: ExtractionPack): File = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "packs").apply { mkdirs() }
        val zipFile = File(cacheDir, "${pack.folderName}_3IMGs_redwood.zip")
        if (zipFile.exists()) zipFile.delete()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            zos.setLevel(Deflater.BEST_SPEED)
            val buffer = ByteArray(64 * 1024)

            for (img in pack.images) {
                val file = File(img.localFilePath)
                if (!file.exists()) continue
                zos.putNextEntry(ZipEntry(img.fileName))
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        zos.write(buffer, 0, read)
                    }
                }
                zos.closeEntry()
            }

            // Include Fastboot instructions & SHA-256 verification file
            zos.putNextEntry(ZipEntry("LEEME_fastboot_redwood.txt"))
            val readme = buildFastbootReadme(pack)
            zos.write(readme.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        zipFile
    }

    fun createShareSingleFileIntent(file: File, mimeType: String, title: String): Intent {
        val uri = getUriForFile(file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, title)
    }

    fun createShareMultipleImagesIntent(pack: ExtractionPack): Intent? {
        val uris = ArrayList<Uri>()
        for (img in pack.images) {
            val file = File(img.localFilePath)
            if (file.exists()) {
                uris.add(getUriForFile(file))
            }
        }
        if (uris.isEmpty()) return null
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "application/octet-stream"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, "3 IMGs redwood • ${pack.romDisplayName}")
            putExtra(Intent.EXTRA_TEXT, buildTelegramPostTemplate(pack, "Poco X5 Pro 5G Latam"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, "Compartir IMGs de ${pack.romDisplayName}")
    }

    fun deletePackFiles(pack: ExtractionPack) {
        pack.images.firstOrNull()?.let { first ->
            val parent = File(first.localFilePath).parentFile
            if (parent != null && parent.absolutePath.startsWith(getExtractedBaseDir().absolutePath)) {
                parent.deleteRecursively()
            }
        }
    }

    fun buildTelegramPostTemplate(
        pack: ExtractionPack,
        communityName: String = CommunityDefaults.COMMUNITY_NAME,
        channelUrl: String = CommunityDefaults.TELEGRAM_CHANNEL_URL,
        groupUrl: String = CommunityDefaults.TELEGRAM_GROUP_URL,
        authorHandle: String = CommunityDefaults.AUTHOR_HANDLE
    ): String {
        val sb = StringBuilder()
        sb.appendLine("📦 Pack 3 IMGs • Poco X5 Pro 5G (redwood)")
        sb.appendLine("🔹 ROM: ${pack.romDisplayName}")
        if (!pack.deviceTag.isNullOrBlank()) {
            sb.appendLine("🔹 Dispositivo verificado: ${pack.deviceTag}")
        }
        sb.appendLine()
        sb.appendLine("📂 Archivos incluidos:")
        pack.images.forEach { img ->
            val sizeLabel = formatBytes(img.sizeBytes)
            val check = if (img.sha256Verified == true) "✓ SHA-256 OK" else ""
            sb.appendLine("• ${img.fileName} ($sizeLabel) $check".trim())
        }
        sb.appendLine()
        sb.appendLine("⚡ Comandos Fastboot:")
        pack.images.forEach { img ->
            sb.appendLine("fastboot flash ${img.partitionName} ${img.fileName}")
        }
        sb.appendLine("fastboot reboot recovery")
        sb.appendLine()
        sb.appendLine("📖 Guía AOSP: ${CommunityDefaults.AOSP_GUIDE_URL}")
        sb.appendLine("🌐 Comunidad: $communityName")
        if (channelUrl.isNotBlank()) {
            sb.appendLine("📢 Canal: $channelUrl")
        }
        if (groupUrl.isNotBlank()) {
            sb.appendLine("💬 Grupo: $groupUrl")
        }
        sb.appendLine("👤 Extraído con Redwood IMG por $authorHandle")
        return sb.toString().trim()
    }

    private fun buildFastbootReadme(pack: ExtractionPack): String {
        val sb = StringBuilder()
        sb.appendLine("==================================================")
        sb.appendLine("  Redwood IMG • ${CommunityDefaults.COMMUNITY_NAME} (redwood)")
        sb.appendLine("  Creada por ${CommunityDefaults.AUTHOR_HANDLE}")
        sb.appendLine("==================================================")
        sb.appendLine("ROM origen: ${pack.romDisplayName}")
        sb.appendLine()
        sb.appendLine("1) Conecta tu Poco X5 Pro 5G en modo Fastboot (Vol - + Power)")
        sb.appendLine("2) Ejecuta en tu PC / Laptop:")
        sb.appendLine()
        pack.images.forEach { img ->
            sb.appendLine("   fastboot flash ${img.partitionName} ${img.fileName}")
        }
        sb.appendLine("   fastboot reboot recovery")
        sb.appendLine()
        sb.appendLine("3) Desde el recovery, formatea datos (si es instalacion limpia)")
        sb.appendLine("   y flashea la ROM con: adb sideload ${pack.romDisplayName}")
        sb.appendLine()
        sb.appendLine("Guia completa AOSP: ${CommunityDefaults.AOSP_GUIDE_URL}")
        sb.appendLine("Guia HyperOS/MIUI: ${CommunityDefaults.HYPEROS_MIUI_GUIDE_URL}")
        sb.appendLine("Canal: ${CommunityDefaults.TELEGRAM_CHANNEL_URL}")
        sb.appendLine("Grupo: ${CommunityDefaults.TELEGRAM_GROUP_URL}")
        sb.appendLine()
        sb.appendLine("SHA-256 Checksums:")
        pack.images.forEach { img ->
            sb.appendLine("  ${img.fileName}: ${img.sha256Hex}")
        }
        return sb.toString()
    }

    private fun getUriForFile(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}
