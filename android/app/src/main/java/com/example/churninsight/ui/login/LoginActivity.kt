package com.example.churninsight.ui.login

import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.churninsight.MainActivity
import com.example.churninsight.R

class LoginActivity : AppCompatActivity() {

    private val defaultEmail = "admin@gmail.com"
    private val defaultPassword = "123"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge: system bars aur keyboard ke insets hum khud handle karenge.
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContentView(R.layout.activity_login)

        val rootScroll = findViewById<ScrollView>(R.id.loginRoot)
        val emailInput = findViewById<EditText>(R.id.etEmail)
        val passwordInput = findViewById<EditText>(R.id.etPassword)
        val loginButton = findViewById<Button>(R.id.btnLogin)

        // Keyboard khulne par screen ke neeche padding add karo,
        // taaki password field aur Sign In button keyboard ke upar dikhein.
        ViewCompat.setOnApplyWindowInsetsListener(rootScroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            view.setPadding(
                bars.left,
                bars.top,
                bars.right,
                maxOf(bars.bottom, ime.bottom)
            )
            insets
        }

        // Password field par focus aate hi Sign In button tak scroll kar do.
        passwordInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                rootScroll.postDelayed({
                    rootScroll.smoothScrollTo(0, loginButton.bottom)
                }, 300)
            }
        }

        // Keyboard ke Done button se bhi login ho jaye.
        passwordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin(emailInput, passwordInput)
                true
            } else {
                false
            }
        }

        loginButton.setOnClickListener {
            attemptLogin(emailInput, passwordInput)
        }
    }

    private fun attemptLogin(
        emailInput: EditText,
        passwordInput: EditText
    ) {
        val email = emailInput.text.toString().trim()
        val password = passwordInput.text.toString()

        when {
            email.isEmpty() -> {
                emailInput.error = "Email is required"
                emailInput.requestFocus()
            }

            password.isEmpty() -> {
                passwordInput.error = "Password is required"
                passwordInput.requestFocus()
            }

            email == defaultEmail && password == defaultPassword -> {
                Toast.makeText(
                    this,
                    "Login successful",
                    Toast.LENGTH_SHORT
                ).show()

                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }

            else -> {
                Toast.makeText(
                    this,
                    "Incorrect email or password",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}