package com.example.churninsight.ui.predictions

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.AutoCompleteTextView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.Filter
import android.widget.Filterable
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.churninsight.ApiClient
import com.example.churninsight.CustomerLookupResponse
import com.example.churninsight.CustomerRecord
import com.example.churninsight.CustomerRequest
import com.example.churninsight.CustomerSuggestionsResponse
import com.example.churninsight.PredictionResponse
import com.example.churninsight.R
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.util.Locale

private class PredictionSuggestionAdapter(
    context: Context
) : BaseAdapter(), Filterable {

    private val inflater = LayoutInflater.from(context)
    private var items: List<String> = emptyList()

    fun submit(results: List<String>) {
        items = results.toList()

        if (items.isEmpty()) {
            notifyDataSetInvalidated()
        } else {
            notifyDataSetChanged()
        }
    }

    fun clear() {
        submit(emptyList())
    }

    override fun getCount(): Int = items.size

    override fun getItem(position: Int): String = items[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(
        position: Int,
        convertView: View?,
        parent: ViewGroup
    ): View {
        val textView = (convertView as? TextView)
            ?: inflater.inflate(
                android.R.layout.simple_dropdown_item_1line,
                parent,
                false
            ) as TextView

        textView.text = items[position]
        return textView
    }

    private val passThroughFilter = object : Filter() {
        override fun performFiltering(
            constraint: CharSequence?
        ): FilterResults {
            val snapshot = items.toList()

            return FilterResults().apply {
                values = snapshot
                count = snapshot.size
            }
        }

        override fun publishResults(
            constraint: CharSequence?,
            results: FilterResults?
        ) {
            if (results != null && results.count > 0) {
                notifyDataSetChanged()
            } else {
                notifyDataSetInvalidated()
            }
        }
    }

    override fun getFilter(): Filter = passThroughFilter
}

class PredictionsFragment : Fragment() {

    private lateinit var etPredictionCustomerId: AutoCompleteTextView
    private lateinit var btnRunPrediction: Button
    private lateinit var tvPredictionStatus: TextView
    private lateinit var tvChurnProbability: TextView
    private lateinit var progressChurnProbability: ProgressBar
    private lateinit var tvShapExplanation: TextView
    private lateinit var tvRetentionRecommendations: TextView

    private lateinit var suggestionsAdapter: PredictionSuggestionAdapter

    private val selectedModel = "Logistic Regression"

    private var isFormatting = false
    private var isSelectingSuggestion = false

    private var suggestionCall: Call<CustomerSuggestionsResponse>? = null
    private var detailsCall: Call<CustomerLookupResponse>? = null
    private var predictionCall: Call<PredictionResponse>? = null

    private var latestSuggestionQuery = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_predictions,
            container,
            false
        )
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        etPredictionCustomerId =
            view.findViewById(R.id.etPredictionCustomerId)

        btnRunPrediction =
            view.findViewById(R.id.btnRunPrediction)

        tvPredictionStatus =
            view.findViewById(R.id.tvPredictionStatus)

        tvChurnProbability =
            view.findViewById(R.id.tvChurnProbability)

        progressChurnProbability =
            view.findViewById(R.id.progressChurnProbability)

        tvShapExplanation =
            view.findViewById(R.id.tvShapExplanation)

        tvRetentionRecommendations =
            view.findViewById(R.id.tvRetentionRecommendations)

        suggestionsAdapter =
            PredictionSuggestionAdapter(requireContext())

        etPredictionCustomerId.apply {
            setAdapter(suggestionsAdapter)
            threshold = 1
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            isSingleLine = true
        }

        resetResultViews()

        etPredictionCustomerId.setOnItemClickListener {
                _, _, position, _ ->

            val selectedId = suggestionsAdapter.getItem(position)
            fillCustomerIdSilently(selectedId)
        }

        etPredictionCustomerId.addTextChangedListener(
            object : TextWatcher {

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) = Unit

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) = Unit

                override fun afterTextChanged(s: Editable?) {
                    if (isFormatting || isSelectingSuggestion) return

                    val original = s?.toString().orEmpty()

                    val oldCursor =
                        etPredictionCustomerId.selectionStart
                            .coerceAtLeast(0)

                    val formatted = formatCustomerId(original)

                    if (original != formatted) {
                        val newCursor = calculateCursorPosition(
                            original,
                            formatted,
                            oldCursor
                        )

                        isFormatting = true

                        etPredictionCustomerId.setText(
                            formatted,
                            false
                        )

                        etPredictionCustomerId.setSelection(
                            newCursor.coerceIn(0, formatted.length)
                        )

                        isFormatting = false
                    }

                    updateKeyboard(formatted)

                    if (formatted.isBlank()) {
                        suggestionCall?.cancel()
                        latestSuggestionQuery = ""
                        suggestionsAdapter.clear()
                        etPredictionCustomerId.dismissDropDown()
                    } else {
                        loadSuggestions(formatted)
                    }
                }
            }
        )

        etPredictionCustomerId.setOnClickListener {
            if (suggestionsAdapter.count > 0) {
                etPredictionCustomerId.showDropDown()
            }
        }

        etPredictionCustomerId.setOnEditorActionListener {
                _, actionId, _ ->

            if (
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE
            ) {
                runPrediction()
                true
            } else {
                false
            }
        }

        btnRunPrediction.setOnClickListener {
            runPrediction()
        }
    }

    private fun resetResultViews() {
        tvPredictionStatus.text = "Awaiting Prediction"

        tvChurnProbability.text = "Churn Probability: --"
        tvChurnProbability.setTextColor(
            Color.rgb(37, 99, 235)
        )

        progressChurnProbability.progress = 0

        tvShapExplanation.text =
            "SHAP explanations will appear after prediction."

        tvRetentionRecommendations.text =
            "Retention recommendations will appear after prediction."

        btnRunPrediction.isEnabled = true
        btnRunPrediction.text = "Run Prediction"
    }

    private fun fillCustomerIdSilently(customerId: String) {
        isSelectingSuggestion = true

        suggestionCall?.cancel()
        latestSuggestionQuery = normalizeQuery(customerId)
        suggestionsAdapter.clear()

        etPredictionCustomerId.setText(customerId, false)
        etPredictionCustomerId.setSelection(customerId.length)
        updateKeyboard(customerId)
        etPredictionCustomerId.dismissDropDown()

        isSelectingSuggestion = false
    }

    private fun formatCustomerId(input: String): String {
        val cleaned = input.uppercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() || it == '-' }

        val digits = cleaned
            .takeWhile { it.isDigit() }
            .take(4)

        val suffix = cleaned
            .dropWhile { it.isDigit() || it == '-' }
            .filter { it.isLetterOrDigit() }
            .take(5)

        return when {
            digits.length < 4 -> digits
            suffix.isEmpty() && cleaned.endsWith("-") -> "$digits-"
            suffix.isEmpty() -> digits
            else -> "$digits-$suffix"
        }
    }

    private fun calculateCursorPosition(
        original: String,
        formatted: String,
        oldCursor: Int
    ): Int {
        val safeCursor = oldCursor.coerceIn(0, original.length)

        val charactersBeforeCursor = original
            .take(safeCursor)
            .count { it.isLetterOrDigit() }

        var seen = 0
        var position = 0

        while (
            position < formatted.length &&
            seen < charactersBeforeCursor
        ) {
            if (formatted[position].isLetterOrDigit()) {
                seen++
            }
            position++
        }

        if (
            charactersBeforeCursor >= 4 &&
            formatted.length > 4 &&
            position == 4
        ) {
            position = 5
        }

        return position.coerceAtMost(formatted.length)
    }

    private fun updateKeyboard(customerId: String) {
        val digitsEntered =
            customerId.takeWhile { it.isDigit() }.length

        val desiredInputType =
            if (digitsEntered < 4) {
                InputType.TYPE_CLASS_NUMBER
            } else {
                InputType.TYPE_CLASS_TEXT or
                        InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }

        if (etPredictionCustomerId.inputType != desiredInputType) {
            val cursor = etPredictionCustomerId.selectionStart
                .coerceIn(0, etPredictionCustomerId.text.length)

            etPredictionCustomerId.inputType = desiredInputType
            etPredictionCustomerId.setSelection(cursor)
        }
    }

    private fun normalizeQuery(text: String): String {
        val clean = text.trim()
            .uppercase(Locale.ROOT)
            .replace("-", "")

        return if (clean.length > 4) {
            clean.substring(0, 4) + "-" + clean.substring(4)
        } else {
            clean
        }
    }

    private fun loadSuggestions(query: String) {
        val normalizedQuery = normalizeQuery(query)

        if (normalizedQuery.isBlank()) {
            suggestionCall?.cancel()
            latestSuggestionQuery = ""
            suggestionsAdapter.clear()
            etPredictionCustomerId.dismissDropDown()
            return
        }

        if (normalizedQuery == latestSuggestionQuery) return

        latestSuggestionQuery = normalizedQuery
        suggestionCall?.cancel()

        val requestQuery = normalizedQuery

        val call = ApiClient.apiService
            .getCustomerSuggestions(requestQuery)

        suggestionCall = call

        call.enqueue(
            object : Callback<CustomerSuggestionsResponse> {

                override fun onResponse(
                    call: Call<CustomerSuggestionsResponse>,
                    response: Response<CustomerSuggestionsResponse>
                ) {
                    if (!isAdded || call.isCanceled) return
                    if (requestQuery != latestSuggestionQuery) return
                    if (!response.isSuccessful) return

                    val results =
                        response.body()?.suggestions.orEmpty()

                    val typed = normalizeQuery(
                        etPredictionCustomerId.text.toString()
                    )

                    val filtered =
                        if (
                            results.size == 1 &&
                            normalizeQuery(results[0]) == typed
                        ) {
                            emptyList()
                        } else {
                            results
                        }

                    suggestionsAdapter.submit(filtered)

                    etPredictionCustomerId.post {
                        if (!isAdded) return@post

                        val currentQuery = normalizeQuery(
                            etPredictionCustomerId.text.toString()
                        )

                        if (
                            !isSelectingSuggestion &&
                            etPredictionCustomerId.hasFocus() &&
                            currentQuery == requestQuery &&
                            suggestionsAdapter.count > 0
                        ) {
                            etPredictionCustomerId.showDropDown()
                        } else {
                            etPredictionCustomerId.dismissDropDown()
                        }
                    }
                }

                override fun onFailure(
                    call: Call<CustomerSuggestionsResponse>,
                    t: Throwable
                ) {
                    // Cancelled or outdated suggestions are ignored.
                }
            }
        )
    }

    private fun runPrediction() {
        val customerId = normalizeQuery(
            etPredictionCustomerId.text.toString()
        ).uppercase(Locale.ROOT)

        if (!customerId.matches(Regex("\\d{4}-[A-Z0-9]{5}"))) {
            etPredictionCustomerId.error =
                "Enter a valid Customer ID, e.g. 7590-VHVEG"

            etPredictionCustomerId.requestFocus()
            return
        }

        fillCustomerIdSilently(customerId)

        detailsCall?.cancel()
        predictionCall?.cancel()

        setLoading(true)

        tvPredictionStatus.text = "Fetching customer details..."
        tvChurnProbability.text =
            "Churn Probability: Calculating..."

        tvChurnProbability.setTextColor(Color.DKGRAY)
        progressChurnProbability.progress = 0

        tvShapExplanation.text =
            "Calculating feature contributions..."

        tvRetentionRecommendations.text =
            "Generating retention recommendations..."

        val call = ApiClient.apiService
            .getCustomerDetails(customerId)

        detailsCall = call

        call.enqueue(
            object : Callback<CustomerLookupResponse> {

                override fun onResponse(
                    call: Call<CustomerLookupResponse>,
                    response: Response<CustomerLookupResponse>
                ) {
                    if (!isAdded || call.isCanceled) return

                    if (!response.isSuccessful) {
                        setLoading(false)

                        showError(
                            if (response.code() == 404) {
                                "Customer ID not found: $customerId"
                            } else {
                                "Could not fetch customer. " +
                                        "HTTP ${response.code()}"
                            }
                        )
                        return
                    }

                    val body = response.body()
                    val customer = body?.customer

                    if (customer == null) {
                        setLoading(false)

                        showError(
                            body?.detail
                                ?: "Customer details were not returned."
                        )
                        return
                    }

                    tvPredictionStatus.text =
                        "Customer found. Running $selectedModel..."

                    requestPrediction(
                        customer.toCustomerRequest(),
                        customerId
                    )
                }

                override fun onFailure(
                    call: Call<CustomerLookupResponse>,
                    t: Throwable
                ) {
                    if (!isAdded || call.isCanceled) return

                    setLoading(false)

                    showError(
                        "Could not fetch customer details. " +
                                (t.message
                                    ?: "Check the backend connection.")
                    )
                }
            }
        )
    }

    private fun requestPrediction(
        customer: CustomerRequest,
        customerId: String
    ) {
        predictionCall?.cancel()

        val call = ApiClient.apiService.runPrediction(
            customer,
            selectedModel
        )

        predictionCall = call

        call.enqueue(
            object : Callback<PredictionResponse> {

                override fun onResponse(
                    call: Call<PredictionResponse>,
                    response: Response<PredictionResponse>
                ) {
                    if (!isAdded || call.isCanceled) return

                    setLoading(false)

                    if (!response.isSuccessful) {
                        showError(
                            "Prediction failed. HTTP ${response.code()}"
                        )
                        return
                    }

                    val result = response.body()

                    if (result == null) {
                        showError(
                            "The server returned an empty response."
                        )
                        return
                    }

                    displayPrediction(result, customerId)
                }

                override fun onFailure(
                    call: Call<PredictionResponse>,
                    t: Throwable
                ) {
                    if (!isAdded || call.isCanceled) return

                    setLoading(false)

                    showError(
                        "Could not connect to prediction service. " +
                                (t.message ?: "Please try again.")
                    )
                }
            }
        )
    }

    private fun displayPrediction(
        result: PredictionResponse,
        customerId: String
    ) {
        val probability =
            (result.churn_probability * 100.0)
                .coerceIn(0.0, 100.0)

        val isChurning = result.prediction.equals(
            "Yes",
            ignoreCase = true
        )

        tvPredictionStatus.text =
            "Customer ID: $customerId\n" +
                    if (isChurning) {
                        "Prediction: Customer Likely to Churn"
                    } else {
                        "Prediction: Customer Likely to Stay"
                    }

        val probabilityText = String.format(
            Locale.US,
            "Churn Probability: %.2f%%",
            probability
        )

        val coloredText = SpannableStringBuilder(probabilityText)
        val percentageStart = probabilityText.indexOf(':') + 2

        val probabilityColor = when {
            probability < 30.0 -> Color.rgb(22, 163, 74)
            probability < 70.0 -> Color.rgb(202, 138, 4)
            else -> Color.rgb(220, 38, 38)
        }

        coloredText.setSpan(
            ForegroundColorSpan(probabilityColor),
            percentageStart,
            probabilityText.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        tvChurnProbability.text = coloredText
        progressChurnProbability.progress = probability.toInt()

        displayShapExplanation(result)
        displayRetentionRecommendations(result)

        context?.let {
            Toast.makeText(
                it,
                "Prediction completed using ${result.model_used}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /**
     * Displays SHAP values returned by the backend.
     *
     * This function does not calculate SHAP values locally.
     * Actual explanations must be included in the API response.
     */
    private fun displayShapExplanation(result: PredictionResponse) {
        val features = result.top_contributing_features

        if (features.isEmpty()) {
            tvShapExplanation.text =
                "No SHAP explanations were returned by the server.\n\n" +
                        "Please verify that the backend calculates SHAP " +
                        "values and includes top_contributing_features " +
                        "in its response."

            tvShapExplanation.setTextColor(
                Color.rgb(100, 116, 139)
            )
            return
        }

        val output = SpannableStringBuilder()

        output.append("TOP CONTRIBUTING FEATURES\n\n")

        features.forEachIndexed { index, feature ->
            val heading = "${index + 1}. ${feature.feature}\n"
            val headingStart = output.length

            output.append(heading)

            output.setSpan(
                StyleSpan(Typeface.BOLD),
                headingStart,
                output.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            output.setSpan(
                ForegroundColorSpan(Color.rgb(23, 32, 51)),
                headingStart,
                output.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            val shapValue = String.format(
                Locale.US,
                "%.4f",
                feature.shap_value
            )

            output.append("SHAP value: ")

            val valueStart = output.length
            output.append(shapValue)
            output.append("\n")

            output.setSpan(
                StyleSpan(Typeface.BOLD),
                valueStart,
                valueStart + shapValue.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            output.setSpan(
                ForegroundColorSpan(Color.rgb(37, 99, 235)),
                valueStart,
                valueStart + shapValue.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            val direction = feature.direction
                .trim()
                .ifBlank { "Not specified by the model" }

            output.append("Contribution: ")

            val directionStart = output.length
            output.append(direction)
            output.append("\n\n")

            val normalizedDirection =
                direction.lowercase(Locale.ROOT)

            val directionColor = when {
                normalizedDirection.contains("increase") ||
                        normalizedDirection.contains("higher churn") ||
                        normalizedDirection.contains("toward churn") ||
                        normalizedDirection.contains("positive") ->
                    Color.rgb(220, 38, 38)

                normalizedDirection.contains("decrease") ||
                        normalizedDirection.contains("lower churn") ||
                        normalizedDirection.contains("toward stay") ||
                        normalizedDirection.contains("negative") ->
                    Color.rgb(22, 163, 74)

                else -> Color.rgb(100, 116, 139)
            }

            output.setSpan(
                ForegroundColorSpan(directionColor),
                directionStart,
                directionStart + direction.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            if (index < features.lastIndex) {
                output.append("────────────────────\n\n")
            }
        }

        output.append(
            "Note: SHAP values describe feature contributions " +
                    "relative to a model reference output. Their exact " +
                    "interpretation depends on the model and the backend's " +
                    "SHAP output convention."
        )

        tvShapExplanation.text = output
        tvShapExplanation.setTextColor(
            Color.rgb(71, 85, 105)
        )
    }

    private fun displayRetentionRecommendations(
        result: PredictionResponse
    ) {
        val recommendations =
            result.retention_recommendations

        tvRetentionRecommendations.text =
            if (recommendations.isNotEmpty()) {
                recommendations.mapIndexed {
                        index, recommendation ->

                    "${index + 1}. ${recommendation.area}\n" +
                            recommendation.recommendation
                }.joinToString("\n\n")
            } else {
                "No retention recommendations were returned."
            }
    }

    private fun setLoading(isLoading: Boolean) {
        btnRunPrediction.isEnabled = !isLoading

        btnRunPrediction.text =
            if (isLoading) {
                "Please wait..."
            } else {
                "Run Prediction"
            }
    }

    private fun showError(message: String) {
        tvPredictionStatus.text = "Prediction Unavailable"
        tvChurnProbability.text = message

        tvChurnProbability.setTextColor(Color.RED)
        progressChurnProbability.progress = 0

        tvShapExplanation.text =
            "SHAP explanation is unavailable because the prediction " +
                    "did not complete successfully."

        tvRetentionRecommendations.text =
            "Retention recommendations are unavailable."

        context?.let {
            Toast.makeText(
                it,
                message,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun CustomerRecord.toCustomerRequest(): CustomerRequest {
        return CustomerRequest(
            gender = gender,
            SeniorCitizen = SeniorCitizen,
            Partner = Partner,
            Dependents = Dependents,
            tenure = tenure,
            PhoneService = PhoneService,
            MultipleLines = MultipleLines,
            InternetService = InternetService,
            OnlineSecurity = OnlineSecurity,
            OnlineBackup = OnlineBackup,
            DeviceProtection = DeviceProtection,
            TechSupport = TechSupport,
            StreamingTV = StreamingTV,
            StreamingMovies = StreamingMovies,
            Contract = Contract,
            PaperlessBilling = PaperlessBilling,
            PaymentMethod = PaymentMethod,
            MonthlyCharges = MonthlyCharges,
            TotalCharges = TotalCharges
        )
    }

    override fun onDestroyView() {
        suggestionCall?.cancel()
        detailsCall?.cancel()
        predictionCall?.cancel()

        super.onDestroyView()
    }
}