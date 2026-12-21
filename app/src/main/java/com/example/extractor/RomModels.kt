package com.example.extractor

enum class RomSourceFormat {
    PAYLOAD_IN_ZIP,
    DIRECT_IMG_ZIP,
    STANDALONE_PAYLOAD
}

data class RomMetadata(
    val preDevice: String? = null,
    val postBuild: String? = null,
    val securityPatch: String? = null,
    val otaType: String? = null
) {
    val isRedwoodMatch: Boolean?
        get() {
            val device = preDevice?.lowercase() ?: return null
            return device.contains("redwood")
        }
}

data class PartitionCandidate(
    val name: String,
    val sizeBytes: Long,
    val operationCount: Int,
    val expectedSha256Hex: String?,
    val isRedwoodCore: Boolean,
    val description: String
) {
    val fileName: String get() = "$name.img"
}

data class InspectedRom(
    val displayName: String,
    val fileSizeBytes: Long,
    val format: RomSourceFormat,
    val payloadEntryOffset: Long? = null,
    val payloadEntrySize: Long? = null,
    val payloadIsStored: Boolean = false,
    val metadata: RomMetadata = RomMetadata(),
    val partitions: List<PartitionCandidate> = emptyList(),
    val directImgPaths: Map<String, String> = emptyMap()
) {
    val hasAllThreeRedwoodCore: Boolean
        get() {
            val names = partitions.map { it.name }.toSet()
            return "boot" in names && "vendor_boot" in names && "dtbo" in names
        }
}

data class ExtractedImageResult(
    val partitionName: String,
    val fileName: String,
    val localFilePath: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val sha256Verified: Boolean?,
    val downloadsUri: String? = null
)

data class ExtractionPack(
    val id: String,
    val romDisplayName: String,
    val folderName: String,
    val timestampMillis: Long,
    val deviceTag: String?,
    val images: List<ExtractedImageResult>,
    val exportedToDownloads: Boolean = false,
    val downloadsRelativePath: String? = null
)

data class ExtractionProgress(
    val currentPartition: String,
    val currentPartitionIndex: Int,
    val totalPartitions: Int,
    val partitionFraction: Float,
    val overallFraction: Float,
    val statusMessage: String
)

object RedwoodPartitions {
    val CORE_ORDER = listOf("boot", "vendor_boot", "dtbo")
    val EXTRA_RECOMMENDED = listOf("init_boot", "vbmeta", "vbmeta_system", "recovery", "vendor_dlkm")

    fun isCore(name: String): Boolean = name in CORE_ORDER

    fun descriptionFor(name: String): String = when (name) {
        "boot" -> "Kernel principal y ramdisk de arranque"
        "vendor_boot" -> "Ramdisk del recovery AOSP y módulos vendor"
        "dtbo" -> "Device Tree Overlay de hardware (redwood)"
        "init_boot" -> "Ramdisk de inicio genérico (GKI)"
        "vbmeta" -> "Metadatos de Android Verified Boot"
        "vbmeta_system" -> "Verificación de particiones del sistema"
        "recovery" -> "Partición de recovery dedicada"
        else -> "Partición del firmware ($name)"
    }
}
