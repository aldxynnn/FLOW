package com.aldxynnn.flow.core.network

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Dedicated auth client without [TokenAuthenticator] to avoid recursive 401 refresh loops.
 */
interface AuthApiService {
    @POST("auth/refresh")
    fun refreshCall(@Body request: RefreshTokenRequest): Call<LoginResponse>
}
