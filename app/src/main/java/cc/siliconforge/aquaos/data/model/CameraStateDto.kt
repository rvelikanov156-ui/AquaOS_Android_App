package cc.siliconforge.aquaos.data.model

import com.google.gson.annotations.SerializedName

data class CameraStateDto(
    @SerializedName("deviceId") val deviceId: String = "cam",
    @SerializedName("streaming") val streaming: Boolean = false,
    @SerializedName("width") val width: Int = 0,
    @SerializedName("height") val height: Int = 0,
    @SerializedName("fps") val fps: Int = 0,
    @SerializedName("bitrate") val bitrate: Int = 0,
    @SerializedName("overlayText") val overlayText: String = "",
    @SerializedName("afMode") val afMode: String = "continuous",
    @SerializedName("focus") val focus: Float = 0.0f,
    @SerializedName("ev") val ev: Float = 0.0f,
    @SerializedName("exposure") val exposure: String = "normal",
    @SerializedName("brightness") val brightness: Float = 0.0f,
    @SerializedName("contrast") val contrast: Float = 1.0f,
    @SerializedName("saturation") val saturation: Float = 1.0f,
    @SerializedName("sharpness") val sharpness: Float = 1.0f,
    @SerializedName("overlay") val overlay: Boolean = false,
    @SerializedName("actualFocus") val actualFocus: Float? = null,
    @SerializedName("lux") val lux: Float? = null
)
