package com.mtgreader.data.scryfall

import com.mtgreader.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Minimal Scryfall API client. Respects the API guidelines: UA/Accept headers and ≤10 req/s. */
class ScryfallClient(
    val http: OkHttpClient = defaultClient(),
) {
    private val base = "https://api.scryfall.com".toHttpUrl()
    private val rateMutex = Mutex()
    private var lastRequestAt = 0L

    suspend fun cardNames(): List<String> =
        get(base.newBuilder().addPathSegments("catalog/card-names").build(), Catalog.serializer())?.data.orEmpty()

    /** Up to 20 card names for type-ahead. */
    suspend fun autocomplete(query: String): List<String> =
        get(base.newBuilder().addPathSegments("cards/autocomplete").addQueryParameter("q", query).build(), Catalog.serializer())?.data.orEmpty()

    suspend fun cardNamed(exactName: String): ScryfallCard? =
        get(base.newBuilder().addPathSegments("cards/named").addQueryParameter("exact", exactName).build(), ScryfallCard.serializer())

    suspend fun cardBySetAndNumber(set: String, number: String): ScryfallCard? =
        get(base.newBuilder().addPathSegment("cards").addPathSegment(set).addPathSegment(number).build(), ScryfallCard.serializer())

    /** All English paper printings of an exact card name (first page, newest first). */
    suspend fun printings(name: String): List<ScryfallCard> {
        val url = base.newBuilder().addPathSegments("cards/search")
            .addQueryParameter("q", "!\"$name\" lang:en game:paper")
            .addQueryParameter("unique", "prints")
            .addQueryParameter("order", "released")
            .build()
        return get(url, CardList.serializer())?.data.orEmpty()
    }

    /** Looks up to 75 cards by exact name in one request (used to fetch legalities). */
    suspend fun collection(names: List<String>): List<ScryfallCard> = withContext(Dispatchers.IO) {
        throttle()
        val body = ScryfallJson.encodeToString(CollectionRequest.serializer(), CollectionRequest(names.map { CardIdentifier(it) }))
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url(base.newBuilder().addPathSegments("cards/collection").build())
            .header("Accept", "application/json")
            .post(body)
            .build()
        http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for cards/collection")
            ScryfallJson.decodeFromString(CollectionResponse.serializer(), response.body!!.string()).data
        }
    }

    suspend fun bulkData(type: String = "default_cards"): BulkDataItem? =
        get(base.newBuilder().addPathSegments("bulk-data").build(), BulkDataList.serializer())
            ?.data?.firstOrNull { it.type == type }

    /** Opens a streaming response for large downloads. Caller must close it. */
    suspend fun openStream(url: String): Response = withContext(Dispatchers.IO) {
        throttle()
        val response = http.newCall(request(url.toHttpUrl())).execute()
        if (!response.isSuccessful) {
            response.close()
            throw IOException("HTTP ${response.code} for $url")
        }
        response
    }

    /** Returns null on 404, throws [IOException] on other failures. */
    private suspend fun <T> get(url: HttpUrl, strategy: DeserializationStrategy<T>): T? = withContext(Dispatchers.IO) {
        throttle()
        http.newCall(request(url)).execute().use { response ->
            when {
                response.code == 404 -> null
                !response.isSuccessful -> throw IOException("HTTP ${response.code} for $url")
                else -> ScryfallJson.decodeFromString(strategy, response.body!!.string())
            }
        }
    }

    private fun request(url: HttpUrl) = Request.Builder()
        .url(url)
        .header("Accept", "application/json;q=0.9,*/*;q=0.8")
        .build()

    private suspend fun throttle() = rateMutex.withLock {
        val wait = lastRequestAt + MIN_INTERVAL_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()
    }

    companion object {
        private const val MIN_INTERVAL_MS = 110L

        val USER_AGENT = "MtgCardReader/${BuildConfig.VERSION_NAME}"

        /**
         * Shared by API calls, the bulk download and Coil image loading. Scryfall's image CDN
         * rejects OkHttp's default User-Agent with HTTP 400, so every request gets ours.
         */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                chain.proceed(
                    if (req.header("User-Agent").isNullOrBlank() || req.header("User-Agent")!!.startsWith("okhttp")) {
                        req.newBuilder().header("User-Agent", USER_AGENT).build()
                    } else {
                        req
                    },
                )
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
