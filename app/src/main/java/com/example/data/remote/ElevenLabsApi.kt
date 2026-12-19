package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ElevenUserResponse(
    @Json(name = "subscription") val subscription: ElevenSubscription? = null
)

@JsonClass(generateAdapter = true)
data class ElevenSubscription(
    @Json(name = "tier") val tier: String? = null,
    @Json(name = "character_count") val characterCount: Int? = null,
    @Json(name = "character_limit") val characterLimit: Int? = null,
    @Json(name = "status") val status: String? = null
)

@JsonClass(generateAdapter = true)
data class ElevenVoicesResponse(
    @Json(name = "voices") val voices: List<ElevenVoiceDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ElevenVoiceDto(
    @Json(name = "voice_id") val voiceId: String,
    @Json(name = "name") val name: String,
    @Json(name = "category") val category: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "labels") val labels: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class ElevenTtsRequest(
    @Json(name = "text") val text: String,
    @Json(name = "model_id") val modelId: String = "eleven_multilingual_v2",
    @Json(name = "voice_settings") val voiceSettings: ElevenVoiceSettings
)

@JsonClass(generateAdapter = true)
data class ElevenVoiceSettings(
    @Json(name = "stability") val stability: Double,
    @Json(name = "similarity_boost") val similarityBoost: Double,
    @Json(name = "style") val style: Double = 0.0,
    @Json(name = "speed") val speed: Double = 1.0,
    @Json(name = "use_speaker_boost") val useSpeakerBoost: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ElevenAddVoiceResponse(
    @Json(name = "voice_id") val voiceId: String
)

interface ElevenLabsApi {
    @GET("v1/user")
    suspend fun getUser(
        @Header("xi-api-key") apiKey: String
    ): Response<ElevenUserResponse>

    @GET("v1/voices")
    suspend fun getVoices(
        @Header("xi-api-key") apiKey: String
    ): Response<ElevenVoicesResponse>

    @POST("v1/text-to-speech/{voice_id}")
    suspend fun textToSpeech(
        @Header("xi-api-key") apiKey: String,
        @Path("voice_id") voiceId: String,
        @Query("output_format") outputFormat: String = "mp3_44100_128",
        @Body request: ElevenTtsRequest
    ): Response<ResponseBody>

    @Multipart
    @POST("v1/voices/add")
    suspend fun addClonedVoice(
        @Header("xi-api-key") apiKey: String,
        @Part("name") name: RequestBody,
        @Part("description") description: RequestBody,
        @Part files: MultipartBody.Part
    ): Response<ElevenAddVoiceResponse>

    companion object {
        private const val BASE_URL = "https://api.elevenlabs.io/"

        fun create(): ElevenLabsApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(ElevenLabsApi::class.java)
        }
    }
}
