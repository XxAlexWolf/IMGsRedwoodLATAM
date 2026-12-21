package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.formatBytes
import com.example.extractor.ExtractionPack
import com.example.ui.components.expressiveConnectedButtonShape
import com.example.ui.components.expressiveCookieShape
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FilesScreen(
    packs: List<ExtractionPack>,
    language: AppLanguage,
    isBuildingZip: Boolean,
    isExportingDownloads: Boolean,
    onGoToExtractor: () -> Unit,
    onExportDownloads: (ExtractionPack) -> Unit,
    onShareImages: (ExtractionPack) -> Unit,
    onShareSingleImage: (String, String) -> Unit,
    onShareZipPack: (ExtractionPack) -> Unit,
    onCopySha: (String, String) -> Unit,
    onDeletePack: (ExtractionPack) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    var pendingDeletePack by remember { mutableStateOf<ExtractionPack?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (packs.isEmpty()) {
            EmptyFilesExpressiveView(onGoToExtractor = onGoToExtractor)
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "header") {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = s.extractedPacksTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = s.extractedPacksSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(items = packs, key = { it.id }) { pack ->
                    ExtractedPackExpressiveCard(
                        pack = pack,
                        language = language,
                        isBuildingZip = isBuildingZip,
                        isExportingDownloads = isExportingDownloads,
                        onExportDownloads = { onExportDownloads(pack) },
                        onShareImages = { onShareImages(pack) },
                        onShareSingleImage = onShareSingleImage,
                        onShareZipPack = { onShareZipPack(pack) },
                        onCopySha = onCopySha,
                        onRequestDelete = { pendingDeletePack = pack }
                    )
                }

                item(key = "spacer") {
                    Spacer(modifier = Modifier.navigationBarsPadding())
                }
            }
        }
    }

    pendingDeletePack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePack = null },
            title = { Text(s.deletePackTitle) },
            text = { Text(s.deletePackMessage(target.romDisplayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePack(target)
                        pendingDeletePack = null
                    }
                ) {
                    Text(s.deleteConfirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePack = null }) {
                    Text(s.cancel)
                }
            }
        )
    }
}

@Composable
private fun EmptyFilesExpressiveView(onGoToExtractor: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 460.dp)
            .navigationBarsPadding()
            .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(expressiveCookieShape())
                .background(cs.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Inventory2,
                contentDescription = null,
                tint = cs.onSecondaryContainer,
                modifier = Modifier.size(42.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = s.emptyFilesTitle,
            style = MaterialTheme.typography.titleLarge,
            color = cs.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = s.emptyFilesSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onGoToExtractor,
            modifier = Modifier
                .height(52.dp)
                .testTag("go_to_extractor_button"),
            shape = CircleShape
        ) {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = s.goToExtractorButton)
        }
    }
}

@Composable
private fun ExtractedPackExpressiveCard(
    pack: ExtractionPack,
    language: AppLanguage,
    isBuildingZip: Boolean,
    isExportingDownloads: Boolean,
    onExportDownloads: () -> Unit,
    onShareImages: () -> Unit,
    onShareSingleImage: (String, String) -> Unit,
    onShareZipPack: () -> Unit,
    onCopySha: (String, String) -> Unit,
    onRequestDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val dateLabel = remember(pack.timestampMillis, language) {
        SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.forLanguageTag(language.code))
            .format(Date(pack.timestampMillis))
    }
    val totalSize = pack.images.sumOf { it.sizeBytes }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pack_card_${pack.id}"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pack.romDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$dateLabel • ${pack.images.size} IMGs (${formatBytes(totalSize)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = s.deletePackDesc(pack.romDisplayName),
                        tint = cs.error,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (pack.exportedToDownloads && !pack.downloadsRelativePath.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = cs.tertiaryContainer
                ) {
                    Text(
                        text = "${s.inPcUsbPrefix} ${pack.downloadsRelativePath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                pack.images.forEachIndexed { idx, img ->
                    ExtractedImageItemRow(
                        image = img,
                        index = idx,
                        totalCount = pack.images.size,
                        onCopySha = { onCopySha("SHA-256 ${img.fileName}", img.sha256Hex) },
                        onShareSingle = { onShareSingleImage(img.localFilePath, img.fileName) }
                    )
                }
            }

            // Clean 2-button Material 3 Expressive connected group (Share IMGs + Pack .ZIP only)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Button(
                    onClick = onShareImages,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 56.dp)
                        .testTag("pack_share_imgs_${pack.id}"),
                    shape = expressiveConnectedButtonShape(0, 2),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = s.shareImgsShort,
                        maxLines = 2,
                        softWrap = true,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onShareZipPack,
                    enabled = !isBuildingZip,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 56.dp)
                        .testTag("pack_share_zip_${pack.id}"),
                    shape = expressiveConnectedButtonShape(1, 2),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderZip,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = s.shareZipShort,
                        maxLines = 2,
                        softWrap = true,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!pack.exportedToDownloads) {
                OutlinedButton(
                    onClick = onExportDownloads,
                    enabled = !isExportingDownloads,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.exportDownloadsButton)
                }
            }
        }
    }
}
