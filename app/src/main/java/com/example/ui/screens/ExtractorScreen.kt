package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CommunitySettings
import com.example.data.formatBytes
import com.example.extractor.ExtractedImageResult
import com.example.extractor.ExtractionPack
import com.example.extractor.ExtractionProgress
import com.example.extractor.InspectedRom
import com.example.extractor.PartitionCandidate
import com.example.extractor.RomSourceFormat
import com.example.ui.ExtractionRunState
import com.example.ui.InspectionState
import com.example.ui.RedwoodUiState
import com.example.ui.components.ExpressiveContainedLoadingIndicator
import com.example.ui.components.ExpressiveWavyLinearProgressIndicator
import com.example.ui.components.expressiveConnectedButtonShape
import com.example.ui.components.expressiveCookieShape
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.expressiveGroupItemShape

@Composable
fun ExtractorScreen(
    uiState: RedwoodUiState,
    communitySettings: CommunitySettings,
    onPickRomClick: () -> Unit,
    onTogglePartition: (String) -> Unit,
    onSelectRedwoodThreeOnly: () -> Unit,
    onStartExtraction: () -> Unit,
    onCancelExtraction: () -> Unit,
    onResetExtractor: () -> Unit,
    onAutoExportChanged: (Boolean) -> Unit,
    onExportDownloads: (ExtractionPack) -> Unit,
    onShareImages: (ExtractionPack) -> Unit,
    onShareSingleImage: (String, String) -> Unit,
    onShareZipPack: (ExtractionPack) -> Unit,
    onCopySha: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "hero") {
                ExpressiveHeroCard(
                    communityName = communitySettings.communityName,
                    authorHandle = communitySettings.authorHandle
                )
            }

            item(key = "main_workflow") {
                when (val inspection = uiState.inspection) {
                    is InspectionState.Idle -> {
                        RomPickerExpressiveCard(
                            autoExportDownloads = communitySettings.autoExportDownloads,
                            onAutoExportChanged = onAutoExportChanged,
                            onPickRomClick = onPickRomClick
                        )
                    }

                    is InspectionState.Inspecting -> {
                        InspectingRomExpressiveCard()
                    }

                    is InspectionState.Error -> {
                        InspectionErrorCard(
                            message = inspection.message,
                            onRetry = onPickRomClick
                        )
                    }

                    is InspectionState.Ready -> {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            InspectedRomSummaryCard(
                                rom = inspection.rom,
                                onChangeRom = onPickRomClick,
                                isBusy = uiState.extraction is ExtractionRunState.Running
                            )

                            when (val extraction = uiState.extraction) {
                                is ExtractionRunState.Running -> {
                                    ExtractionRunningExpressiveCard(
                                        progress = extraction.progress,
                                        onCancel = onCancelExtraction
                                    )
                                }

                                is ExtractionRunState.Completed -> {
                                    ExtractionCompletedCard(
                                        pack = extraction.pack,
                                        isBuildingZip = uiState.isBuildingZip,
                                        isExportingDownloads = uiState.isExportingDownloads,
                                        onExportDownloads = { onExportDownloads(extraction.pack) },
                                        onShareImages = { onShareImages(extraction.pack) },
                                        onShareSingleImage = onShareSingleImage,
                                        onShareZipPack = { onShareZipPack(extraction.pack) },
                                        onCopySha = onCopySha,
                                        onExtractAnother = onResetExtractor
                                    )
                                }

                                is ExtractionRunState.Error -> {
                                    ExtractionErrorBanner(
                                        message = extraction.message,
                                        onRetry = onStartExtraction
                                    )
                                    PartitionSelectionSection(
                                        rom = inspection.rom,
                                        selectedPartitions = inspection.selectedPartitions,
                                        autoExportDownloads = communitySettings.autoExportDownloads,
                                        onTogglePartition = onTogglePartition,
                                        onSelectRedwoodThreeOnly = onSelectRedwoodThreeOnly,
                                        onAutoExportChanged = onAutoExportChanged,
                                        onStartExtraction = onStartExtraction
                                    )
                                }

                                is ExtractionRunState.Idle -> {
                                    PartitionSelectionSection(
                                        rom = inspection.rom,
                                        selectedPartitions = inspection.selectedPartitions,
                                        autoExportDownloads = communitySettings.autoExportDownloads,
                                        onTogglePartition = onTogglePartition,
                                        onSelectRedwoodThreeOnly = onSelectRedwoodThreeOnly,
                                        onAutoExportChanged = onAutoExportChanged,
                                        onStartExtraction = onStartExtraction
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "how_it_works") {
                if (uiState.inspection is InspectionState.Idle) {
                    ExpressiveWorkflowSteps()
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpressiveHeroCard(
    communityName: String,
    authorHandle: String
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.primaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerLowest
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "$communityName • redwood",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerLowest.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = authorHandle,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = s.heroTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onPrimaryContainer
                    )
                    Text(
                        text = s.heroDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onPrimaryContainer.copy(alpha = 0.86f)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(expressiveCookieShape())
                        .background(cs.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = s.layersIconDesc,
                        tint = cs.onPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressivePartitionChip("boot.img")
                ExpressivePartitionChip("vendor_boot.img")
                ExpressivePartitionChip("dtbo.img")
            }
        }
    }
}

@Composable
private fun ExpressivePartitionChip(label: String) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = cs.surfaceContainerLowest.copy(alpha = 0.85f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun RomPickerExpressiveCard(
    autoExportDownloads: Boolean,
    onAutoExportChanged: (Boolean) -> Unit,
    onPickRomClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = expressiveGroupItemShape(0, 2),
            color = cs.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderZip,
                            contentDescription = null,
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.pickRomTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = s.pickRomSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onPickRomClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("pick_rom_button"),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = s.pickRomButton,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(expressiveGroupItemShape(1, 2))
                .clickable { onAutoExportChanged(!autoExportDownloads) },
            shape = expressiveGroupItemShape(1, 2),
            color = cs.surfaceContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = s.autoExportTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface
                    )
                    Text(
                        text = s.autoExportSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoExportDownloads,
                    onCheckedChange = onAutoExportChanged,
                    modifier = Modifier.testTag("auto_export_switch")
                )
            }
        }
    }
}

@Composable
private fun ExpressiveWorkflowSteps() {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val steps = listOf(
        Triple("1", s.step1Title, s.step1Detail),
        Triple("2", s.step2Title, s.step2Detail),
        Triple("3", s.step3Title, s.step3Detail)
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = s.howItWorksTitle,
            style = MaterialTheme.typography.titleMedium,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            steps.forEachIndexed { index, (num, title, detail) ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = expressiveGroupItemShape(index, steps.size),
                    color = cs.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(cs.tertiaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = num,
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onTertiaryContainer
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectingRomExpressiveCard() {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ExpressiveContainedLoadingIndicator()
            Text(
                text = s.inspectingRom,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface
            )
            Text(
                text = s.inspectingDetail,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InspectionErrorCard(message: String, onRetry: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = cs.onErrorContainer,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = s.inspectErrorTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onErrorContainer
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onErrorContainer
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("retry_pick_rom_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.error,
                    contentColor = cs.onError
                )
            ) {
                Text(text = s.retryPickRom)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectedRomSummaryCard(
    rom: InspectedRom,
    onChangeRom: () -> Unit,
    isBusy: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rom.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatBytes(rom.fileSizeBytes)} • ${rom.partitions.size} ${s.partitionsCountSuffix}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onChangeRom,
                    enabled = !isBusy,
                    shape = CircleShape,
                    modifier = Modifier.testTag("change_rom_button")
                ) {
                    Text(text = s.changeButton)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val formatLabel = when (rom.format) {
                    RomSourceFormat.PAYLOAD_IN_ZIP ->
                        if (rom.payloadIsStored) s.formatPayloadFast else s.formatPayloadStream
                    RomSourceFormat.DIRECT_IMG_ZIP -> s.formatDirectZip
                    RomSourceFormat.STANDALONE_PAYLOAD -> s.formatStandalonePayload
                }
                TonalStatusPill(
                    text = formatLabel,
                    containerColor = cs.secondaryContainer,
                    contentColor = cs.onSecondaryContainer
                )

                when (rom.metadata.isRedwoodMatch) {
                    true -> TonalStatusPill(
                        text = s.badgeRedwoodConfirmed,
                        containerColor = cs.tertiaryContainer,
                        contentColor = cs.onTertiaryContainer
                    )
                    false -> TonalStatusPill(
                        text = "${s.badgeDeviceOtherPrefix} ${rom.metadata.preDevice}",
                        containerColor = cs.errorContainer,
                        contentColor = cs.onErrorContainer
                    )
                    null -> {
                        if (rom.hasAllThreeRedwoodCore) {
                            TonalStatusPill(
                                text = s.badgeThreeImgsReady,
                                containerColor = cs.tertiaryContainer,
                                contentColor = cs.onTertiaryContainer
                            )
                        }
                    }
                }

                rom.metadata.securityPatch?.takeIf { it.isNotBlank() }?.let { patch ->
                    TonalStatusPill(
                        text = "${s.badgePatchPrefix} $patch",
                        containerColor = cs.surfaceContainerHighest,
                        contentColor = cs.onSurfaceVariant
                    )
                }
            }

            if (rom.metadata.isRedwoodMatch == false) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = s.wrongDeviceWarning(rom.metadata.preDevice.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TonalStatusPill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = CircleShape,
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PartitionSelectionSection(
    rom: InspectedRom,
    selectedPartitions: Set<String>,
    autoExportDownloads: Boolean,
    onTogglePartition: (String) -> Unit,
    onSelectRedwoodThreeOnly: () -> Unit,
    onAutoExportChanged: (Boolean) -> Unit,
    onStartExtraction: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val corePartitions = rom.partitions.filter { it.isRedwoodCore }
    val extraPartitions = rom.partitions.filterNot { it.isRedwoodCore }
    var showExtras by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.threeImgsSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Text(
                    text = s.threeImgsSectionSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            if (selectedPartitions.size != corePartitions.size && corePartitions.isNotEmpty()) {
                TextButton(onClick = onSelectRedwoodThreeOnly) {
                    Text(text = s.onlyThreeButton)
                }
            }
        }

        if (corePartitions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                corePartitions.forEachIndexed { index, partition ->
                    ExpressivePartitionRow(
                        partition = partition,
                        selected = partition.name in selectedPartitions,
                        index = index,
                        totalCount = corePartitions.size,
                        onToggle = { onTogglePartition(partition.name) }
                    )
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = cs.surfaceContainer
            ) {
                Text(
                    text = s.noCorePartitionsNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        if (extraPartitions.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = cs.surfaceContainerLow
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showExtras = !showExtras }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.otherPartitionsTitle(extraPartitions.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            Text(
                                text = s.otherPartitionsSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showExtras) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showExtras) s.hideExtrasDesc else s.showExtrasDesc,
                            tint = cs.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(
                        visible = showExtras,
                        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            extraPartitions.forEachIndexed { idx, partition ->
                                ExpressivePartitionRow(
                                    partition = partition,
                                    selected = partition.name in selectedPartitions,
                                    index = idx,
                                    totalCount = extraPartitions.size,
                                    onToggle = { onTogglePartition(partition.name) }
                                )
                            }
                        }
                    }
                }
            }
        }

        val totalSelectedBytes = rom.partitions
            .filter { it.name in selectedPartitions }
            .sumOf { it.sizeBytes }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.saveToDownloadsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface
                        )
                        Text(
                            text = "${s.estimatedSizePrefix} ${formatBytes(totalSelectedBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoExportDownloads,
                        onCheckedChange = onAutoExportChanged
                    )
                }

                Button(
                    onClick = onStartExtraction,
                    enabled = selectedPartitions.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("start_extraction_button"),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = s.extractButtonLabel(selectedPartitions.size),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressivePartitionRow(
    partition: PartitionCandidate,
    selected: Boolean,
    index: Int,
    totalCount: Int,
    onToggle: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val containerColor by animateColorAsState(
        targetValue = if (selected) cs.secondaryContainer else cs.surfaceContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "partition_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) cs.onSecondaryContainer else cs.onSurface,
        label = "partition_fg"
    )
    val morphCorner by animateDpAsState(
        targetValue = if (selected) 24.dp else 10.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "partition_corner"
    )
    val shape = if (selected) {
        RoundedCornerShape(morphCorner)
    } else {
        expressiveGroupItemShape(index, totalCount)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onToggle)
            .testTag("partition_card_${partition.name}"),
        shape = shape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (selected) cs.primary else cs.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = s.selectedDesc,
                        tint = cs.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = partition.fileName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = contentColor
                    )
                    if (partition.isRedwoodCore) {
                        Surface(
                            shape = CircleShape,
                            color = if (selected) cs.surfaceContainerLowest else cs.primaryContainer
                        ) {
                            Text(
                                text = s.essentialBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) cs.primary else cs.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = s.partitionDescription(partition.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatBytes(partition.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor
                )
                Text(
                    text = "${partition.operationCount} ${s.opsSuffix}",
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun ExtractionRunningExpressiveCard(
    progress: ExtractionProgress,
    onCancel: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.overallFraction.coerceIn(0.02f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "extraction_progress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.extractingTitle(progress.currentPartition),
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = s.imageProgressCounter(
                            (progress.currentPartitionIndex + 1).coerceAtMost(progress.totalPartitions),
                            progress.totalPartitions
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = cs.primaryContainer
                ) {
                    Text(
                        text = "${(animatedProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = cs.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            ExpressiveWavyLinearProgressIndicator(
                progress = animatedProgress,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainerLowest
            ) {
                Text(
                    text = "> ${progress.statusMessage}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("cancel_extraction_button"),
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = s.cancelExtraction)
            }
        }
    }
}

@Composable
private fun ExtractionErrorBanner(message: String, onRetry: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = cs.onErrorContainer
                )
                Text(
                    text = s.extractionErrorTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onErrorContainer
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onErrorContainer
            )
            OutlinedButton(onClick = onRetry, shape = CircleShape) {
                Text(s.retryExtraction)
            }
        }
    }
}

@Composable
private fun ExtractionCompletedCard(
    pack: ExtractionPack,
    isBuildingZip: Boolean,
    isExportingDownloads: Boolean,
    onExportDownloads: () -> Unit,
    onShareImages: () -> Unit,
    onShareSingleImage: (String, String) -> Unit,
    onShareZipPack: () -> Unit,
    onCopySha: (String, String) -> Unit,
    onExtractAnother: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = cs.tertiaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = cs.onTertiaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.extractionDoneTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onTertiaryContainer
                        )
                        Text(
                            text = if (pack.exportedToDownloads && !pack.downloadsRelativePath.isNullOrBlank()) {
                                "${s.savedInPrefix} ${pack.downloadsRelativePath}"
                            } else {
                                s.filesReadyFallback(pack.images.size)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onTertiaryContainer.copy(alpha = 0.85f)
                        )
                    }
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

            // Clean Material 3 Expressive 2-button connected group (Share IMGs + Pack .ZIP)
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
                        .testTag("share_imgs_button"),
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
                        text = s.shareImgsButton,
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
                        .testTag("share_zip_button"),
                    shape = expressiveConnectedButtonShape(1, 2),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    if (isBuildingZip) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.FolderZip,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = s.shareZipButton,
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
                        .height(48.dp)
                        .testTag("export_downloads_button"),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = s.downloadsButton,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            TextButton(
                onClick = onExtractAnother,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(text = s.extractAnotherButton)
            }
        }
    }
}

@Composable
fun ExtractedImageItemRow(
    image: ExtractedImageResult,
    index: Int = 0,
    totalCount: Int = 1,
    onCopySha: () -> Unit,
    onShareSingle: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    Surface(
        shape = expressiveGroupItemShape(index, totalCount),
        color = cs.surfaceContainerLowest
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (image.sha256Verified == true) cs.tertiaryContainer else cs.secondaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (image.sha256Verified == true) Icons.Filled.Verified else Icons.Outlined.Description,
                    contentDescription = null,
                    tint = if (image.sha256Verified == true) cs.onTertiaryContainer else cs.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = image.fileName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = cs.onSurface
                    )
                    Text(
                        text = formatBytes(image.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary
                    )
                }
                Text(
                    text = when (image.sha256Verified) {
                        true -> "${s.shaVerifiedPrefix} ${image.sha256Hex.take(14)}…"
                        false -> "${s.shaMismatchPrefix} ${image.sha256Hex.take(14)}…"
                        null -> "${s.shaGenericPrefix} ${image.sha256Hex.take(14)}…"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (image.sha256Verified == false) cs.error else cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onCopySha) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = s.copyShaDesc(image.fileName),
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onShareSingle) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = s.shareFileDesc(image.fileName),
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
