package com.larvey.azuracastplayer.api

import com.larvey.azuracastplayer.classes.data.ZbsMountDto
import com.larvey.azuracastplayer.classes.data.ZbsStationDto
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
        val entries = listingResult.data.map { listing ->
          val id = listing.id
          if (id == null) {
            ZbsStationCatalogEntry(
              listing = listing,
              details = null,
              detailError = "Station response did not include an ID"
            )
          } else {
            when (val detailResult = safeApiCall { api.getStationDetails(id) }) {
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

  companion object {
    const val API_BASE_URL = "https://radio.zbsgb.co.uk/api/"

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
      return takeIf {
        uri.scheme.equals("https", ignoreCase = true) ||
          uri.scheme.equals("http", ignoreCase = true)
      }?.takeIf { !uri.host.isNullOrBlank() }
    }

    private fun ApiResult.Failure.messageForDisplay(): String = when (this) {
      is ApiResult.Failure.Http -> "HTTP $code: $message"
      is ApiResult.Failure.Network -> cause.message ?: "Network request failed"
      is ApiResult.Failure.Unexpected -> cause.message ?: "Unexpected API response"
    }
  }
}
