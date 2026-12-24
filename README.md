# ChurnInsight

Customer churn prediction system combining a **Kotlin Android client** with a **Python FastAPI backend** serving Scikit-learn models and **SHAP** explanations.

## Architecture & Repository Layout
- `android/` — Kotlin Android app (Retrofit client, customer ID autocomplete with request cancellation, input validation, error handling)
- `backend/` — FastAPI REST service (`main.py`), `requirements.txt`, and saved model artifacts (`churn_model_artifacts/`)

## Dataset & ML Pipeline
- **Dataset:** IBM Telco Customer Churn (7,043 customer records, 19 features)
- **Preprocessing:** Fixed missing `TotalCharges` values; stratified 80/20 train-test split
- **Imbalance Handling:** Applied `SMOTENC` on the training split only to prevent data leakage
- **Model Results:**
  - **Random Forest:** 76.4% accuracy (best overall accuracy)
  - **Logistic Regression:** SMOTENC raised churn recall from **55.9% to 72.5%** (precision **65.7% to 51.6%**)
- **Explainability:** Returns the **top 5 SHAP contributing features** for Random Forest predictions (via `TreeExplainer`), alongside rule-based retention suggestions based on contract, online security, tech support, payment method, and tenure.

## API Endpoints
| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/` | Home / API running message |
| `GET` | `/health` | Health check |
| `GET` | `/models` | List available models & explanation method |
| `GET` | `/customers/suggestions` | Customer ID suggestions for autocomplete |
| `GET` | `/customers/{customer_id}` | Fetch customer details by ID |
| `POST` | `/predict` | Predict churn probability, SHAP factors (Random Forest only), and retention suggestions |

## Run Backend Locally
```cmd
cd ChurnInsight\backend
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
python -m uvicorn main:app --host 0.0.0.0 --port 8000 --reload
