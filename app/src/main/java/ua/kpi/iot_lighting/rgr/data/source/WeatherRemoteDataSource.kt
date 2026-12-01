package ua.kpi.iot_lighting.rgr.data.source

import ua.kpi.iot_lighting.rgr.data.remote.WeatherApiService
import ua.kpi.iot_lighting.rgr.data.remote.dto.WeatherResponseDto

interface WeatherRemoteDataSource {
    suspend fun fetchCurrentWeather(): WeatherResponseDto
}

class OpenMeteoWeatherDataSource(
    private val api: WeatherApiService,
) : WeatherRemoteDataSource {
    override suspend fun fetchCurrentWeather(): WeatherResponseDto = api.currentWeather()
}
