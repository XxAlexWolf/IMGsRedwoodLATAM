package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.extractor.ExtractedImageResult
import com.example.extractor.ExtractionPack
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.redwoodDataStore by preferencesDataStore(name = "redwood_img_prefs")

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(raw: String?): ThemeMode = entries.firstOrNull { it.key == raw } ?: SYSTEM
    }
}

object CommunityDefaults {
    const val COMMUNITY_NAME = "Poco X5 Pro 5G Latam"
    const val AUTHOR_HANDLE = "@PJRR99"
    const val AUTHOR_URL = "https://t.me/PJRR99"
    const val TELEGRAM_CHANNEL_URL = "https://t.me/Poco_X5ProLATAM"
    const val TELEGRAM_GROUP_URL = "https://t.me/X5ProLatam"
    const val AOSP_GUIDE_URL =
        "https://telegra.ph/Guia-de-flasheoinstalaci%C3%B3n-de-Custom-ROMs-para-el-Poco-X5-Pro-5G-06-23"
    const val HYPEROS_MIUI_GUIDE_URL =
        "https://telegra.ph/Gu%C3%ADa-Definitiva-C%C3%B3mo-instalar-ROMs-de-HyperOS--MIUI-por-Fastboot-02-22"
}

data class CommunitySettings(
    val communityName: String = CommunityDefaults.COMMUNITY_NAME,
    val authorHandle: String = CommunityDefaults.AUTHOR_HANDLE,
    val telegramGroupUrl: String = CommunityDefaults.TELEGRAM_GROUP_URL,
    val telegramChannelUrl: String = CommunityDefaults.TELEGRAM_CHANNEL_URL,
    val autoExportDownloads: Boolean = true,
    val useDynamicColor: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ES
)

class RedwoodPreferencesRepository(private val context: Context) {

    private object Keys {
        val PACKS_JSON = stringPreferencesKey("extraction_packs_json")
        val COMMUNITY_NAME = stringPreferencesKey("community_name")
        val TELEGRAM_GROUP_URL = stringPreferencesKey("telegram_group_url")
        val TELEGRAM_CHANNEL_URL = stringPreferencesKey("telegram_channel_url")
        val AUTO_EXPORT_DOWNLOADS = booleanPreferencesKey("auto_export_downloads")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
    }

