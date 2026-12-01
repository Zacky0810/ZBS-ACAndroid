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
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import retrofit2.Response

class ZbsRadioRepositoryTest {

  @Test
  fun `uses corrected host from station details for the initial stream attempt`() {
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

    assertThat(choice?.url).isEqualTo("https://radio.zbsgb.co.uk/listen/havant/radio.mp3")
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
  fun `preserves stream URLs that do not use the known incorrect host`() {
    val url = "https://streams.example.test/listen/station/live.mp3"
    val details = ZbsStationDto(
      mounts = listOf(ZbsMountDto(url = url, isDefault = true))
    )

    assertThat(ZbsRadioRepository.preferredStream(details)?.url).isEqualTo(url)
  }

  @Test
  fun `corrected host fallback preserves stream path and query`() {
    assertThat(
      ZbsRadioRepository.fallbackStreamUrl(
        "https://radio.zbgb.co.uk/listen/havant/radio.mp3?source=app"
      )
    ).isEqualTo(
      "https://radio.zbsgb.co.uk/listen/havant/radio.mp3?source=app"
    )
  }

  @Test
  fun `does not rewrite unrelated fallback hosts`() {
    assertThat(
      ZbsRadioRepository.fallbackStreamUrl("https://streams.example.test/live.mp3")
    ).isNull()
  }

  @Test
  fun `retries station details after rate limiting`() = runTest {
    val api = object : ZbsRadioApi {
      var detailRequests = 0

      override suspend fun getStations(): Response<List<ZbsStationDto>> =
        Response.success(listOf(ZbsStationDto(id = 1)))

      override suspend fun getStationDetails(stationId: Long): Response<ZbsStationDto> {
        detailRequests++
        return if (detailRequests == 1) {
          Response.error(429, "rate limited".toResponseBody())
        } else {
          Response.success(ZbsStationDto(id = stationId))
        }
      }

      override suspend fun getNowPlaying(): Response<List<ZbsNowPlayingDto>> =
        Response.success(emptyList())
    }

    val result = ZbsRadioRepository(api).getStationCatalog()

    assertThat(result).isInstanceOf(ApiResult.Success::class.java)
    assertThat(api.detailRequests).isEqualTo(2)
    assertThat((result as ApiResult.Success).data.single().details?.id).isEqualTo(1L)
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
