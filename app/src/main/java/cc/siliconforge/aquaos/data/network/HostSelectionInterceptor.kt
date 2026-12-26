package cc.siliconforge.aquaos.data.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class HostSelectionInterceptor : Interceptor {
    @Volatile
    var currentHostUrl: String = "http://aquaos.local/"

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        val newBaseUrl = currentHostUrl.toHttpUrlOrNull()

        if (newBaseUrl != null) {
            val newUrl = request.url.newBuilder()
                .scheme(newBaseUrl.scheme)
                .host(newBaseUrl.host)
                .port(newBaseUrl.port)
                .build()
            request = request.newBuilder().url(newUrl).build()
        }
        return chain.proceed(request)
    }
}