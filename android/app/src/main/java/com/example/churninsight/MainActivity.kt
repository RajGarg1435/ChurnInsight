package com.example.churninsight

import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.example.churninsight.ui.customers.CustomersFragment
import com.example.churninsight.ui.home.HomeFragment
import com.example.churninsight.ui.predictions.PredictionsFragment
import com.example.churninsight.ui.profile.ProfileFragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class MainActivity : AppCompatActivity() {

    private lateinit var bottomNavigation: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        val mainView = findViewById<View>(R.id.main)

        ViewCompat.setOnApplyWindowInsetsListener(mainView) { view, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                0
            )

            insets
        }

        bottomNavigation = findViewById(R.id.bottomNavigation)

        bottomNavigation.setOnItemSelectedListener { item ->
            val selectedFragment: Fragment = when (item.itemId) {
                R.id.nav_home -> HomeFragment()
                R.id.nav_customers -> CustomersFragment()
                R.id.nav_predictions -> PredictionsFragment()
                R.id.nav_profile -> ProfileFragment()
                else -> HomeFragment()
            }

            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, selectedFragment)
                .commit()

            true
        }

        if (savedInstanceState == null) {
            bottomNavigation.selectedItemId = R.id.nav_home
            testBackendConnection()
        }
    }

    private fun testBackendConnection() {
        ApiClient.apiService.checkHealth()
            .enqueue(object : Callback<HealthResponse> {

                override fun onResponse(
                    call: Call<HealthResponse>,
                    response: Response<HealthResponse>
                ) {
                    if (response.isSuccessful) {
                        Log.d(
                            "ChurnInsightAPI",
                            "Backend connected: ${response.body()?.status}"
                        )
                    } else {
                        Log.e(
                            "ChurnInsightAPI",
                            "Backend error: ${response.code()}"
                        )
                    }
                }

                override fun onFailure(
                    call: Call<HealthResponse>,
                    t: Throwable
                ) {
                    Log.e(
                        "ChurnInsightAPI",
                        "Connection failed: ${t.message}",
                        t
                    )
                }
            })
    }
}
