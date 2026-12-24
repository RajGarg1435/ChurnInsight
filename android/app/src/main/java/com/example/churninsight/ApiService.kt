package com.example.churninsight

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @GET("health")
    fun checkHealth(): Call<HealthResponse>

    @GET("models")
    fun getModels(): Call<ModelsResponse>

    @POST("predict")
    fun runPrediction(
        @Body customer: CustomerRequest,
        @Query("model_name") modelName: String = "Random Forest"
    ): Call<PredictionResponse>

    @GET("customers/suggestions")
    fun getCustomerSuggestions(
        @Query("q") query: String
    ): Call<CustomerSuggestionsResponse>

    @GET("customers/{customer_id}")
    fun getCustomerDetails(
        @Path("customer_id") customerId: String
    ): Call<CustomerLookupResponse>
}
