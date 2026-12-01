package com.larvey.azuracastplayer.ui.mainActivity

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils.HSLToColor
import androidx.core.graphics.ColorUtils.colorToHSL
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.session.MediaLibraryService
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.larvey.azuracastplayer.classes.data.SavedStation
import com.larvey.azuracastplayer.classes.models.CastManager
import com.larvey.azuracastplayer.classes.models.NowPlayingData
import com.larvey.azuracastplayer.classes.models.SavedStationsDB
import com.larvey.azuracastplayer.classes.models.SharedMediaController
import com.larvey.azuracastplayer.api.ApiResult
import com.larvey.azuracastplayer.api.ZbsRadioRepository
import com.larvey.azuracastplayer.api.ZbsStationCatalogEntry
import com.larvey.azuracastplayer.classes.data.ZbsNowPlayingDto
import com.larvey.azuracastplayer.utils.fixHttps
import com.larvey.azuracastplayer.utils.clampHsl
import com.larvey.azuracastplayer.utils.weightedRandomColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "MainActivityViewModel"

@HiltViewModel
class MainActivityViewModel @Inject constructor(
  val nowPlayingData: NowPlayingData,
  val savedStationsDB: SavedStationsDB,
  val sharedMediaController: SharedMediaController,
  val castManager: CastManager,
  private val zbsRadioRepository: ZbsRadioRepository,
  private val application: Application
) : ViewModel() {

  var palette = mutableStateOf<Palette?>(null)
  var colorList = mutableStateOf(List(9) { Color.Gray })
  val zbsStations = mutableStateOf<List<ZbsStationCatalogEntry>>(emptyList())
  val zbsNowPlaying = mutableStateOf<Map<Long, ZbsNowPlayingDto>>(emptyMap())
  val zbsCatalogLoading = mutableStateOf(true)
  val zbsNowPlayingLoading = mutableStateOf(false)
  val zbsCatalogError = mutableStateOf<String?>(null)
  val zbsNowPlayingError = mutableStateOf<String?>(null)
  val zbsPlaybackError = mutableStateOf<String?>(null)

  private var fetchData = mutableStateOf(true)

  init {
    viewModelScope.launch {
      refreshZbsStationCatalog()
      refreshZbsNowPlaying()
      while (isActive) {
        delay(30_000)
        refreshZbsNowPlaying()
      }
    }
    viewModelScope.launch {
      while (!savedStationsDB.savedStations.value.isNullOrEmpty()) {
        updateRadioList()
        delay(30 * 1000)
      }
    }
    viewModelScope.launch {
      getStationList(false)
    }
  }

  private suspend fun refreshZbsStationCatalog() {
    zbsCatalogLoading.value = true
    zbsCatalogError.value = null
    when (val result = zbsRadioRepository.getStationCatalog()) {
      is ApiResult.Success -> {
        zbsStations.value = result.data
        zbsCatalogLoading.value = false
      }

      is ApiResult.Failure -> {
        zbsCatalogError.value = result.messageForDisplay()
        zbsCatalogLoading.value = false
      }
    }
  }

  private suspend fun refreshZbsNowPlaying() {
    zbsNowPlayingLoading.value = zbsNowPlaying.value.isEmpty()
    when (val result = zbsRadioRepository.getNowPlaying()) {
      is ApiResult.Success -> {
        val nowPlayingById = result.data.mapNotNull { item ->
          item.station?.id?.let { it to item }
        }.toMap()
        zbsNowPlaying.value = nowPlayingById
        nowPlayingData.zbsNowPlayingData.value = nowPlayingById
        zbsNowPlayingError.value = null
      }

      is ApiResult.Failure -> zbsNowPlayingError.value = result.messageForDisplay()
    }
    zbsNowPlayingLoading.value = false
  }

  fun refreshZbsRadioData() {
    viewModelScope.launch {
      refreshZbsStationCatalog()
      refreshZbsNowPlaying()
    }
  }

  fun playZbsStation(station: ZbsStationCatalogEntry, player: Player?) {
    val detail = station.details
    if (detail == null) {
      zbsPlaybackError.value = station.detailError ?: "Station details are unavailable"
      return
    }
    val stream = ZbsRadioRepository.preferredStream(detail)
    if (stream == null) {
      zbsPlaybackError.value =
        "No valid stream URL was provided by the station details. Check the station configuration."
      return
    }
    val stationId = station.listing.id
    if (stationId == null) {
      zbsPlaybackError.value = "Station details did not include a station ID"
      return
    }
    val shortcode = detail.shortcode ?: station.listing.shortcode ?: stationId.toString()
    zbsPlaybackError.value = null
    nowPlayingData.setZbsPlaybackSource(
      streamUrl = stream.url,
      stationId = stationId,
      stationName = detail.name ?: station.listing.name ?: "ZBS Radio",
      shortcode = shortcode,
      nowPlaying = zbsNowPlaying.value[stationId],
      mediaPlayer = player
    )
  }

  private fun ApiResult.Failure.messageForDisplay(): String = when (this) {
    is ApiResult.Failure.Http -> "HTTP $code: $message"
    is ApiResult.Failure.Network -> cause.message ?: "Network request failed"
    is ApiResult.Failure.Unexpected -> cause.message ?: "Unexpected API response"
  }

  private fun updateRadioList() {
    if (fetchData.value) {
      viewModelScope.launch {
        savedStationsDB.savedStations.value?.let { savedRadioList ->
          Log.d(
            TAG,
            "Refreshing metadata for ${savedRadioList.size} saved stations"
          )
          for (item in savedRadioList) {
            nowPlayingData.getStationInformation(
              item.url,
              item.shortcode
            )
          }
        }
      }
    }
  }

  fun updatePalette(defaultColor: Color) {
    viewModelScope.launch {
      if (sharedMediaController.playerState.value?.mediaMetadata?.artworkUri != null) {
        this.async(Dispatchers.IO) {
          try {
            val loader = ImageLoader(application as Context)
            val request = ImageRequest.Builder(application as Context)
              .allowHardware(false)
              .placeholderMemoryCacheKey(
                sharedMediaController.playerState.value?.mediaMetadata?.artworkUri.toString()
                  .fixHttps()
              )
              .diskCacheKey(
                sharedMediaController.playerState.value?.mediaMetadata?.artworkUri.toString()
                  .fixHttps()
              )
              .data(
                sharedMediaController.playerState.value?.mediaMetadata?.artworkUri.toString()
                  .fixHttps()
              ).build()
            loader.execute(request).let {
              if (it is SuccessResult) {
                palette.value = Palette.from(it.image.toBitmap())
                  .maximumColorCount(32)
                  .generate()
                updateColorList(defaultColor)
              }
            }

          } catch (e: Exception) {
            Log.e(
              TAG,
              "Failed to extract palette from artwork",
              e
            )
          }
        }
      } else {
        palette.value = null
      }
    }
  }

  private fun updateColorList(defaultColor: Color) {
    val defaultHSL = floatArrayOf(
      0f,
      0f,
      0f
    )
    colorToHSL(
      defaultColor.toArgb(),
      defaultHSL
    )
    val maxLuminance = 0.45f
    val maxSaturation = 0.75f

    val vibrantSwatch = palette.value?.vibrantSwatch?.hsl
      ?: palette.value?.dominantSwatch?.hsl ?: defaultHSL

    val mutedSwatch = palette.value?.mutedSwatch?.hsl
      ?: palette.value?.dominantSwatch?.hsl
      ?: defaultHSL

    val lightMutedSwatch = palette.value?.lightMutedSwatch?.hsl
      ?: defaultHSL

    val lightVibrantSwatch = palette.value?.lightVibrantSwatch?.hsl
      ?: defaultHSL

    val darkVibrantSwatch = palette.value?.darkVibrantSwatch?.hsl ?: defaultHSL

    // Keep the mesh-gradient colors dark and muted enough for white text.
    clampHsl(
      vibrantSwatch,
      maxLuminance,
      maxSaturation
    )
    clampHsl(
      mutedSwatch,
      maxLuminance,
      maxSaturation
    )
    clampHsl(
      lightMutedSwatch,
      maxLuminance,
      maxSaturation
    )
    clampHsl(
      darkVibrantSwatch,
      maxLuminance,
      maxSaturation
    )
    clampHsl(
      lightVibrantSwatch,
      maxLuminance,
      maxSaturation
    )

    val paletteColors = listOf(
      Color(
        HSLToColor(vibrantSwatch)
      ),
      Color(
        HSLToColor(mutedSwatch)
      ),
      Color(
        HSLToColor(lightMutedSwatch)
      ),
      Color(
        HSLToColor(darkVibrantSwatch)
      ),
      Color(
        HSLToColor(lightVibrantSwatch)
      )
    )

    colorList.value = weightedRandomColors(
      paletteColors,
      9
    )
  }

  fun deleteStation(station: SavedStation) {
    viewModelScope.launch {
      savedStationsDB.removeStation(station)
      getStationList()
    }
  }

  fun editStation(newStation: SavedStation) {
    viewModelScope.launch {
      savedStationsDB.updateStation(newStation)
      getStationList()
    }
  }

  fun editAllStations(newStations: List<SavedStation>) {
    viewModelScope.launch {
      for (item in newStations) {
        savedStationsDB.updateStation(item)
      }
      getStationList()
    }
  }

  fun addStation(stations: List<SavedStation>) {
    viewModelScope.launch {
      for (item in stations) {
        savedStationsDB.saveStation(
          SavedStation(
            item.name,
            item.url,
            item.shortcode,
            item.defaultMount,
            item.position
          )
        )
      }
      getStationList()
    }
  }

  private fun getStationList(updateMetadata: Boolean? = true) {
    CoroutineScope(Dispatchers.IO).launch {
      savedStationsDB.savedStations.value = savedStationsDB.getAllEntries()
      notifySessionStationsUpdated()
      if (updateMetadata == true) {
        updateRadioList()
      }
    }
  }

  private fun notifySessionStationsUpdated() {
    sharedMediaController.mediaSession.value.let { session ->
      session?.notifyChildrenChanged(
        "Stations",
        Int.MAX_VALUE,
        MediaLibraryService.LibraryParams.Builder().build()
      )
      session?.notifyChildrenChanged(
        "/",
        Int.MAX_VALUE,
        MediaLibraryService.LibraryParams.Builder().build()
      )
    }
  }

  fun resumeActivity() {
    fetchData.value = true
    updateRadioList()
  }

  fun pauseActivity() {
    fetchData.value = false
  }

}