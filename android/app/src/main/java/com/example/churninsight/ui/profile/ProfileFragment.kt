package com.example.churninsight.ui.profile

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.churninsight.R
import com.example.churninsight.ui.login.LoginActivity

class ProfileFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_profile,
            container,
            false
        )
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        val btnLogout = view.findViewById<Button>(R.id.btnLogout)

        btnLogout.setOnClickListener {
            showLogoutConfirmation()
        }
    }

    private fun showLogoutConfirmation() {
        AlertDialog.Builder(requireContext())
            .setTitle("Logout")
            .setMessage("Are you sure you want to log out?")
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.dismiss()
            }
            .setPositiveButton("Log Out") { _, _ ->
                performLogout()
            }
            .show()
    }

    private fun performLogout() {
        // Clear the local login flag.
        // These preference names must match your LoginActivity.
        val preferences = requireContext()
            .getSharedPreferences("auth_prefs", android.content.Context.MODE_PRIVATE)

        preferences.edit()
            .remove("isLoggedIn")
            .apply()

        Toast.makeText(
            requireContext(),
            "Logged out successfully",
            Toast.LENGTH_SHORT
        ).show()

        // Open LoginActivity and remove the current task's history.
        val intent = Intent(requireContext(), LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        startActivity(intent)
    }
}