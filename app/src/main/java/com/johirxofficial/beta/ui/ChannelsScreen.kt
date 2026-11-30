package com.johirxofficial.beta.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.johirxofficial.beta.data.Channel
import com.johirxofficial.beta.data.Settings
import com.johirxofficial.beta.ui.components.EmptyState
import com.johirxofficial.beta.ui.components.ErrorState
import com.johirxofficial.beta.ui.components.Pill
import com.johirxofficial.beta.ui.components.TruncatedMeta
import com.johirxofficial.beta.ui.theme.Accent
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChannelsScreen(
    state: ChannelsUiState,
    layout: LayoutInfo,
    showLogos: Boolean,
    favorites: List<Channel>,
    channelLayout: String,
    channelGridColumns: Int,
    supportTelegram: String,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onGroupChange: (String?) -> Unit,
    onRetry: () -> Unit,
    onPlay: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
) {
    val groupListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val groups = remember(state.channels) {
        state.channels
            .mapNotNull { it.group?.trim()?.takeIf { group -> group.isNotEmpty() } }
            .distinct()
            .sorted()
    }

    val visible = remember(state.channels, state.query, state.group) {
        val query = state.query.trim()
        state.channels.filter { channel ->
            (state.group == null || channel.group == state.group) &&
                (
                    query.isEmpty() ||
                        channel.name.contains(query, ignoreCase = true) ||
                        channel.group?.contains(query, ignoreCase = true) == true
                    )
        }
    }

    val grouped = remember(visible, state.group) {
        if (state.group != null) {
            linkedMapOf(state.group to visible)
        } else {
            visible.groupBy { it.group?.takeIf { group -> group.isNotBlank() } ?: "Other" }
        }
    }

    val favoriteUrls = remember(favorites) { favorites.map { it.url }.toHashSet() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.category?.name ?: "Channels",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                if (state.channels.isNotEmpty()) {
                                    append(formatCount(state.channels.size))
                                    append(" channels")
                                    if (groups.size > 1) {
                                        append(" · ")
                                        append(groups.size)
                                        append(" groups")
                                    }
                                } else {
                                    append("Fresh from playlist")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search channel or group") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.padding.dp, vertical = 6.dp),
            )

            if (groups.size > 1) {
                LazyRow(
                    state = groupListState,
                    modifier = Modifier.focusGroup(),
                    contentPadding = PaddingValues(horizontal = layout.padding.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "chip_all") {
                        FilterChip(
                            selected = state.group == null,
                            onClick = { onGroupChange(null) },
                            label = { Text("All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent.copy(alpha = 0.2f),
                                selectedLabelColor = Accent,
                            ),
                            modifier = Modifier.onFocusChanged { focus ->
                                if (focus.isFocused) {
                                    scope.launch { groupListState.animateScrollToItem(0) }
                                }
                            },
                        )
                    }
                    itemsIndexed(groups, key = { _, group -> "chip_$group" }) { index, group ->
                        FilterChip(
                            selected = state.group == group,
                            onClick = { onGroupChange(if (state.group == group) null else group) },
                            label = { Text(group, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent.copy(alpha = 0.2f),
                                selectedLabelColor = Accent,
                            ),
                            modifier = Modifier.onFocusChanged { focus ->
                                if (focus.isFocused) {
                                    scope.launch {
                                        groupListState.animateScrollToItem(index + 1)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            when {
                state.loading && state.channels.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                state.error != null && state.channels.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ErrorState(
                            message = state.error.orEmpty(),
                            onRetry = onRetry,
                            supportTelegram = supportTelegram,
                        )
                    }
                }

                visible.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            title = if (state.query.isBlank()) "No channels found" else "No matches",
                            subtitle = if (state.query.isBlank()) {
                                "The playlist is empty or the server is offline."
                            } else {
                                "Try a different name or group."
                            },
                        )
                    }
                }

                else -> {
                    if (channelLayout == Settings.LAYOUT_GRID) {
                        ChannelGrid(
                            grouped = grouped,
                            showLogos = showLogos,
                            favoriteUrls = favoriteUrls,
                            columns = channelGridColumns.coerceIn(2, 4),
                            horizontalPadding = layout.padding,
                            onPlay = onPlay,
                            onToggleFavorite = onToggleFavorite,
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = layout.padding.dp,
                                end = layout.padding.dp,
                                top = 4.dp,
                                bottom = 20.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            grouped.forEach { (group, channels) ->
                                stickyHeader(key = "header_$group") {
                                    GroupHeader(name = group, count = channels.size)
                                }
                                itemsIndexed(
                                    items = channels,
                                    key = { index, channel -> "ch_${group}_${index}_${channel.url.hashCode()}" },
                                ) { _, channel ->
                                    ChannelRow(
                                        channel = channel,
                                        showLogo = showLogos,
                                        isFavorite = favoriteUrls.contains(channel.url),
                                        onClick = { onPlay(channel) },
                                        onToggleFavorite = { onToggleFavorite(channel) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelGrid(
    grouped: Map<String, List<Channel>>,
    showLogos: Boolean,
    favoriteUrls: Set<String>,
    columns: Int,
    horizontalPadding: Int,
    onPlay: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(
            start = horizontalPadding.dp,
            end = horizontalPadding.dp,
            top = 4.dp,
            bottom = 20.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        grouped.forEach { (group, channels) ->
            item(
                key = "grid_header_$group",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                GroupHeader(name = group, count = channels.size)
            }
            gridItemsIndexed(
                items = channels,
                key = { index, channel -> "grid_${group}_${index}_${channel.url.hashCode()}" },
            ) { _, channel ->
                ChannelGridCard(
                    channel = channel,
                    showLogo = showLogos,
                    isFavorite = favoriteUrls.contains(channel.url),
                    onClick = { onPlay(channel) },
                    onToggleFavorite = { onToggleFavorite(channel) },
                )
            }
        }
    }
}

@Composable
private fun ChannelGridCard(
    channel: Channel,
    showLogo: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 124.dp)
            .clip(shape)
            .background(
                if (focused) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) Accent else Color.Transparent,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel = channel, showLogo = showLogo)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                    tint = if (isFavorite) Accent else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = channel.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.size(2.dp))
        Text(
            text = channel.group ?: "Live TV",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GroupHeader(name: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Accent,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatCount(count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    showLogo: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.01f else 1f, label = "channelScale")
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (focused) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) Accent else Color.Transparent,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelLogo(channel = channel, showLogo = showLogo)

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                channel.quality?.let { quality -> Pill(text = quality) }
                TruncatedMeta(
                    text = channel.group?.takeIf { it.isNotBlank() } ?: "Live TV",
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }

        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                tint = if (isFavorite) Accent else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }

        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun ChannelLogo(channel: Channel, showLogo: Boolean) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = channel.name.take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Accent,
        )
        val logo = channel.logo
        if (showLogo && !logo.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(logo)
                    .size(92, 92)
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
