package com.larvey.azuracastplayer.api

import com.larvey.azuracastplayer.classes.data.ZbsMountDto
import com.larvey.azuracastplayer.classes.data.ZbsStationDto
import kotlinx.coroutines.delay
import java.net.URI
import java.net.URISyntaxException
import javax.inject.Inject
import javax.inject.Singleton

data class ZbsStationCatalogEntry(
  val listing: ZbsStationDto,
  val details: ZbsStationDto?,
  val detailError: String?
)

data class ZbsStreamChoice(
  val url: String,
  val name: String,
  val format: String?,
  val bitrate: Int?
)

@Singleton
class ZbsRadioRepository @Inject constructor(
  private val api: ZbsRadioApi
) {
  suspend fun getStationCatalog(): ApiResult<List<ZbsStationCatalogEntry>> =
    when (val listingResult = safeApiCall { api.getStations() }) {
      is ApiResult.Success -> {
        val entries = listingResult.data.mapIndexed { index, listing ->
          if (index > 0) delay(STATION_DETAIL_INTERVAL_MS)
          val id = listing.id
          if (id == null) {
            ZbsStationCatalogEntry(
              listing = listing,
              details = null,
              detailError = "Station response did not include an ID"
            )
          } else {
            when (val detailResult = getStationDetails(id)) {
              is ApiResult.Success -> ZbsStationCatalogEntry(
                listing = listing,
                details = detailResult.data,
                detailError = null
              )

              is ApiResult.Failure -> ZbsStationCatalogEntry(
                listing = listing,
                details = null,
                detailError = detailResult.messageForDisplay()
              )
            }
          }
        }
        ApiResult.Success(entries)
      }

      is ApiResult.Failure -> listingResult
    }

  suspend fun getNowPlaying(): ApiResult<List<com.larvey.azuracastplayer.classes.data.ZbsNowPlayingDto>> =
    safeApiCall { api.getNowPlaying() }

  private suspend fun getStationDetails(stationId: Long): ApiResult<ZbsStationDto> {
    repeat(MAX_DETAIL_ATTEMPTS) { attempt ->
      var retryAfterSeconds: Long? = null
      val result = safeApiCall {
        api.getStationDetails(stationId).also { response ->
          retryAfterSeconds = response.headers()["Retry-After"]?.toLongOrNull()
        }
      }
      if (result !is ApiResult.Failure.Http || result.code != 429 || attempt == MAX_DETAIL_ATTEMPTS - 1) {
        return result
      }
      val backoffSeconds = retryAfterSeconds ?: (2L shl attempt)
      delay(backoffSeconds.coerceIn(1L, MAX_RETRY_DELAY_SECONDS) * 1_000L)
    }
    error("Unreachable station-detail retry state")
  }

  companion object {
    const val API_BASE_URL = "https://radio.zbsgb.co.uk/api/"
    private const val STATION_DETAIL_INTERVAL_MS = 1_000L
    private const val MAX_DETAIL_ATTEMPTS = 3
    private const val MAX_RETRY_DELAY_SECONDS = 60L

    fun preferredStream(station: ZbsStationDto): ZbsStreamChoice? {
      val mounts = station.mounts.orEmpty()
      val hls = if (station.hlsEnabled == true) {
        station.hlsUrl?.validUrl()?.let { url ->
          ZbsStreamChoice(
            url = url,
            name = "HLS",
            format = "HLS",
            bitrate = null
          )
        }
      } else {
        null
      }

      if (station.hlsIsDefault == true && hls != null) return hls

      val defaultMount = mounts.firstOrNull { it.isDefault == true }?.toChoice()
      if (defaultMount != null) return defaultMount

      station.listenUrl?.validUrl()?.let { url ->
        return ZbsStreamChoice(
          url = url,
          name = station.name?.takeIf(String::isNotBlank) ?: "Default stream",
          format = null,
          bitrate = null
        )
      }

      mounts.firstNotNullOfOrNull { it.toChoice() }?.let { return it }
      return hls
    }

    private fun ZbsMountDto.toChoice(): ZbsStreamChoice? {
      val validUrl = url?.validUrl() ?: return null
      return ZbsStreamChoice(
        url = validUrl,
        name = name?.takeIf(String::isNotBlank) ?: path ?: "Radio stream",
        format = format,
        bitrate = bitrate
      )
    }

    private fun String.validUrl(): String? {
      val uri = try {
        URI(this)
      } catch (_: URISyntaxException) {
        return null
      }
      val valid = takeIf {
        uri.scheme.equals("https", ignoreCase = true) ||
          uri.scheme.equals("http", ignoreCase = true)
      }?.takeIf { !uri.host.isNullOrBlank() }
      if (valid == null || !uri.host.equals(INCORRECT_STREAM_HOST, ignoreCase = true)) {
        return valid
      }
      return replaceStreamHost(uri, CORRECT_STREAM_HOST)
    }

    private fun ApiResult.Failure.messageForDisplay(): String = when (this) {
      is ApiResult.Failure.Http -> "HTTP $code: $message"
      is ApiResult.Failure.Network -> cause.message ?: "Network request failed"
      is ApiResult.Failure.Unexpected -> cause.message ?: "Unexpected API response"
    }

    fun fallbackStreamUrl(url: String): String? {
      val uri = try {
        URI(url)
      } catch (_: URISyntaxException) {
        return null
      }
      if (!uri.host.equals(INCORRECT_STREAM_HOST, ignoreCase = true)) return null
      return replaceStreamHost(uri, CORRECT_STREAM_HOST)
    }

    private fun replaceStreamHost(uri: URI, host: String): String = URI(
      uri.scheme,
      uri.userInfo,
      host,
      uri.port,
      uri.path,
      uri.query,
      uri.fragment
    ).toASCIIString()

    private const val INCORRECT_STREAM_HOST = "radio.zbgb.co.uk"
    private const val CORRECT_STREAM_HOST = "radio.zbsgb.co.uk"
  }
}
