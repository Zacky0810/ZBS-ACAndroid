package com.larvey.azuracastplayer.ui.mainActivity.radios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.zbsuk.radioplayer.R
import com.larvey.azuracastplayer.api.ZbsRadioRepository
import com.larvey.azuracastplayer.api.ZbsStationCatalogEntry
import com.larvey.azuracastplayer.classes.data.ZbsHistoryTrackDto
import com.larvey.azuracastplayer.classes.data.ZbsNowPlayingDto
import com.larvey.azuracastplayer.classes.data.ZbsSongDto
import com.larvey.azuracastplayer.state.PlayerState
import com.larvey.azuracastplayer.ui.mainActivity.MainActivityViewModel

private val ElectroCyan = Color(0xFF00F7FF)
private val ElectricBlue = Color(0xFF1C00FF)
private val WavePurple = Color(0xFF6225DA)
private val NeonMagenta = Color(0xFFF200FF)
private val CardBackground = Color(0xFF100D1C)
private const val RADIO_LOGO_URL =
  "https://radio.zbsgb.co.uk/static/uploads/browser_icon/original.1787628872.png"

@Composable
fun RadioScreen(
  innerPadding: PaddingValues,
  viewModel: MainActivityViewModel,
  playerState: PlayerState?,
  player: Player?,
  stationsOnly: Boolean = false
) {
  val stations = viewModel.zbsStations.value
  val nowPlayingById = viewModel.zbsNowPlaying.value
  val activePlayerUrl = playerState?.currentMediaItem?.localConfiguration?.uri?.toString()
    ?: playerState?.currentMediaItem?.mediaId
  val playingEntry = stations.firstOrNull { entry ->
    val detail = entry.details
    detail != null && ZbsRadioRepository.preferredStream(detail)?.url == activePlayerUrl
  }
  val activeId = viewModel.nowPlayingData.selectedZbsStationId.value
    ?: playingEntry?.listing?.id
    ?: stations.firstOrNull()?.listing?.id
  val selectedEntry = stations.firstOrNull { it.listing.id == activeId }
  val currentData = activeId?.let(nowPlayingById::get)
  val isSelectedStreamPlaying = selectedEntry?.details?.let { detail ->
    ZbsRadioRepository.preferredStream(detail)?.url == activePlayerUrl
  } == true && playerState?.isPlaying == true
  val isSelectedStreamActive = selectedEntry?.details?.let { detail ->
    ZbsRadioRepository.preferredStream(detail)?.url == activePlayerUrl
  } == true && playerState?.currentMediaItem != null
  val context = LocalContext.current

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            Color(0xFF090714),
            Color(0xFF0C0918),
            Color(0xFF080712)
          )
        )
      )
      .padding(top = innerPadding.calculateTopPadding())
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      AsyncImage(
        model = ImageRequest.Builder(context)
          .data(RADIO_LOGO_URL)
          .crossfade(true)
          .build(),
        contentDescription = "ZBS Radio logo",
        contentScale = ContentScale.Fit,
        error = painterResource(R.drawable.azuracast),
        modifier = Modifier
          .size(54.dp)
          .clip(CircleShape)
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(start = 12.dp)
      ) {
        Text(
          "ZBS RADIO",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.ExtraBold,
          color = Color.White
        )
        Text(
          "ELECTRO WAVE",
          style = MaterialTheme.typography.labelMedium,
          color = ElectroCyan
        )
      }
      IconButton(
        onClick = viewModel::refreshZbsRadioData,
        enabled = !viewModel.zbsCatalogLoading.value
      ) {
        if (viewModel.zbsCatalogLoading.value || viewModel.zbsNowPlayingLoading.value) {
          CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = ElectroCyan,
            strokeWidth = 2.dp
          )
        } else {
          Icon(
            Icons.Rounded.Refresh,
            contentDescription = "Refresh radio data",
            tint = ElectroCyan
          )
        }
      }
    }

    if (viewModel.zbsCatalogLoading.value && stations.isEmpty()) {
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp),
        color = ElectroCyan,
        trackColor = WavePurple
      )
    }

    androidx.compose.foundation.lazy.LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        start = 16.dp,
        top = 8.dp,
        end = 16.dp,
        bottom = innerPadding.calculateBottomPadding() + 24.dp
      ),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      if (viewModel.zbsCatalogError.value != null && stations.isEmpty()) {
        item {
          ErrorCard(
            message = "Could not load ZBS stations: ${viewModel.zbsCatalogError.value}",
            onRetry = viewModel::refreshZbsRadioData
          )
        }
      }

      if (!stationsOnly) {
        item {
          NowPlayingCard(
            entry = selectedEntry,
            data = currentData,
            playerState = playerState,
            isSelectedStreamPlaying = isSelectedStreamPlaying,
            isSelectedStreamActive = isSelectedStreamActive,
            playbackError = viewModel.zbsPlaybackError.value,
            onPlayPause = {
              when {
                isSelectedStreamPlaying -> player?.pause()
                isSelectedStreamActive -> player?.play()
                selectedEntry != null -> viewModel.playZbsStation(selectedEntry, player)
              }
            }
          )
        }
      }

      if (!stationsOnly && viewModel.zbsNowPlayingError.value != null) {
        item {
          ErrorCard(
            message = if (nowPlayingById.isEmpty()) {
              "Now Playing is temporarily unavailable: ${viewModel.zbsNowPlayingError.value}"
            } else {
              "Could not refresh Now Playing. Showing the last available update: ${viewModel.zbsNowPlayingError.value}"
            },
            onRetry = viewModel::refreshZbsRadioData
          )
        }
      }

      item {
        SectionTitle(
          if (stationsOnly) "ZBS Radio stations" else "Available stations",
          "Live from ZBS Radio"
        )
      }
      if (stations.isEmpty() && !viewModel.zbsCatalogLoading.value) {
        item {
          Text(
            "No public stations were returned. Pull to refresh or try again.",
            color = Color(0xFFBFB7D2),
            modifier = Modifier.padding(horizontal = 4.dp)
          )
        }
      }
      items(
        count = stations.size,
        key = { index -> stations[index].listing.id ?: stations[index].listing.shortcode ?: index }
      ) { index ->
        val entry = stations[index]
        StationCard(
          entry = entry,
          nowPlaying = entry.listing.id?.let(nowPlayingById::get),
          selected = entry.listing.id == activeId,
          onClick = {
            viewModel.playZbsStation(entry, player)
          }
        )
      }

      if (!stationsOnly) {
        item { SectionTitle("Recently played", selectedEntry?.listing?.name ?: "Select a station") }
        val history = currentData?.songHistory.orEmpty()
        if (history.isEmpty()) {
          item {
            Surface(
              color = CardBackground,
              shape = RoundedCornerShape(18.dp),
              border = BorderStroke(1.dp, WavePurple.copy(alpha = 0.35f))
            ) {
              Text(
                "Recent tracks will appear here when the station reports its listening history.",
                color = Color(0xFFBFB7D2),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp)
              )
            }
          }
        } else {
          items(
            count = history.size,
            key = { index ->
              val item = history[index]
              "${activeId}-${item.playedAt}-${item.song?.id ?: index}"
            }
          ) { index ->
            HistoryCard(history[index])
          }
        }
      }
    }
  }
}

