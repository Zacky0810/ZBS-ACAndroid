package com.larvey.azuracastplayer.classes.models

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_MUSIC
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_RADIO_STATION
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.larvey.azuracastplayer.api.ApiResult
import com.larvey.azuracastplayer.api.AzuraCastRepository
import com.larvey.azuracastplayer.api.ZbsRadioRepository
import com.larvey.azuracastplayer.classes.data.StationJSON
import com.larvey.azuracastplayer.classes.data.ZbsNowPlayingDto
import com.larvey.azuracastplayer.utils.fixHttps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val TAG = "NowPlayingData"

/**
 * App-wide singleton holding the "what is playing right now" state bus.
 *
 * The Compose-observable fields below are read and written from both the UI
 * (Activity/ViewModels) and [com.larvey.azuracastplayer.session.MusicPlayerService];
 * they are the app's core wiring:
 * - [staticDataMap] — cache of every known station's now-playing metadata,
 *   keyed by (host, shortCode). Written here; read by the station list UI and
 *   discovery details.
 * - [staticData] — the currently-playing station's entry, set to the freshly-
 *   fetched data in [applyNowPlayingMetadata]. Read by the service's
 *   live-position math and the Now Playing UI.
 * - [nowPlayingURL]/[nowPlayingShortCode]/[nowPlayingMount] — the tuple
 *   identifying the active station. Written by [setPlaybackSource] and by the
 *   service (stop/onAddMediaItems/onDestroy).
 *
 * Threading: [applicationScope] runs on `Dispatchers.Main.immediate`, so all
 * state writes and all [Player] mutations happen on the main thread — the same
 * affinity the pre-repository Retrofit callbacks had. Public methods are safe
 * to call from any thread.
 */
