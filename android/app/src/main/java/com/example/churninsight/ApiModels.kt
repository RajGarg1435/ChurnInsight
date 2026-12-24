package com.example.churninsight

data class HealthResponse(
    val status: String
)

data class ModelsResponse(
    val available_models: List<String> = emptyList(),
    val explanation_method: String = "",
    val status: String = ""
)

data class CustomerRequest(
    val gender: String,
    val SeniorCitizen: Int,
    val Partner: String,
    val Dependents: String,
    val tenure: Int,
    val PhoneService: String,
    val MultipleLines: String,
    val InternetService: String,
    val OnlineSecurity: String,
    val OnlineBackup: String,
    val DeviceProtection: String,
    val TechSupport: String,
    val StreamingTV: String,
    val StreamingMovies: String,
    val Contract: String,
    val PaperlessBilling: String,
    val PaymentMethod: String,
    val MonthlyCharges: Double,
    val TotalCharges: Double
)

data class FeatureExplanation(
    val feature: String,
    val shap_value: Double,
    val direction: String
)

data class RetentionRecommendation(
    val area: String,
    val recommendation: String
)

data class PredictionResponse(
    val prediction: String,
    val churn_probability: Double,
    val model_used: String,
    val explanation_method: String? = null,
    val top_contributing_features: List<FeatureExplanation> = emptyList(),
    val retention_recommendations: List<RetentionRecommendation> = emptyList()
)

data class CustomerLookupResponse(
    val customer: CustomerRecord? = null,
    val detail: String? = null
)

data class CustomerRecord(
    val customerID: String = "",
    val gender: String = "",
    val SeniorCitizen: Int = 0,
    val Partner: String = "",
    val Dependents: String = "",
    val tenure: Int = 0,
    val PhoneService: String = "",
    val MultipleLines: String = "",
    val InternetService: String = "",
    val OnlineSecurity: String = "",
    val OnlineBackup: String = "",
    val DeviceProtection: String = "",
    val TechSupport: String = "",
    val StreamingTV: String = "",
    val StreamingMovies: String = "",
    val Contract: String = "",
    val PaperlessBilling: String = "",
    val PaymentMethod: String = "",
    val MonthlyCharges: Double = 0.0,
    val TotalCharges: Double = 0.0,
    val Churn: String = ""
)

data class CustomerSuggestionsResponse(
    val suggestions: List<String> = emptyList()
)
