package com.aldxynnn.flow.core.network

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

interface ApiService {
    @POST("auth/login") suspend fun login(@Body request: LoginRequest): LoginResponse
    @POST("auth/logout") suspend fun logout(@Body request: LogoutRequest): Response<Unit>
    @GET("auth/me") suspend fun me(): MeResponse
    @GET("trips") suspend fun trips(): List<Trip>
    @POST("trips") suspend fun createTrip(@Body request: CreateTripRequest): Trip
    @POST("trips/{id}/assign") suspend fun assignTrip(@Path("id") id: Long, @Body request: AssignTripRequest): Trip
    @POST("trips/{id}/start") suspend fun startTrip(@Path("id") id: Long): Trip
    @POST("trips/{id}/complete") suspend fun completeTrip(@Path("id") id: Long): Trip
    @POST("trips/{id}/location")
    suspend fun updateLocation(
        @Path("id") id: Long,
        @Body request: LocationRequest,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): Trip
    @GET("trips/{id}/locations") suspend fun tripLocations(@Path("id") id: Long): List<TripLocation>
    @GET("trips/{id}/route") suspend fun tripRoute(@Path("id") id: Long): TripRoute

    @Multipart
    @POST("trips/{id}/pod")
    suspend fun submitPod(
        @Path("id") id: Long,
        @Part recipientName: MultipartBody.Part,
        @Part notes: MultipartBody.Part?,
        @Part latitude: MultipartBody.Part?,
        @Part longitude: MultipartBody.Part?,
        @Part photo: MultipartBody.Part?
    ): TripPod

    @GET("trips/{id}/pod") suspend fun getPod(@Path("id") id: Long): TripPod

    @POST("trips/{id}/issues")
    suspend fun reportIssue(
        @Path("id") id: Long,
        @Body request: ReportTripIssueRequest
    ): TripIssue

    @GET("trips/{id}/issues") suspend fun tripIssues(@Path("id") id: Long): List<TripIssue>

    @GET("dashboard/summary") suspend fun dashboardSummary(): DashboardSummary
    @GET("drivers") suspend fun drivers(): List<DriverSummary>
    @GET("drivers/safety-scores/me") suspend fun mySafetyScore(): DriverSafetyScore
    @GET("vehicles") suspend fun vehicles(): List<Vehicle>
    @POST("vehicles") suspend fun createVehicle(@Body request: VehicleRequest): Vehicle
    @GET("users") suspend fun users(): List<UserSummary>
    @POST("users") suspend fun createUser(@Body request: CreateUserRequest): UserSummary
    @PATCH("users/{id}/enabled") suspend fun setUserEnabled(@Path("id") id: Long, @Body request: SetUserEnabledRequest): UserSummary
}