@Composable
private fun NowPlayingCard(
  entry: ZbsStationCatalogEntry?,
  data: ZbsNowPlayingDto?,
  playerState: PlayerState?,
  isSelectedStreamPlaying: Boolean,
  isSelectedStreamActive: Boolean,
  playbackError: String?,
  onPlayPause: () -> Unit
) {
  val song = data?.nowPlaying?.song
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
  ) {
    Box(
      modifier = Modifier
        .background(
          Brush.linearGradient(
            listOf(
              Color(0xFF211044),
              Color(0xFF12142F),
              Color(0xFF0D2732)
            )
          )
        )
        .padding(18.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            "NOW PLAYING",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ElectroCyan
          )
          Spacer(Modifier.weight(1f))
          StatusPill(
            label = when {
              data?.live?.isLive == true -> "ON AIR"
              data?.isOnline == true -> "LIVE STREAM"
              data?.isOnline == false -> "OFFLINE"
              else -> "READY"
            },
            active = data?.isOnline == true
          )
        }

        BoxWithConstraints {
          val artSize = if (maxWidth < 430.dp) 134.dp else 184.dp
          Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            TrackArtwork(
              art = song?.art,
              modifier = Modifier
                .size(artSize)
                .aspectRatio(1f),
                prominent = true
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                entry?.details?.name ?: entry?.listing?.name ?: "ZBS Radio",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFD8CCFF),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                song?.title?.takeIf(String::isNotBlank)
                  ?: song?.text?.takeIf(String::isNotBlank)
                  ?: "No track information",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                song?.artist?.takeIf(String::isNotBlank) ?: "Artist unavailable",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFDED8EC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              song?.album?.takeIf(String::isNotBlank)?.let {
                Text(
                  it,
                  style = MaterialTheme.typography.bodySmall,
                  color = Color(0xFFAAA0BF),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            Icons.Rounded.Headphones,
            contentDescription = null,
            tint = ElectroCyan,
            modifier = Modifier.size(18.dp)
          )
          Text(
            data?.listeners?.current?.let { "$it listening" } ?: "Listener count unavailable",
            color = Color(0xFFD8CCFF),
            style = MaterialTheme.typography.labelMedium
          )
          if (data?.live?.isLive == true) {
            Text(
              "•  ${data.live.streamerName?.takeIf(String::isNotBlank) ?: "Live DJ"}",
              color = Color.White,
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          } else if (data?.live?.streamerName?.isNotBlank() == true) {
            Text(
              "•  ${data.live.streamerName}",
              color = Color(0xFFD8CCFF),
              style = MaterialTheme.typography.labelMedium
            )
          }
          Spacer(Modifier.weight(1f))
          Button(
            onClick = onPlayPause,
            enabled = entry?.details != null,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
              containerColor = ElectroCyan,
              contentColor = Color(0xFF001719),
              disabledContainerColor = Color(0xFF343047),
              disabledContentColor = Color(0xFF9991A9)
            )
          ) {
            val isBuffering = playerState?.isLoading == true
            if (isBuffering) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color(0xFF001719),
                strokeWidth = 2.dp
              )
            } else {
              Icon(
                imageVector = if (isSelectedStreamPlaying) {
                  Icons.Rounded.Pause
                } else {
                  Icons.Rounded.PlayArrow
                },
                contentDescription = if (isSelectedStreamPlaying) {
                  "Pause radio"
                } else {
                  "Play radio"
                }
              )
            }
            Text(
              if (isSelectedStreamPlaying) "Pause" else if (isSelectedStreamActive) "Resume" else "Listen"
            )
          }
        }

        data?.playingNext?.song?.let { next ->
          Text(
            "UP NEXT  ·  ${next.title?.takeIf(String::isNotBlank) ?: "Track information unavailable"}" +
              (next.artist?.takeIf(String::isNotBlank)?.let { " — $it" } ?: ""),
            color = Color(0xFFD8CCFF),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }

        playbackError?.let {
          Text(
            it,
            color = Color(0xFFFF8F9D),
            style = MaterialTheme.typography.bodySmall
          )
        }
        playerState?.playerError?.let {
          Text(
            "Playback failed${playerState.currentMediaItem?.localConfiguration?.uri?.toString()?.let { url -> " for $url" } ?: ""}: " +
              (it.message ?: "The stream could not be played"),
            color = Color(0xFFFF8F9D),
            style = MaterialTheme.typography.bodySmall
          )
        }
      }
    }
  }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
  Column(modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp)) {
    Text(
      title,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = Color.White
    )
    Text(
      subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = Color(0xFFAAA0BF)
    )
  }
}

