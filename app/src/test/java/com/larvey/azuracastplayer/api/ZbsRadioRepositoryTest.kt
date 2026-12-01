package com.larvey.azuracastplayer.api

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.larvey.azuracastplayer.classes.data.ZbsCurrentTrackDto
import com.larvey.azuracastplayer.classes.data.ZbsHistoryTrackDto
import com.larvey.azuracastplayer.classes.data.ZbsMountDto
import com.larvey.azuracastplayer.classes.data.ZbsNowPlayingDto
import com.larvey.azuracastplayer.classes.data.ZbsQueuedTrackDto
import com.larvey.azuracastplayer.classes.data.ZbsSongDto
import com.larvey.azuracastplayer.classes.data.ZbsStationDto
import com.larvey.azuracastplayer.classes.data.toStationNowPlaying
import com.larvey.azuracastplayer.classes.data.toStationPlayingNext
import com.larvey.azuracastplayer.classes.data.toStationSongHistory
import org.junit.Test

class ZbsRadioRepositoryTest {

  @Test
  fun `selects default mount from station details without rewriting its URL`() {
    val details = ZbsStationDto(
      listenUrl = "https://radio.zbgb.co.uk/listen/havant/radio.mp3",
      mounts = listOf(
        ZbsMountDto(
          name = "Default MP3",
          url = "https://radio.zbgb.co.uk/listen/havant/radio.mp3",
          bitrate = 192,
          format = "mp3",
          isDefault = true
        )
      )
    )

    val choice = ZbsRadioRepository.preferredStream(details)

    assertThat(choice?.url).isEqualTo("https://radio.zbgb.co.uk/listen/havant/radio.mp3")
    assertThat(choice?.bitrate).isEqualTo(192)
  }

  @Test
  fun `selects configured default HLS stream`() {
    val details = ZbsStationDto(
      mounts = listOf(
        ZbsMountDto(url = "https://radio.example.test/live.mp3", isDefault = true)
      ),
      hlsUrl = "https://radio.example.test/live.m3u8",
      hlsEnabled = true,
      hlsIsDefault = true
    )

    assertThat(ZbsRadioRepository.preferredStream(details)?.url)
      .isEqualTo("https://radio.example.test/live.m3u8")
  }

  @Test
  fun `rejects malformed or hostless stream URLs`() {
    assertThat(
      ZbsRadioRepository.preferredStream(
        ZbsStationDto(listenUrl = "https://")
      )
    ).isNull()
  }

  @Test
  fun `maps available and missing now-playing fields safely`() {
    val song = ZbsSongDto(title = "Neon Lights", artist = "ZBS")

    assertThat(ZbsCurrentTrackDto(song = song).toStationNowPlaying()?.song?.title)
      .isEqualTo("Neon Lights")
    assertThat(ZbsQueuedTrackDto(song = song).toStationPlayingNext()?.song?.artist)
      .isEqualTo("ZBS")
    assertThat(ZbsHistoryTrackDto(song = song).toStationSongHistory()?.song?.art).isEmpty()
    assertThat(ZbsCurrentTrackDto().toStationNowPlaying()).isNull()
    assertThat(ZbsQueuedTrackDto().toStationPlayingNext()).isNull()
    assertThat(ZbsHistoryTrackDto().toStationSongHistory()).isNull()
  }

  @Test
  fun `parses public now-playing and song-history response`() {
    val json = """
      {
        "station": {"id": 7, "name": "KISS FM"},
        "listeners": {"total": 3, "unique": 2, "current": 3},
        "live": {"is_live": false, "streamer_name": ""},
        "now_playing": {
          "played_at": 123,
          "duration": 206.18,
          "elapsed": 12.5,
          "remaining": 193.68,
          "song": {
            "title": "Bam Bam",
            "artist": "Camila Cabello",
            "album": "Familia",
            "art": "https://radio.example.test/art.jpg",
            "lyrics": ""
          }
        },
        "playing_next": {"song": {"title": "Next", "artist": "Artist"}},
        "song_history": [
          {
            "played_at": 100,
            "duration": 180,
            "song": {"title": "Previous", "artist": "Singer"}
          }
        ],
        "is_online": true
      }
    """.trimIndent()

    val response = Gson().fromJson(json, ZbsNowPlayingDto::class.java)

    assertThat(response.station?.id).isEqualTo(7L)
    assertThat(response.nowPlaying?.song?.title).isEqualTo("Bam Bam")
    assertThat(response.nowPlaying?.elapsed?.toDouble() ?: 0.0).isWithin(0.001).of(12.5)
    assertThat(response.playingNext?.song?.title).isEqualTo("Next")
    assertThat(response.songHistory?.single()?.song?.artist).isEqualTo("Singer")
    assertThat(response.songHistory?.single()?.toStationSongHistory()?.playedAt).isEqualTo(100L)
    assertThat(response.isOnline).isTrue()
  }
}
