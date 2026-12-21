package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CommunityDefaults
import com.example.data.CommunitySettings
import com.example.data.ThemeMode
import com.example.ui.components.expressiveConnectedButtonShape
import com.example.ui.components.expressiveCookieShape
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.expressiveGroupItemShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastbootGuideScreen(
    communitySettings: CommunitySettings,
    onSaveCommunitySettings: (String, String, String) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var showEditCommunityDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "spec_header") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = cs.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(expressiveCookieShape())
                                    .background(cs.surfaceContainerLowest),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoStories,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = s.fastbootTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = cs.onSecondaryContainer
                                )
                                Text(
                                    text = s.fastbootSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveSpecChip("Codename: redwood")
                            ExpressiveSpecChip("SoC: SM7325 (SD 778G)")
                            ExpressiveSpecChip("Virtual A/B")
                            ExpressiveSpecChip(s.specThreeImgs)
                        }
                    }
                }
            }

            item(key = "official_guides") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.officialGuidesTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val aospShape = expressiveGroupItemShape(0, 2)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(aospShape)
                                .clickable {
                                    openExternalUrl(context, CommunityDefaults.AOSP_GUIDE_URL)
                                }
                                .testTag("guide_aosp_button"),
                            shape = aospShape,
                            color = cs.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(cs.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.guideAospTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = s.guideAospSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = s.openAospGuideDesc,
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        val hyperShape = expressiveGroupItemShape(1, 2)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(hyperShape)
                                .clickable {
                                    openExternalUrl(context, CommunityDefaults.HYPEROS_MIUI_GUIDE_URL)
                                }
                                .testTag("guide_hyperos_button"),
                            shape = hyperShape,
                            color = cs.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(cs.tertiaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SystemUpdate,
                                        contentDescription = null,
                                        tint = cs.onTertiaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.guideHyperOsTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = s.guideHyperOsSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = s.openHyperOsGuideDesc,
                                    tint = cs.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "language_card") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.languageSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = cs.surfaceContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(cs.tertiaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = null,
                                        tint = cs.onTertiaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.chooseLanguageTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = s.languageSectionSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    ExpressiveLanguagePillButton(
                                        language = lang,
                                        selected = communitySettings.language == lang,
                                        onClick = { onSelectLanguage(lang) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "appearance_card") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.appearanceSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(expressiveGroupItemShape(0, 2))
                                .clickable { onToggleDynamicColor(!communitySettings.useDynamicColor) },
                            shape = expressiveGroupItemShape(0, 2),
                            color = cs.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(cs.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Palette,
                                            contentDescription = null,
                                            tint = cs.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = s.dynamicColorTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurface
                                        )
                                        Text(
                                            text = s.dynamicColorSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = communitySettings.useDynamicColor,
                                    onCheckedChange = onToggleDynamicColor,
                                    modifier = Modifier.testTag("dynamic_color_switch")
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = expressiveGroupItemShape(1, 2),
                            color = cs.surfaceContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = s.themeModeTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                val options = listOf(
                                    ThemeMode.SYSTEM to s.themeSystem,
                                    ThemeMode.LIGHT to s.themeLight,
                                    ThemeMode.DARK to s.themeDark
                                )
                                SingleChoiceSegmentedButtonRow(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    options.forEachIndexed { index, (mode, label) ->
                                        SegmentedButton(
                                            selected = communitySettings.themeMode == mode,
                                            onClick = { onSelectThemeMode(mode) },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = options.size
                                            ),
                                            modifier = Modifier.testTag("theme_mode_${mode.key}")
                                        ) {
                                            Text(text = label, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "community_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(expressiveCookieShape())
                                        .background(cs.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Groups,
                                        contentDescription = null,
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = communitySettings.communityName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = s.communitySubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showEditCommunityDialog = true },
                                modifier = Modifier.testTag("edit_community_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = s.editCommunityDesc,
                                    tint = cs.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (communitySettings.telegramChannelUrl.isNotBlank()) {
                                Button(
                                    onClick = {
                                        openExternalUrl(context, communitySettings.telegramChannelUrl)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("open_channel_button"),
                                    shape = expressiveConnectedButtonShape(0, 2)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Campaign,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.channelButton, maxLines = 1)
                                }
                            }
                            if (communitySettings.telegramGroupUrl.isNotBlank()) {
                                FilledTonalButton(
                                    onClick = {
                                        openExternalUrl(context, communitySettings.telegramGroupUrl)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("open_group_button"),
                                    shape = expressiveConnectedButtonShape(1, 2)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Forum,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.groupButton, maxLines = 1)
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable {
                                    openExternalUrl(context, CommunityDefaults.AUTHOR_URL)
                                }
                                .testTag("author_credit_button"),
                            shape = MaterialTheme.shapes.large,
                            color = cs.surfaceContainerLowest
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(cs.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = cs.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = communitySettings.authorHandle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = s.authorRole,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = s.openAuthorDesc(communitySettings.authorHandle),
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
    }

    if (showEditCommunityDialog) {
        CommunityConfigDialog(
            initial = communitySettings,
            onDismiss = { showEditCommunityDialog = false },
            onSave = { name, group, channel ->
                onSaveCommunitySettings(name, group, channel)
                showEditCommunityDialog = false
            }
        )
    }
}

@Composable
private fun ExpressiveLanguagePillButton(
    language: AppLanguage,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (selected) cs.primaryContainer else cs.surfaceContainerLowest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lang_pill_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) cs.onPrimaryContainer else cs.onSurface,
        label = "lang_pill_fg"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 24.dp else 14.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "lang_pill_corner"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("lang_btn_${language.code}"),
        shape = shape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (selected) cs.primary else cs.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = cs.onPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                } else {
                    Text(
                        text = language.shortBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurfaceVariant
                    )
                }
            }
            Text(
                text = language.nativeName,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

@Composable
private fun ExpressiveSpecChip(text: String) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = cs.surfaceContainerLowest.copy(alpha = 0.85f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CommunityConfigDialog(
    initial: CommunitySettings,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    val s = LocalAppStrings.current
    var name by remember { mutableStateOf(initial.communityName) }
    var groupUrl by remember { mutableStateOf(initial.telegramGroupUrl) }
    var channelUrl by remember { mutableStateOf(initial.telegramChannelUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(initial.communityName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.dialogCommunityNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = channelUrl,
                    onValueChange = { channelUrl = it },
                    label = { Text(s.dialogChannelLabel) },
                    placeholder = { Text("https://t.me/Poco_X5ProLATAM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = groupUrl,
                    onValueChange = { groupUrl = it },
                    label = { Text(s.dialogGroupLabel) },
                    placeholder = { Text("https://t.me/X5ProLatam") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, groupUrl, channelUrl) }) {
                Text(s.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    )
}

private fun openExternalUrl(context: android.content.Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
    } else {
        "https://$trimmed"
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized))
        context.startActivity(intent)
    }
}