@Composable
private fun StationCard(
  entry: ZbsStationCatalogEntry,
  nowPlaying: ZbsNowPlayingDto?,
  selected: Boolean,
  onClick: () -> Unit
) {
  val detail = entry.details
  val stream = detail?.let(ZbsRadioRepository::preferredStream)
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
    color = if (selected) Color(0xFF19152A) else CardBackground,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(
      if (selected) 1.5.dp else 1.dp,
      if (selected) ElectroCyan.copy(alpha = 0.8f) else WavePurple.copy(alpha = 0.32f)
    )
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      TrackArtwork(
        art = nowPlaying?.nowPlaying?.song?.art,
        modifier = Modifier.size(58.dp),
        prominent = false
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 12.dp)
      ) {
        Text(
          entry.details?.name ?: entry.listing.name ?: "ZBS station",
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          nowPlaying?.nowPlaying?.song?.title?.takeIf(String::isNotBlank)
            ?: entry.details?.description
            ?: entry.listing.description
            ?: "Track information unavailable",
          color = Color(0xFFBFB7D2),
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          when {
            detail == null -> entry.detailError ?: "Station stream details unavailable"
            stream == null -> "No valid stream URL in station details"
            stream.bitrate != null -> "${stream.format ?: stream.name} · ${stream.bitrate} kbps"
            else -> stream.format ?: stream.name
          },
          color = if (detail == null || stream == null) {
            Color(0xFFFF8F9D)
          } else {
            ElectroCyan.copy(alpha = 0.9f)
          },
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (selected) {
        StatusPill("SELECTED", active = true)
      } else {
        Icon(
          Icons.Rounded.Radio,
          contentDescription = "Select station",
          tint = Color(0xFF9A8BB8)
        )
      }
    }
  }
}