class NowPlayingData(
  private val repository: AzuraCastRepository,
  private val applicationScope: CoroutineScope
) {

  val staticDataMap = mutableStateMapOf<Pair<String, String>, StationJSON>()

  val staticData = mutableStateOf<StationJSON?>(null)
  val zbsNowPlayingData = mutableStateOf<Map<Long, ZbsNowPlayingDto>>(emptyMap())
  val selectedZbsStationId = mutableStateOf<Long?>(null)
  private var zbsHostFallbackAttemptedForStationId: Long? = null

  var nowPlayingURL = mutableStateOf("")
  var nowPlayingShortCode = mutableStateOf("")
  var nowPlayingMount = mutableStateOf("")

  /**
   * Refreshes the active station's metadata and pushes it into [mediaPlayer].
   * With [reset] the player is also (re)prepared and started — this is the
   * "start playing a new station" path.
   */
  fun setMediaMetadata(
    url: String, shortCode: String, mediaPlayer: Player?, reset: Boolean? = false
  ) {
    // Capture the mount at call time (not at response time) — this matches
    // the pre-repository behavior where the mount was passed as a parameter
    // before the request was enqueued.
    val mountUri = nowPlayingMount.value
    applicationScope.launch {
      when (val result = repository.getNowPlayingData(
        url,
        shortCode
      )) {
        is ApiResult.Success -> applyNowPlayingMetadata(
          data = result.data,
          url = url,
          shortCode = shortCode,
          mountUri = mountUri,
          mediaPlayer = mediaPlayer,
          reset = reset == true
        )

        is ApiResult.Failure -> Log.e(
          TAG,
          "Failed to refresh metadata for $shortCode@$url: $result"
        )
      }
    }
  }

  /** Switches playback to [mountURI] and starts playing. */
  fun setPlaybackSource(
    mountURI: Uri,
    url: String,
    shortCode: String,
    mediaPlayer: Player?
  ) {
    mediaPlayer?.stop()
    selectedZbsStationId.value = null
    nowPlayingMount.value = mountURI.toString().fixHttps()
    nowPlayingURL.value = url
    nowPlayingShortCode.value = shortCode

    setMediaMetadata(
      url = url,
      shortCode = shortCode,
      mediaPlayer = mediaPlayer,
      reset = true
    )
  }

  /** Starts a ZBS stream using the already-validated station-detail URL. */
  fun setZbsPlaybackSource(
    streamUrl: String,
    stationId: Long,
    stationName: String,
    shortcode: String,
    nowPlaying: ZbsNowPlayingDto?,
    mediaPlayer: Player?
  ) {
    mediaPlayer?.stop()
    zbsHostFallbackAttemptedForStationId = null
    staticData.value = null
    nowPlayingMount.value = streamUrl
    nowPlayingURL.value = ""
    nowPlayingShortCode.value = shortcode
    selectedZbsStationId.value = stationId

    val song = nowPlaying?.nowPlaying?.song
    val metadata = MediaMetadata.Builder()
      .setMediaType(MEDIA_TYPE_RADIO_STATION)
      .setDisplayTitle(
        song?.title?.takeIf(String::isNotBlank)
          ?: song?.text?.takeIf(String::isNotBlank)
          ?: stationName
      )
      .setArtist(song?.artist?.takeIf(String::isNotBlank))
      .setAlbumTitle(song?.album?.takeIf(String::isNotBlank))
      .setArtworkUri(song?.art?.takeIf(String::isNotBlank)?.toUri())
      .build()
    val item = MediaItem.Builder()
      .setMediaId(streamUrl)
      .setUri(streamUrl.toUri())
      .setMediaMetadata(metadata)
      .build()
    mediaPlayer?.setMediaItem(item)
    mediaPlayer?.prepare()
    mediaPlayer?.play()
  }

  /** Retries the current ZBS stream with the corrected host once after a playback error. */
  fun tryZbsStreamHostFallback(mediaPlayer: Player): Boolean {
    val stationId = selectedZbsStationId.value ?: return false
    if (zbsHostFallbackAttemptedForStationId == stationId) return false
    val currentItem = mediaPlayer.currentMediaItem ?: return false
    val currentUrl = currentItem.localConfiguration?.uri?.toString()
      ?: currentItem.mediaId
    val fallbackUrl = ZbsRadioRepository.fallbackStreamUrl(currentUrl) ?: return false

    zbsHostFallbackAttemptedForStationId = stationId
    nowPlayingMount.value = fallbackUrl
    mediaPlayer.setMediaItem(
      currentItem.buildUpon()
        .setMediaId(fallbackUrl)
        .setUri(fallbackUrl.toUri())
        .build()
    )
    mediaPlayer.prepare()
    mediaPlayer.play()
    return true
  }

  /** Fetches a station's metadata into [staticDataMap] (list/grid display). */
  fun getStationInformation(url: String, shortCode: String) {
    applicationScope.launch {
      when (val result = repository.getNowPlayingData(
        url,
        shortCode
      )) {
        is ApiResult.Success -> staticDataMap[Pair(
          url,
          shortCode
        )] = result.data

        is ApiResult.Failure -> Log.e(
          TAG,
          "Failed to fetch station data for $shortCode@$url: $result"
        )
      }
    }
  }

  /**
   * Applies freshly-fetched station [data] to the state bus and the player.
   * Runs on the main thread ([applicationScope]) — required by Media3.
   */
  @OptIn(UnstableApi::class)
  private fun applyNowPlayingMetadata(
    data: StationJSON,
    url: String,
    shortCode: String,
    mountUri: String,
    mediaPlayer: Player?,
    reset: Boolean
  ) {
    // Set the currently-playing snapshot and the per-station cache to the freshly-fetched data.
    // The previous `staticData.value = staticDataMap.put(...)` used put()'s return — which is the
    // OLD value for the key, not the new one — so staticData lagged one fetch behind the player
    // metadata. That was a bug (put()'s return was misread as the new value), not a deliberate delay.
    staticData.value = data
    staticDataMap[Pair(
      url,
      shortCode
    )] = data

    // Some stations occasionally send an empty title/artist for the current song; fall back to
    // explicit placeholders so the UI/notification/Android Auto never show a blank (or "null").
    val songTitle = data.nowPlaying.song.title.ifBlank { "No title" }
    val songArtist = data.nowPlaying.song.artist.ifBlank { "No artist" }

    val metaData = MediaMetadata.Builder()
      .setMediaType(MEDIA_TYPE_MUSIC) // Hint for session consumers (e.g. Android Auto content styling).
      .setDisplayTitle(songTitle)
      .setSubtitle(songArtist) // Android Auto renders the subtitle as the artist line.
      .setArtist(songArtist)
      .setAlbumTitle(data.nowPlaying.song.album)
      .setAlbumArtist(songArtist)
      .setDescription(data.nowPlaying.song.album) // Android Auto renders the description as the album line.
      .setGenre(data.nowPlaying.song.genre)
      .setArtworkUri(data.nowPlaying.song.art.fixHttps().toUri())
      .setDurationMs(data.nowPlaying.duration.toLong() * 1000) // AzuraCast reports seconds; Media3 expects milliseconds.
      .build()

    val newMedia = MediaItem.Builder()
      .setMediaId(mountUri)
      .setMediaMetadata(metaData)
      .build()

    val mediaItems = listOf(newMedia)

    val updatedMediaItems =
      mediaItems.map { it.buildUpon().setUri(it.mediaId).build() }.toMutableList()

    mediaPlayer?.replaceMediaItem(
      0,
      updatedMediaItems[0]
    )

    if (reset) {
      mediaPlayer?.prepare()
      mediaPlayer?.play()
    }
  }
}
