package com.example.smartresidentialcomplex.data.remote

import com.example.smartresidentialcomplex.data.auth.AuthInterceptor
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class SolarForecastResponseDto(
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("current") val current: CurrentWeatherDto,
    @SerializedName("hourly") val hourly: HourlySolarDto
)

data class CurrentWeatherDto(
    @SerializedName("temperature_2m") val temperatureCelsius: Double,
    @SerializedName("cloud_cover") val cloudCoverPercent: Int,
    @SerializedName("shortwave_radiation") val radiationWm2: Double
)

data class HourlySolarDto(
    @SerializedName("time") val timestamps: List<String>,
    @SerializedName("shortwave_radiation") val radiationListWm2: List<Double>
)

interface ComplexSolarApiService {
    @GET("v1/forecast")
    suspend fun getSolarTelemetry(
        @Query("latitude") latitude: Double = 50.4501,
        @Query("longitude") longitude: Double = 30.5234,
        @Query("current") currentParams: String = "temperature_2m,cloud_cover,shortwave_radiation",
        @Query("hourly") hourlyParams: String = "shortwave_radiation",
        @Query("forecast_days") days: Int = 1,
        @Query("timezone") timezone: String = "Europe/Kyiv"
    ): SolarForecastResponseDto
}

object RetrofitClient {
    private const val BASE_URL = "https://api.open-meteo.com/"

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor())
            .build()
    }

    val solarApi: ComplexSolarApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ComplexSolarApiService::class.java)
    }
}