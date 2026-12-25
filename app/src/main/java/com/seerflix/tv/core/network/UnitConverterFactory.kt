package com.seerflix.tv.core.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Converter
import retrofit2.Retrofit
import java.lang.reflect.Type

internal object UnitConverterFactory : Converter.Factory() {
    override fun responseBodyConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<ResponseBody, *>? {
        return if (type == Unit::class.java) {
            Converter<ResponseBody, Unit> { body ->
                body.close()
                Unit
            }
        } else {
            null
        }
    }
}

/** One Retrofit [JellyfinApi] bound to [serverId] through its placeholder base URL. */
internal fun buildJellyfinApi(okHttpClient: OkHttpClient, json: Json, serverId: String): JellyfinApi =
    Retrofit.Builder()
        .baseUrl(jellyfinPlaceholderBaseUrl(serverId))
        .client(okHttpClient)
        .addConverterFactory(UnitConverterFactory)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(JellyfinApi::class.java)
