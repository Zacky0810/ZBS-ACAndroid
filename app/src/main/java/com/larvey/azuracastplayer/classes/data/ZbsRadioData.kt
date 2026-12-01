package com.larvey.azuracastplayer.classes.data

import com.google.gson.annotations.SerializedName

data class ZbsStationDto(
  val id: Long? = null,
  val name: String? = null,
  val shortcode: String? = null,
  val description: String? = null,
  @SerializedName("listen_url")
  val listenUrl: String? = null,
  @SerializedName("public_player_url")
  val publicPlayerUrl: String? = null,
  val mounts: List<ZbsMountDto>? = null,
  @SerializedName("hls_url")
  val hlsUrl: String? = null,
  @SerializedName("hls_enabled")
  val hlsEnabled: Boolean? = null,
  @SerializedName("hls_is_default")
  val hlsIsDefault: Boolean? = null,
  val timezone: String? = null
)

data class ZbsMountDto(
  val id: Long? = null,
  val name: String? = null,
  val url: String? = null,
  val bitrate: Int? = null,
  val format: String? = null,
  val path: String? = null,
  @SerializedName("is_default")
  val isDefault: Boolean? = null
)

data class ZbsNowPlayingDto(
  val station: ZbsStationDto? = null,
  val listeners: ZbsListenersDto? = null,
  val live: ZbsLiveDto? = null,
  @SerializedName("now_playing")
  val nowPlaying: ZbsCurrentTrackDto? = null,
  @SerializedName("playing_next")
  val playingNext: ZbsQueuedTrackDto? = null,
  @SerializedName("song_history")
  val songHistory: List<ZbsHistoryTrackDto>? = null,
  @SerializedName("is_online")
  val isOnline: Boolean? = null
)

data class ZbsListenersDto(
  val total: Int? = null,
  val unique: Int? = null,
  val current: Int? = null
)

data class ZbsLiveDto(
  @SerializedName("is_live")
  val isLive: Boolean? = null,
  @SerializedName("streamer_name")
  val streamerName: String? = null,
  @SerializedName("broadcast_start")
  val broadcastStart: Long? = null,
  val art: String? = null
)

data class ZbsCurrentTrackDto(
  @SerializedName("played_at")
  val playedAt: Long? = null,
  val duration: Number? = null,
  val elapsed: Number? = null,
  val remaining: Number? = null,
  val song: ZbsSongDto? = null
)

data class ZbsQueuedTrackDto(
  val duration: Number? = null,
  val song: ZbsSongDto? = null
)

data class ZbsHistoryTrackDto(
  @SerializedName("played_at")
  val playedAt: Long? = null,
  val duration: Number? = null,
  val song: ZbsSongDto? = null
)

data class ZbsSongDto(
  val id: String? = null,
  val art: String? = null,
  val text: String? = null,
  val artist: String? = null,
  val title: String? = null,
  val album: String? = null,
  val genre: String? = null,
  val isrc: String? = null,
  @SerializedName("custom_fields")
  val customFields: List<String>? = null
)

fun ZbsSongDto.toStationSong(): Song = Song(
  id = id.orEmpty(),
  art = art.orEmpty(),
  text = text ?: listOfNotNull(artist, title, album).filter(String::isNotBlank).joinToString(" - "),
  artist = artist.orEmpty(),
  title = title.orEmpty(),
  album = album.orEmpty(),
  genre = genre.orEmpty(),
  isrc = isrc
)

fun ZbsCurrentTrackDto.toStationNowPlaying(): NowPlaying? {
  val currentSong = song ?: return null
  return NowPlaying(
    playedAt = playedAt ?: 0L,
    duration = duration ?: 0,
    song = currentSong.toStationSong(),
    elapsed = elapsed ?: 0,
    remaining = remaining ?: 0
  )
}

fun ZbsQueuedTrackDto.toStationPlayingNext(): PlayingNext? {
  val nextSong = song ?: return null
  return PlayingNext(
    duration = duration ?: 0,
    song = nextSong.toStationSong()
  )
}

fun ZbsHistoryTrackDto.toStationSongHistory(): SongHistory? {
  val historySong = song ?: return null
  return SongHistory(
    playedAt = playedAt ?: 0L,
    duration = duration ?: 0,
    song = historySong.toStationSong()
  )
}
