package cc.siliconforge.aquaos.data.network

import cc.siliconforge.aquaos.data.model.AquaStateDto
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface AquaApiService {

    @GET("/api/state")
    suspend fun getState(): AquaStateDto

    @GET("/api/get_schedule")
    suspend fun getRelaySchedule(@Query("ch") channel: Int): List<Int>

    @POST("/api/set_light")
    suspend fun setMainLight(
        @Query("ch") channel: Int,
        @Query("val") brightness: Int
    ): Response<ResponseBody>

    @POST("/api/set_moon")
    suspend fun setMoonLight(
        @Query("ch") channel: Int,
        @Query("val") brightness: Int
    ): Response<ResponseBody>

    @POST("/api/manual_feed")
    suspend fun triggerManualFeed(): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_time")
    suspend fun syncTime(
        @Field("h") hour: Int,
        @Field("m") minute: Int,
        @Field("s") second: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_sys")
    suspend fun setSystemSettings(
        @Field("ssid") ssid: String,
        @Field("pass") password: String,
        @Field("gmt") gmtOffsetHours: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_mqtt")
    suspend fun setMqttSettings(
        @Field("enabled") enabled: Int,
        @Field("host") host: String,
        @Field("port") port: Int,
        @Field("username") username: String,
        @Field("password") password: String,
        @Field("tls") tls: Int,
        @Field("ca") caCertificate: String
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_light_timers")
    suspend fun setLightTimers(
        @Field("onH") onHour: Int,
        @Field("onM") onMinute: Int,
        @Field("offH") offHour: Int,
        @Field("offM") offMinute: Int,
        @Field("fade") fadeMinutes: Int,
        @Field("mEn") moonlightEnabled: Int,
        @Field("pStH") pauseStartHour: Int,
        @Field("pStM") pauseStartMinute: Int,
        @Field("pEnH") pauseEndHour: Int,
        @Field("pEnM") pauseEndMinute: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_fan")
    suspend fun setFanSettings(
        @Field("on") fanOnTemp: Float,
        @Field("max") maxFanTemp: Float,
        @Field("start") fanStartLevel: Int,
        @Field("hys") fanHysteresis: Float
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/water_level/calibrate")
    suspend fun calibrateWaterLevel(
        @Field("point") point: String
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_feeder")
    suspend fun setFeederSettings(
        @Field("f1H") feed1Hour: Int,
        @Field("f1M") feed1Minute: Int,
        @Field("f2H") feed2Hour: Int,
        @Field("f2M") feed2Minute: Int,
        @Field("dur") durationMs: Int,
        @Field("filterPause") filterPauseEnabled: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_schedule")
    suspend fun setRelaySchedule(
        @Field("ch") channel: Int,
        @Field("data") scheduleBitString48: String
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_relay")
    suspend fun setRelaySettings(
        @Field("ch") channel: Int,
        @Field("name") name: String,
        @Field("mode") mode: Int,
        @Field("sp") setPoint: Float,
        @Field("hys") hysteresis: Float
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/api/set_doser")
    suspend fun setDoser(
        @Field("ch") channel: Int,
        @Field("name") name: String,
        @Field("h") hour: Int,
        @Field("m") minute: Int,
        @Field("run") runSeconds: Float,
        @Field("enabled") enabled: Int,
        @FieldMap days: Map<String, String>
    ): Response<ResponseBody>
}