
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel
from typing import Literal
import joblib
import os
import pandas as pd
import numpy as np
import shap

app = FastAPI(
    title="Customer Churn Prediction API",
    description="Customer churn prediction with SHAP explanations",
    version="1.1.0"
)

MODEL_DIRECTORY = os.path.join(os.path.dirname(__file__), "churn_model_artifacts")

preprocessor = joblib.load(
    os.path.join(MODEL_DIRECTORY, "preprocessor.joblib")
)
random_forest_model = joblib.load(
    os.path.join(MODEL_DIRECTORY, "random_forest_model.joblib")
)
logistic_regression_model = joblib.load(
    os.path.join(MODEL_DIRECTORY, "logistic_regression_model.joblib")
)

explainer = shap.TreeExplainer(random_forest_model)


class CustomerData(BaseModel):
    gender: Literal["Female", "Male"]
    SeniorCitizen: Literal[0, 1]
    Partner: Literal["Yes", "No"]
    Dependents: Literal["Yes", "No"]
    tenure: int
    PhoneService: Literal["Yes", "No"]
    MultipleLines: Literal["Yes", "No", "No phone service"]
    InternetService: Literal["DSL", "Fiber optic", "No"]
    OnlineSecurity: Literal["Yes", "No", "No internet service"]
    OnlineBackup: Literal["Yes", "No", "No internet service"]
    DeviceProtection: Literal["Yes", "No", "No internet service"]
    TechSupport: Literal["Yes", "No", "No internet service"]
    StreamingTV: Literal["Yes", "No", "No internet service"]
    StreamingMovies: Literal["Yes", "No", "No internet service"]
    Contract: Literal["Month-to-month", "One year", "Two year"]
    PaperlessBilling: Literal["Yes", "No"]
    PaymentMethod: Literal[
        "Electronic check",
        "Mailed check",
        "Bank transfer (automatic)",
        "Credit card (automatic)"
    ]
    MonthlyCharges: float
    TotalCharges: float


@app.get("/")
def home():
    return {"message": "Customer Churn Prediction API is running"}


@app.get("/health")
def health_check():
    return {"status": "healthy"}


@app.get("/models")
def list_models():
    return {
        "available_models": ["Random Forest", "Logistic Regression"],
        "explanation_method": "SHAP",
        "status": "loaded"
    }


@app.post("/predict")
def predict_churn(
    customer: CustomerData,
    model_name: Literal["Random Forest", "Logistic Regression"] = "Random Forest"
):
    try:
        customer_df = pd.DataFrame([customer.model_dump()])
        customer_df = customer_df[preprocessor.feature_names_in_]
        processed_data = preprocessor.transform(customer_df)

        if model_name == "Random Forest":
            model = random_forest_model
        else:
            model = logistic_regression_model

        prediction = model.predict(processed_data)[0]
        probabilities = model.predict_proba(processed_data)[0]
        yes_index = list(model.classes_).index("Yes")
        churn_probability = float(probabilities[yes_index])

        explanation = []

        if model_name == "Random Forest":
            values = explainer.shap_values(processed_data)
            customer_values = values[0, :, yes_index]
            feature_names = preprocessor.get_feature_names_out()

            top_indices = np.argsort(
                np.abs(customer_values)
            )[::-1][:5]

            for index in top_indices:
                explanation.append({
                    "feature": str(feature_names[index]),
                    "shap_value": round(float(customer_values[index]), 4),
                    "direction": (
                        "Increases churn prediction"
                        if customer_values[index] > 0
                        else "Decreases churn prediction"
                        if customer_values[index] < 0
                        else "No directional contribution"
                    )
                })

        retention_recommendations = generate_retention_recommendations(
            customer.model_dump()
        )

        return {
            "prediction": str(prediction),
            "churn_probability": round(churn_probability, 4),
            "model_used": model_name,
            "explanation_method": "SHAP" if model_name == "Random Forest" else None,
            "top_contributing_features": explanation,
            "retention_recommendations": retention_recommendations
        }

    except Exception as error:
        raise HTTPException(
            status_code=500,
            detail=f"Prediction failed: {str(error)}"
        )


def generate_retention_recommendations(customer):
    recommendations = []

    if customer["Contract"] == "Month-to-month":
        recommendations.append({
            "area": "Contract",
            "recommendation": (
                "Offer a suitable longer-term contract option, "
                "if available and appropriate for the customer."
            )
        })

    if customer["OnlineSecurity"] == "No":
        recommendations.append({
            "area": "Online Security",
            "recommendation": (
                "Explain available online security plans and "
                "their benefits."
            )
        })

    if customer["TechSupport"] == "No":
        recommendations.append({
            "area": "Technical Support",
            "recommendation": (
                "Review available technical support options "
                "and explain the benefits to the customer."
            )
        })

    if customer["PaymentMethod"] == "Electronic check":
        recommendations.append({
            "area": "Payment Method",
            "recommendation": (
                "Explain available automatic payment options "
                "if they are convenient for the customer."
            )
        })

    if customer["tenure"] <= 6:
        recommendations.append({
            "area": "Customer Onboarding",
            "recommendation": (
                "Consider a proactive onboarding check-in "
                "to address questions or service issues."
            )
        })

    if not recommendations:
        recommendations.append({
            "area": "Customer Retention",
            "recommendation": (
                "Review the customer's service experience "
                "and discuss any concerns."
            )
        })

    return recommendations
