package com.example.churninsight.ui.customers

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AutoCompleteTextView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.Filter
import android.widget.Filterable
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.churninsight.ApiClient
import com.example.churninsight.CustomerLookupResponse
import com.example.churninsight.CustomerRecord
import com.example.churninsight.CustomerSuggestionsResponse
import com.example.churninsight.R
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.util.Locale

/**
 * Adapter for the Customer ID suggestion dropdown.
 *
 * The default ArrayAdapter filter re-filters stale data on every keystroke, which conflicts
 * with the server-side search. This adapter exposes a pass-through filter, so the list shown
 * is exactly the list returned by the backend.
 */
private class SuggestionAdapter(context: Context) : BaseAdapter(), Filterable {

    private val inflater = LayoutInflater.from(context)
    private var items: List<String> = emptyList()

    fun submit(newItems: List<String>) {
        items = newItems.toList()
        notifyDataSetChanged()
    }

    fun clear() = submit(emptyList())

    override fun getCount() = items.size

    override fun getItem(position: Int): String = items[position]

    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val tv = (convertView as? TextView)
            ?: inflater.inflate(
                android.R.layout.simple_dropdown_item_1line,
                parent,
                false
            ) as TextView
        tv.text = items[position]
        return tv
    }

    private val noFilter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            return FilterResults().apply {
                values = items
                count = items.size
            }
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            notifyDataSetChanged()
        }
    }

    override fun getFilter(): Filter = noFilter
}

class CustomersFragment : Fragment() {

    private lateinit var etCustomerId: AutoCompleteTextView
    private lateinit var btnSearchCustomer: Button
    private lateinit var tvCustomerSearchHint: TextView
    private lateinit var tvCustomerDetails: TextView

    private lateinit var suggestionsAdapter: SuggestionAdapter

    private var isFormatting = false
    private var isSelectingSuggestion = false

    private var suggestionCall: Call<CustomerSuggestionsResponse>? = null
    private var detailsCall: Call<CustomerLookupResponse>? = null

