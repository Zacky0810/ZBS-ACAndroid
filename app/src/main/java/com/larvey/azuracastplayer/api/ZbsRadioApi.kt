package com.larvey.azuracastplayer.api

import com.larvey.azuracastplayer.classes.data.ZbsNowPlayingDto
import com.larvey.azuracastplayer.classes.data.ZbsStationDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

interface ZbsRadioApi {
  @GET("stations")
  suspend fun getStations(): Response<List<ZbsStationDto>>

  @GET("station/{stationId}")
  suspend fun getStationDetails(
    @Path("stationId") stationId: Long
  ): Response<ZbsStationDto>

  @GET("nowplaying")
  suspend fun getNowPlaying(): Response<List<ZbsNowPlayingDto>>
}
