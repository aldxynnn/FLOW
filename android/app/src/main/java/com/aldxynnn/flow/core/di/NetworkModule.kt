package com.aldxynnn.flow.core.di

import com.aldxynnn.flow.BuildConfig
import com.aldxynnn.flow.core.AppConfig
import com.aldxynnn.flow.core.network.ApiService
import com.aldxynnn.flow.core.network.AuthApiService
import com.aldxynnn.flow.core.network.AuthInterceptor
import com.aldxynnn.flow.core.network.TokenAuthenticator
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthHttpClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().create()

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor().apply {
            redactHeader("Authorization")
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

    private fun OkHttpClient.Builder.applyCommonConfig(
        loggingInterceptor: HttpLoggingInterceptor
    ): OkHttpClient.Builder = apply {
        if (BuildConfig.DEBUG) {
            // The emulator can inherit a host proxy configuration. Local debug traffic
            // to the emulator host bridge should bypass that proxy.
            proxy(Proxy.NO_PROXY)
        }
        dns(Dns.SYSTEM)
        retryOnConnectionFailure(true)
        addInterceptor(loggingInterceptor)
        connectTimeout(45, TimeUnit.SECONDS)
        readTimeout(45, TimeUnit.SECONDS)
        writeTimeout(45, TimeUnit.SECONDS)
    }

    @Provides
    @Singleton
    @AuthHttpClient
    fun provideAuthOkHttpClient(
        loggingInterceptor: HttpLoggingInterceptor
    ): OkHttpClient = OkHttpClient.Builder()
        .applyCommonConfig(loggingInterceptor)
        .build()

    @Provides
    @Singleton
    fun provideAuthApiService(
        @AuthHttpClient client: OkHttpClient,
        gson: Gson
    ): AuthApiService = Retrofit.Builder()
        .baseUrl(AppConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(AuthApiService::class.java)

    @Provides
    @Singleton
    fun provideMainOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator,
        loggingInterceptor: HttpLoggingInterceptor
    ): OkHttpClient = OkHttpClient.Builder()
        .applyCommonConfig(loggingInterceptor)
        .addInterceptor(authInterceptor)
        .authenticator(tokenAuthenticator)
        .build()

    @Provides
    @Singleton
    fun provideApiService(
        client: OkHttpClient,
        gson: Gson
    ): ApiService = Retrofit.Builder()
        .baseUrl(AppConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(ApiService::class.java)
}