    private var latestSuggestionQuery = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_customers,
            container,
            false
        )
    }


    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etCustomerId = view.findViewById(R.id.etCustomerId)
        btnSearchCustomer = view.findViewById(R.id.btnSearchCustomer)
        tvCustomerSearchHint = view.findViewById(R.id.tvCustomerSearchHint)
        tvCustomerDetails = view.findViewById(R.id.tvCustomerDetails)

        suggestionsAdapter = SuggestionAdapter(requireContext())

        etCustomerId.apply {
            setAdapter(suggestionsAdapter)
            threshold = 1
            setText("")
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            isSingleLine = true
            dropDownHeight = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        }

        // Select a suggestion and search for that customer.
        etCustomerId.setOnItemClickListener { _, _, position, _ ->
            val selectedId = suggestionsAdapter.getItem(position)

            isSelectingSuggestion = true
            etCustomerId.setText(selectedId)
            etCustomerId.setSelection(etCustomerId.text.length)
            isSelectingSuggestion = false

            etCustomerId.dismissDropDown()
            searchCustomer()
        }

        etCustomerId.addTextChangedListener(object : TextWatcher {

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

                val original = s?.toString() ?: ""
                val oldCursor = etCustomerId.selectionStart.coerceAtLeast(0)
                val formatted = formatCustomerId(original)

                if (original != formatted) {
                    val cursorPosition = calculateCursorPosition(
                        original,
                        formatted,
                        oldCursor
                    )

                    isFormatting = true
                    etCustomerId.setText(formatted)
                    etCustomerId.setSelection(
                        cursorPosition.coerceIn(0, formatted.length)
                    )
                    isFormatting = false
                }

                updateKeyboard(formatted)

                val normalizedQuery = normalizeQuery(formatted)

                if (normalizedQuery.isBlank()) {
                    suggestionCall?.cancel()
                    latestSuggestionQuery = ""
                    suggestionsAdapter.clear()
                    etCustomerId.dismissDropDown()
                } else {
                    loadSuggestions(formatted)
                }
            }
        })

        // Allow the user to reopen suggestions by tapping the field.
        etCustomerId.setOnClickListener {
            if (suggestionsAdapter.count > 0) {
                etCustomerId.showDropDown()
            }
        }

        btnSearchCustomer.setOnClickListener {
            searchCustomer()
        }

        etCustomerId.setOnEditorActionListener { _, actionId, _ ->
            if (
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE
            ) {
                searchCustomer()
                true
            } else {
                false
            }
        }
    }



    private fun formatCustomerId(input: String): String {
        val cleaned = input.uppercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() || it == '-' }

        val digits = cleaned
            .takeWhile { it.isDigit() }
            .take(4)

        val letters = cleaned
            .dropWhile { it.isDigit() || it == '-' }
            .filter { it.isLetter() }
            .take(5)

        return when {
            digits.length < 4 -> digits
            letters.isEmpty() && cleaned.endsWith("-") -> "$digits-"
            letters.isEmpty() -> digits
            else -> "$digits-$letters"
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

        while (position < formatted.length &&
            seen < charactersBeforeCursor
        ) {
            if (formatted[position].isLetterOrDigit()) {
                seen++
            }
            position++
        }

        if (charactersBeforeCursor >= 4 &&
            formatted.length > 4 &&
            position == 4
        ) {
            position = 5
        }

        return position.coerceAtMost(formatted.length)
    }

    private fun updateKeyboard(customerId: String) {
        val digitsEntered = customerId.takeWhile { it.isDigit() }.length

        val desiredInputType = if (digitsEntered < 4) {
            InputType.TYPE_CLASS_NUMBER
        } else {
            InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }

        if (etCustomerId.inputType != desiredInputType) {
            val cursor = etCustomerId.selectionStart
                .coerceIn(0, etCustomerId.text.length)

            etCustomerId.inputType = desiredInputType
            etCustomerId.setSelection(cursor)
        }
    }




    // Customer IDs are stored as "1236-WFCDV", so the dash must be restored after four digits
    // before querying the backend. Examples: "1236W" -> "1236-W", "1236" -> "1236".
    private fun normalizeQuery(text: String): String {
        val clean = text.trim().uppercase(Locale.ROOT).replace("-", "")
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
            etCustomerId.dismissDropDown()
            return
        }

        if (normalizedQuery == latestSuggestionQuery) return

        latestSuggestionQuery = normalizedQuery
        suggestionCall?.cancel()

        val requestQuery = normalizedQuery

        android.util.Log.d(
            "CustomerSuggestions",
            "REQUEST: query=$requestQuery"
        )

        suggestionCall = ApiClient.apiService
            .getCustomerSuggestions(requestQuery)

        suggestionCall?.enqueue(
            object : Callback<CustomerSuggestionsResponse> {

                override fun onResponse(
                    call: Call<CustomerSuggestionsResponse>,
                    response: Response<CustomerSuggestionsResponse>
                ) {
                    if (!isAdded || call.isCanceled) return
                    if (requestQuery != latestSuggestionQuery) return

                    if (!response.isSuccessful) {
                        android.util.Log.e(
                            "CustomerSuggestions",
                            "HTTP ERROR: query=$requestQuery, code=${response.code()}"
                        )
                        return
                    }

                    val results = response.body()?.suggestions.orEmpty()

                    android.util.Log.d(
                        "CustomerSuggestions",
                        "RESULTS: query=$requestQuery, results=$results"
                    )

                    // Replace the displayed suggestions with the latest server response.
                    suggestionsAdapter.submit(results)

                    android.util.Log.d(
                        "CustomerSuggestions",
                        "ADAPTER CHECK: query=$requestQuery, " +
                                "results=${results.size}, count=${suggestionsAdapter.count}"
                    )

                    etCustomerId.post {
                        if (!isAdded) return@post

                        val currentQuery = normalizeQuery(etCustomerId.text.toString())

                        val shouldShow =
                            etCustomerId.hasFocus() &&
                                    currentQuery == requestQuery &&
                                    suggestionsAdapter.count > 0

                        if (shouldShow) {
                            android.util.Log.d(
                                "CustomerSuggestions",
                                "SHOW dropdown: query=$requestQuery, " +
                                        "text=${etCustomerId.text}, " +
                                        "count=${suggestionsAdapter.count}, " +
                                        "focus=${etCustomerId.hasFocus()}"
                            )

                            etCustomerId.showDropDown()
                        } else {
                            android.util.Log.d(
                                "CustomerSuggestions",
                                "DISMISS dropdown: query=$requestQuery, " +
                                        "text=${etCustomerId.text}, " +
                                        "count=${suggestionsAdapter.count}, " +
                                        "focus=${etCustomerId.hasFocus()}, " +
                                        "currentQuery=$currentQuery"
                            )

                            etCustomerId.dismissDropDown()
                        }
                    }
                }

                override fun onFailure(
                    call: Call<CustomerSuggestionsResponse>,
                    t: Throwable
                ) {
                    if (
                        !call.isCanceled &&
                        isAdded &&
                        requestQuery == latestSuggestionQuery
                    ) {
                        android.util.Log.e(
                            "CustomerSuggestions",
                            "REQUEST FAILED: query=$requestQuery",
                            t
                        )
                    }
                }
            }
        )
    }




    private fun searchCustomer() {
        val customerId = etCustomerId.text
            .toString()
            .trim()
            .uppercase(Locale.ROOT)

        if (!customerId.matches(Regex("\\d{4}-[A-Z0-9]{5}"))) {
            tvCustomerSearchHint.text = "Enter a valid Customer ID"
            tvCustomerDetails.text =
                "Use the format 7590-VHVEG: four digits followed by five letters or numbers."
            return
        }

        suggestionCall?.cancel()
        detailsCall?.cancel()

        etCustomerId.dismissDropDown()

        val inputMethodManager = requireContext()
            .getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

        inputMethodManager.hideSoftInputFromWindow(
            etCustomerId.windowToken,
            0
        )

        btnSearchCustomer.isEnabled = false
        tvCustomerSearchHint.text = "Searching..."
        tvCustomerDetails.text = "Loading customer details..."

        detailsCall = ApiClient.apiService
            .getCustomerDetails(customerId)

        detailsCall?.enqueue(
            object : Callback<CustomerLookupResponse> {

                override fun onResponse(
                    call: Call<CustomerLookupResponse>,
                    response: Response<CustomerLookupResponse>
                ) {
                    if (!isAdded || call.isCanceled) return

                    btnSearchCustomer.isEnabled = true

                    if (response.isSuccessful) {
                        val customer = response.body()?.customer

                        if (customer != null) {
                            tvCustomerSearchHint.text =
                                "Customer ID: ${customer.customerID}"

                            tvCustomerDetails.text =
                                formatCustomerDetails(customer)
                        } else {
                            tvCustomerSearchHint.text = "Customer not found"
                            tvCustomerDetails.text =
                                response.body()?.detail
                                    ?: "No customer details were returned."
                        }
                    } else {
                        tvCustomerSearchHint.text = "Customer not found"
                        tvCustomerDetails.text =
                            "No customer was found with ID $customerId."
                    }
                }

                override fun onFailure(
                    call: Call<CustomerLookupResponse>,
                    t: Throwable
                ) {
                    if (!isAdded || call.isCanceled) return

                    btnSearchCustomer.isEnabled = true
                    tvCustomerSearchHint.text = "Connection error"
                    tvCustomerDetails.text =
                        "Could not connect to the backend. Check that the API is running and your phone is connected to the network."
                }
            }
        )
    }

    private fun formatCustomerDetails(customer: CustomerRecord): String {
        return """
            CUSTOMER PROFILE

            Customer ID: ${customer.customerID}
            Gender: ${customer.gender}
            Senior Citizen: ${if (customer.SeniorCitizen == 1) "Yes" else "No"}
            Partner: ${customer.Partner}
            Dependents: ${customer.Dependents}

            ACCOUNT DETAILS

            Tenure: ${customer.tenure} months
            Phone Service: ${customer.PhoneService}
            Multiple Lines: ${customer.MultipleLines}
            Internet Service: ${customer.InternetService}

            ADD-ON SERVICES

            Online Security: ${customer.OnlineSecurity}
            Online Backup: ${customer.OnlineBackup}
            Device Protection: ${customer.DeviceProtection}
            Tech Support: ${customer.TechSupport}
            Streaming TV: ${customer.StreamingTV}
            Streaming Movies: ${customer.StreamingMovies}

            BILLING DETAILS

            Contract: ${customer.Contract}
            Paperless Billing: ${customer.PaperlessBilling}
            Payment Method: ${customer.PaymentMethod}
            Monthly Charges: $${"%.2f".format(Locale.US, customer.MonthlyCharges)}
            Total Charges: $${"%.2f".format(Locale.US, customer.TotalCharges)}

            CURRENT CHURN STATUS

            Churn: ${customer.Churn}
        """.trimIndent()
    }

    override fun onDestroyView() {
        suggestionCall?.cancel()
        detailsCall?.cancel()
        super.onDestroyView()
    }
}