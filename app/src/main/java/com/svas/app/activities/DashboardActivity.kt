package com.svas.app.activities

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper

class DashboardActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        val tvWelcome = findViewById<TextView>(R.id.tvWelcome)
        val tvRole = findViewById<TextView>(R.id.tvRole)
        val tvInfo = findViewById<TextView>(R.id.tvDashboardInfo)

        val btnLogout = findViewById<Button>(R.id.btnLogout)
        val btnMyDeliveries = findViewById<Button>(R.id.btnMyDeliveries)

        btnMyDeliveries.visibility = View.GONE

        val uid = FirebaseHelper.currentUserId()

        if (uid == null) {
            goToLogin()
            return
        }

        FirebaseHelper.db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->

                if (!document.exists()) {
                    FirebaseHelper.auth.signOut()
                    goToLogin()
                    return@addOnSuccessListener
                }

                val name = document.getString("name") ?: "User"
                val role = document.getString("role") ?: ""

                val approvalStatus =
                    document.getString("approvalStatus") ?: "NOT_REQUIRED"

                tvWelcome.text = "Hello, $name!"

                when (role) {

                    "customer" -> {
                        startActivity(
                            Intent(
                                this,
                                CustomerDashboardActivity::class.java
                            )
                        )
                        finish()
                        return@addOnSuccessListener
                    }

                    "seller" -> {

                        if (approvalStatus == "APPROVED") {
                            tvRole.text = "Role: Seller"
                            tvInfo.text = "Manage your shop and products."
                        } else {
                            tvRole.text = "Seller Account: Pending"
                            tvInfo.text = "Waiting for admin approval."
                        }
                    }

                    "delivery" -> {

                        if (approvalStatus == "APPROVED") {

                            tvRole.text = "Role: Delivery Partner"
                            tvInfo.text =
                                "View assigned deliveries and customer Visual Addresses."

                            btnMyDeliveries.visibility = View.VISIBLE

                            btnMyDeliveries.setOnClickListener {

                                val intent = Intent(
                                    this,
                                    DeliveryOrdersActivity::class.java
                                )

                                startActivity(intent)
                            }

                        } else {

                            tvRole.text = "Delivery Partner: Pending"
                            tvInfo.text = "Waiting for admin approval."
                        }
                    }

                    "admin" -> {
                        tvRole.text = "Role: Platform Admin"
                        tvInfo.text =
                            "Manage sellers, delivery partners and marketplace."
                    }

                    else -> {
                        FirebaseHelper.auth.signOut()
                        goToLogin()
                    }
                }
            }
            .addOnFailureListener {
                tvInfo.text =
                    "Unable to load your profile. Please try again."
            }

        btnLogout.setOnClickListener {
            FirebaseHelper.auth.signOut()
            goToLogin()
        }
    }

    private fun goToLogin() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }
}