@Composable
private fun HistoryCard(track: ZbsHistoryTrackDto) {
  HistoryTrackContent(track.song)
}

@Composable
private fun HistoryTrackContent(song: ZbsSongDto?) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = CardBackground,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, WavePurple.copy(alpha = 0.28f))
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      TrackArtwork(song?.art, Modifier.size(56.dp), prominent = false)
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 12.dp)
      ) {
        Text(
          song?.title?.takeIf(String::isNotBlank) ?: song?.text?.takeIf(String::isNotBlank)
            ?: "Unknown track",
          color = Color.White,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          song?.artist?.takeIf(String::isNotBlank) ?: "Artist unavailable",
          color = Color(0xFFBFB7D2),
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        song?.album?.takeIf(String::isNotBlank)?.let {
          Text(
            it,
            color = Color(0xFF8F84A8),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
private fun TrackArtwork(art: String?, modifier: Modifier, prominent: Boolean) {
  val context = LocalContext.current
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(if (prominent) 20.dp else 14.dp))
      .background(
        Brush.linearGradient(listOf(ElectricBlue, WavePurple, NeonMagenta)),
        RoundedCornerShape(if (prominent) 20.dp else 14.dp)
      ),
    contentAlignment = Alignment.Center
  ) {
    if (!art.isNullOrBlank()) {
      AsyncImage(
        model = ImageRequest.Builder(context)
          .data(art)
          .crossfade(true)
          .build(),
        contentDescription = "Track artwork",
        contentScale = ContentScale.Crop,
        error = painterResource(R.drawable.image_loading_failed_dark),
        modifier = Modifier.fillMaxSize()
      )
    } else {
      Icon(
        Icons.Rounded.Radio,
        contentDescription = null,
        tint = ElectroCyan,
        modifier = Modifier.size(if (prominent) 54.dp else 26.dp)
      )
    }
  }
}

@Composable
private fun StatusPill(label: String, active: Boolean) {
  Surface(
    color = if (active) ElectroCyan.copy(alpha = 0.14f) else WavePurple.copy(alpha = 0.22f),
    shape = RoundedCornerShape(50),
    border = BorderStroke(
      1.dp,
      if (active) ElectroCyan.copy(alpha = 0.65f) else NeonMagenta.copy(alpha = 0.42f)
    )
  ) {
    Text(
      label,
      color = if (active) ElectroCyan else Color(0xFFD8CCFF),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
    )
  }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
  Surface(
    color = Color(0xFF21121C),
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, Color(0xFFFF8F9D).copy(alpha = 0.55f))
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(message, color = Color(0xFFFFB8C0), style = MaterialTheme.typography.bodyMedium)
      Button(onClick = onRetry) { Text("Retry") }
    }
  }
}
