package com.example.churninsight.ui.home

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.churninsight.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class HomeFragment : Fragment() {

    companion object {
        private const val TAG = "HomeFragment"
        private const val CSV_FILE =
            "WA_Fn-UseC_-Telco-Customer-Churn.csv"
        private const val MIN_LOADING_TIME = 1000L
    }

    private data class DashboardStats(
        val total: Int,
        val stayed: Int,
        val churned: Int
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_home,
            container,
            false
        )
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)
        loadDashboardStats(view)
    }

    private fun loadDashboardStats(view: View) {
        val overlay = view.findViewById<View>(R.id.loadingOverlay)
        val loadingMessage =
            view.findViewById<TextView>(R.id.tvLoadingMessage)

        overlay.visibility = View.VISIBLE
        loadingMessage.text =
            "Loading dataset and calculating churn statistics"

        // Capture application context before starting the coroutine.
        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            val startTime = System.currentTimeMillis()

            try {
                val stats = async(Dispatchers.IO) {
                    readDashboardStats(appContext)
                }.await()

                // Keep the loading screen visible for at least 1 second.
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed < MIN_LOADING_TIME) {
                    delay(MIN_LOADING_TIME - elapsed)
                }

                displayDashboardStats(view, stats)
                overlay.visibility = View.GONE

            } catch (e: Exception) {
                Log.e(TAG, "Failed to load dashboard statistics", e)

                overlay.visibility = View.GONE

                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        "Unable to load customer data: " +
                                (e.message ?: "Unknown error"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    /**
     * Reads the CSV on a background thread and calculates
     * total, stayed and churned customer counts.
     */
    private fun readDashboardStats(
        context: Context
    ): DashboardStats {

        val assetStream = context.assets.open(CSV_FILE)

        val lines = assetStream.bufferedReader().use {
            it.readLines()
        }

        require(lines.size >= 2) {
            "CSV file is empty or has no customer records."
        }

        val headers = parseCsvLine(lines.first())
            .map { it.trim().removePrefix("\uFEFF") }

        val churnIndex = headers.indexOf("Churn")

        require(churnIndex >= 0) {
            "The Churn column was not found in the CSV."
        }

        var total = 0
        var stayed = 0
        var churned = 0

        lines.drop(1).forEach { line ->
            if (line.isBlank()) return@forEach

            val columns = parseCsvLine(line)

            if (columns.size <= churnIndex) {
                return@forEach
            }

            when (columns[churnIndex].trim()) {
                "No" -> {
                    total++
                    stayed++
                }

                "Yes" -> {
                    total++
                    churned++
                }
            }
        }

        require(total > 0) {
            "No valid customer records were found."
        }

        return DashboardStats(
            total = total,
            stayed = stayed,
            churned = churned
        )
    }

    /**
     * Updates dashboard labels and the distribution bar.
     * Must run on the main thread.
     */
    private fun displayDashboardStats(
        view: View,
        stats: DashboardStats
    ) {
        val churnRate =
            stats.churned * 100.0 / stats.total

        val stayedRate =
            stats.stayed * 100.0 / stats.total

        view.findViewById<TextView>(
            R.id.tvTotalCustomers
        ).text = String.format(
            Locale.US,
            "%,d",
            stats.total
        )

        view.findViewById<TextView>(
            R.id.tvChurnRate
        ).text = String.format(
            Locale.US,
            "%.1f%%",
            churnRate
        )

        view.findViewById<TextView>(
            R.id.tvStayedPercentage
        ).text = String.format(
            Locale.US,
            "%.1f%%",
            stayedRate
        )

        view.findViewById<TextView>(
            R.id.tvStayedCount
        ).text = "${formatCount(stats.stayed)} customers stayed"

        view.findViewById<TextView>(
            R.id.tvChurnedPercentage
        ).text = String.format(
            Locale.US,
            "%.1f%%",
            churnRate
        )

        view.findViewById<TextView>(
            R.id.tvChurnedCount
        ).text = "${formatCount(stats.churned)} customers left"

        updateDistributionBar(
            view = view,
            stayedRate = stayedRate,
            churnRate = churnRate
        )
    }

    private fun updateDistributionBar(
        view: View,
        stayedRate: Double,
        churnRate: Double
    ) {
        val stayedBar =
            view.findViewById<View>(R.id.viewStayedBar)

        val churnedBar =
            view.findViewById<View>(R.id.viewChurnedBar)

        val stayedParams =
            stayedBar.layoutParams as LinearLayout.LayoutParams

        val churnedParams =
            churnedBar.layoutParams as LinearLayout.LayoutParams

        stayedParams.weight = stayedRate.toFloat()
        churnedParams.weight = churnRate.toFloat()

        stayedBar.layoutParams = stayedParams
        churnedBar.layoutParams = churnedParams
    }

    private fun formatCount(value: Int): String {
        return String.format(Locale.US, "%,d", value)
    }

    /**
     * Handles commas inside quoted CSV fields and escaped quotes.
     */
    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val field = StringBuilder()
        var insideQuotes = false
        var i = 0

        while (i < line.length) {
            val char = line[i]

            when {
                char == '"' &&
                        insideQuotes &&
                        i + 1 < line.length &&
                        line[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }

                char == '"' -> {
                    insideQuotes = !insideQuotes
                }

                char == ',' && !insideQuotes -> {
                    result.add(field.toString())
                    field.clear()
                }

                else -> {
                    field.append(char)
                }
            }

            i++
        }

        result.add(field.toString())
        return result
    }
}