package com.example.videostreamingapp.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.presentation.home.HomeViewModel
import com.example.videostreamingapp.presentation.videos.VideosViewModel
import com.example.videostreamingapp.presentation.videos.VideosUiState
import com.example.videostreamingapp.ui.components.MetaChip
import com.example.videostreamingapp.ui.components.PlayCircleIcon
import com.example.videostreamingapp.ui.components.PosterCard
import com.example.videostreamingapp.ui.components.PosterRow
import com.example.videostreamingapp.ui.components.RatingChip
import com.example.videostreamingapp.ui.components.SectionHeader
import com.example.videostreamingapp.ui.theme.HeroGradient
import com.example.videostreamingapp.ui.theme.OnSurfaceLow
import com.example.videostreamingapp.ui.theme.OnSurfaceMid
import com.example.videostreamingapp.ui.theme.Surface0
import com.example.videostreamingapp.ui.theme.Surface1

/**
 * Modern streaming-app home. Sections:
 *   - Hero (largest movie by rating)
 *   - Continue Watching (recently watched, fed by VideosViewModel state)
 *   - Recently Added
 *   - Movies
 *   - TV Shows
 *   - Categories
 *
 * Uses poster carousels, dark surface, rounded corners (16-24dp).
 */
@Composable
fun HomeScreenV2(
    videosState: VideosUiState,
    recentlyWatched: List<VideoItem> = emptyList(),
    onRefresh: () -> Unit,
    onSearch: (String) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onSignOut: () -> Unit
) {
    val queryState = remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModernTopBar(onSignOut = onSignOut)

            ModernSearchBar(
                value = queryState.value,
                onChange = {
                    queryState.value = it
                    onSearch(it)
                },
                onClear = {
                    queryState.value = ""
                    onSearch("")
                }
            )

            when {
                videosState.isLoading && videosState.videos.isEmpty() -> ModernLoading()
                videosState.videos.isEmpty() -> ModernEmptyState(message = videosState.errorMessage)
                else -> ModernContent(
                    videos = videosState.videos,
                    recentlyWatched = recentlyWatched,
                    onVideoClick = onVideoClick
                )
            }
        }
    }

    // UI log: confirm rendered count whenever the state changes
    LaunchedEffect(videosState.videos.size, videosState.errorMessage) {
        Log.i(
            JellyfinRepository.LOG_TAG_UI,
            "HomeScreen: rendering items=${videosState.videos.size} error='${videosState.errorMessage}'"
        )
    }
}

@Composable
private fun ModernTopBar(onSignOut: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            Spacer(Modifier.size(10.dp))
            Text(
                text = "StreamVault",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        IconButton(onClick = onSignOut) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = "Sign out",
                tint = OnSurfaceMid
            )
        }
    }
}

@Composable
private fun ModernSearchBar(
    value: String,
    onChange: (String) -> Unit,
    onClear: () -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        placeholder = { Text("Search titles, genres…", color = OnSurfaceLow) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = OnSurfaceMid
            )
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear",
                        tint = OnSurfaceMid
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            cursorColor = MaterialTheme.colorScheme.primary,
            focusedContainerColor = Surface1,
            unfocusedContainerColor = Surface1
        )
    )
}

@Composable
private fun ModernContent(
    videos: List<VideoItem>,
    recentlyWatched: List<VideoItem>,
    onVideoClick: (VideoItem) -> Unit
) {
    val hero = remember(videos) { videos.maxByOrNull { it.rating } ?: videos.firstOrNull() }
    val movies = remember(videos) { videos.filter { it.type == "Movie" } }
    val shows = remember(videos) { videos.filter { it.type == "Series" } }
    val recentlyAdded = remember(videos) { videos.takeLast(8).reversed() }
    val categories = remember(videos) {
        videos.flatMap { it.genres }.distinct().take(8)
    }

    val safeClick: (VideoItem) -> Unit = { item ->
        android.util.Log.i(
            "PLAYER_DEBUG",
            "HomeScreen.onVideoClick: title='${item.title}' id='${item.id}' jellyfinItemId='${item.jellyfinItemId}'"
        )
        onVideoClick(item)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp)
    ) {
        if (hero != null) {
            item { HeroBanner(item = hero, onPlay = { safeClick(hero) }) }
            item { Spacer(Modifier.height(12.dp)) }
        }

        if (recentlyWatched.isNotEmpty()) {
            item {
                SectionHeader(title = "Continue Watching")
            }
            item { PosterRow(items = recentlyWatched, onItemClick = safeClick) }
        }

        if (recentlyAdded.isNotEmpty()) {
            item {
                SectionHeader(title = "Recently Added")
            }
            item { PosterRow(items = recentlyAdded, onItemClick = safeClick) }
        }

        if (movies.isNotEmpty()) {
            item {
                SectionHeader(title = "Movies")
            }
            item { PosterRow(items = movies, onItemClick = safeClick) }
        }

        if (shows.isNotEmpty()) {
            item {
                SectionHeader(title = "TV Shows")
            }
            item { PosterRow(items = shows, onItemClick = safeClick) }
        }

        if (categories.isNotEmpty()) {
            item {
                SectionHeader(title = "Categories")
            }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(categories) { cat ->
                        MetaChip(
                            label = cat,
                            background = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun HeroBanner(item: VideoItem, onPlay: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(420.dp)
    ) {
        if (item.backdropUrl.isNotBlank() || item.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = item.backdropUrl.ifBlank { item.thumbnailUrl },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HeroGradient)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp)
        ) {
            MetaChip(label = "FEATURED")
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2
            )
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceMid,
                    maxLines = 3
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.rating > 0.0) {
                    RatingChip(rating = item.rating)
                    Spacer(Modifier.size(8.dp))
                }
                if (item.year > 0) {
                    MetaChip(label = item.year.toString())
                    Spacer(Modifier.size(8.dp))
                }
                if (item.runtimeMinutes > 0) {
                    MetaChip(label = "${item.runtimeMinutes} min")
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Play")
                }
                Surface(
                    color = Color(0x33FFFFFF),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable(onClick = onPlay)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("My List")
                    }
                }
            }
        }
    }
}

@Composable
private fun ModernLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ModernEmptyState(message: String?) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            PlayCircleIcon(size = 72.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "No movies yet",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message?.takeIf { it.isNotBlank() }
                    ?: "Ask an admin to sync the Jellyfin library.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnSurfaceMid
            )
        }
    }
}