    val communitySettingsFlow: Flow<CommunitySettings> = context.redwoodDataStore.data.map { prefs ->
        CommunitySettings(
            communityName = prefs[Keys.COMMUNITY_NAME]?.ifBlank { CommunityDefaults.COMMUNITY_NAME }
                ?: CommunityDefaults.COMMUNITY_NAME,
            authorHandle = CommunityDefaults.AUTHOR_HANDLE,
            telegramGroupUrl = prefs[Keys.TELEGRAM_GROUP_URL]?.ifBlank { CommunityDefaults.TELEGRAM_GROUP_URL }
                ?: CommunityDefaults.TELEGRAM_GROUP_URL,
            telegramChannelUrl = prefs[Keys.TELEGRAM_CHANNEL_URL]?.ifBlank { CommunityDefaults.TELEGRAM_CHANNEL_URL }
                ?: CommunityDefaults.TELEGRAM_CHANNEL_URL,
            autoExportDownloads = prefs[Keys.AUTO_EXPORT_DOWNLOADS] ?: true,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: true,
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            language = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])
        )
    }

    val packsFlow: Flow<List<ExtractionPack>> = context.redwoodDataStore.data.map { prefs ->
        val raw = prefs[Keys.PACKS_JSON] ?: return@map emptyList()
        decodePacks(raw).filter { pack ->
            pack.images.any { File(it.localFilePath).exists() }
        }
    }

    suspend fun savePack(pack: ExtractionPack) {
        context.redwoodDataStore.edit { prefs ->
            val current = decodePacks(prefs[Keys.PACKS_JSON] ?: "[]").toMutableList()
            current.removeAll { it.id == pack.id }
            current.add(0, pack)
            prefs[Keys.PACKS_JSON] = encodePacks(current.take(25))
        }
    }

    suspend fun updatePack(pack: ExtractionPack) {
        context.redwoodDataStore.edit { prefs ->
            val current = decodePacks(prefs[Keys.PACKS_JSON] ?: "[]").map {
                if (it.id == pack.id) pack else it
            }
            prefs[Keys.PACKS_JSON] = encodePacks(current)
        }
    }

    suspend fun removePack(packId: String) {
        context.redwoodDataStore.edit { prefs ->
            val current = decodePacks(prefs[Keys.PACKS_JSON] ?: "[]").filterNot { it.id == packId }
            prefs[Keys.PACKS_JSON] = encodePacks(current)
        }
    }

    suspend fun updateCommunityLinks(name: String, groupUrl: String, channelUrl: String) {
        context.redwoodDataStore.edit { prefs ->
            prefs[Keys.COMMUNITY_NAME] = name.trim().ifBlank { "Poco X5 Pro 5G Latam" }
            prefs[Keys.TELEGRAM_GROUP_URL] = groupUrl.trim()
            prefs[Keys.TELEGRAM_CHANNEL_URL] = channelUrl.trim()
        }
    }

    suspend fun setAutoExportDownloads(enabled: Boolean) {
        context.redwoodDataStore.edit { prefs ->
            prefs[Keys.AUTO_EXPORT_DOWNLOADS] = enabled
        }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.redwoodDataStore.edit { prefs ->
            prefs[Keys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.redwoodDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.key
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.redwoodDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    private fun encodePacks(packs: List<ExtractionPack>): String {
        val arr = JSONArray()
        for (pack in packs) {
            val obj = JSONObject().apply {
                put("id", pack.id)
                put("romDisplayName", pack.romDisplayName)
                put("folderName", pack.folderName)
                put("timestampMillis", pack.timestampMillis)
                put("deviceTag", pack.deviceTag ?: JSONObject.NULL)
                put("exportedToDownloads", pack.exportedToDownloads)
                put("downloadsRelativePath", pack.downloadsRelativePath ?: JSONObject.NULL)
                val imgs = JSONArray()
                for (img in pack.images) {
                    imgs.put(
                        JSONObject().apply {
                            put("partitionName", img.partitionName)
                            put("fileName", img.fileName)
                            put("localFilePath", img.localFilePath)
                            put("sizeBytes", img.sizeBytes)
                            put("sha256Hex", img.sha256Hex)
                            put("sha256Verified", img.sha256Verified ?: JSONObject.NULL)
                            put("downloadsUri", img.downloadsUri ?: JSONObject.NULL)
                        }
                    )
                }
                put("images", imgs)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodePacks(raw: String): List<ExtractionPack> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val imgsArr = obj.optJSONArray("images") ?: JSONArray()
                    val imgs = buildList {
                        for (j in 0 until imgsArr.length()) {
                            val imgObj = imgsArr.getJSONObject(j)
                            add(
                                ExtractedImageResult(
                                    partitionName = imgObj.getString("partitionName"),
                                    fileName = imgObj.getString("fileName"),
                                    localFilePath = imgObj.getString("localFilePath"),
                                    sizeBytes = imgObj.getLong("sizeBytes"),
                                    sha256Hex = imgObj.getString("sha256Hex"),
                                    sha256Verified = if (imgObj.isNull("sha256Verified")) null else imgObj.getBoolean("sha256Verified"),
                                    downloadsUri = if (imgObj.isNull("downloadsUri")) null else imgObj.getString("downloadsUri")
                                )
                            )
                        }
                    }
                    add(
                        ExtractionPack(
                            id = obj.getString("id"),
                            romDisplayName = obj.getString("romDisplayName"),
                            folderName = obj.getString("folderName"),
                            timestampMillis = obj.getLong("timestampMillis"),
                            deviceTag = if (obj.isNull("deviceTag")) null else obj.getString("deviceTag"),
                            images = imgs,
                            exportedToDownloads = obj.optBoolean("exportedToDownloads", false),
                            downloadsRelativePath = if (obj.isNull("downloadsRelativePath")) null else obj.getString("downloadsRelativePath")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }
}
