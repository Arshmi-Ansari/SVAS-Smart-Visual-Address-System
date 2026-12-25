package com.svas.app.activities

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.*
import com.svas.app.R
import com.svas.app.models.User
import com.svas.app.utils.FirebaseHelper

class MainActivity : Activity() {

    private lateinit var etName: EditText
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var roleGroup: RadioGroup
    private lateinit var tvMessage: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etName = findViewById(R.id.etName)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        roleGroup = findViewById(R.id.roleGroup)
        tvMessage = findViewById(R.id.tvMessage)

        val btnRegister = findViewById<Button>(R.id.btnRegister)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        btnRegister.setOnClickListener {
            registerUser()
        }

        btnLogin.setOnClickListener {
            loginUser()
        }

        // Open dashboard if already logged in
        if (FirebaseHelper.auth.currentUser != null) {
            checkLoggedInUser()
        }
    }

    private fun getSelectedRole(): String {

        return when (roleGroup.checkedRadioButtonId) {

            R.id.rbCustomer -> "customer"

            R.id.rbSeller -> "seller"

            R.id.rbDelivery -> "delivery"

            R.id.rbAdmin -> "admin"

            else -> "customer"
        }
    }

    private fun registerUser() {

        val name = etName.text.toString().trim()
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString()
        val role = getSelectedRole()

        if (role == "admin") {
            tvMessage.text = "Admin registration is not allowed."
            return
        }

        if (name.isEmpty() || email.isEmpty() || password.isEmpty()) {
            tvMessage.text = "Please fill all fields."
            return
        }

        if (password.length < 6) {
            tvMessage.text = "Password must have at least 6 characters."
            return
        }

        tvMessage.text = "Creating your account..."

        FirebaseHelper.auth
            .createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->

                if (task.isSuccessful) {

                    val uid = FirebaseHelper.auth.currentUser?.uid

                    if (uid == null) {
                        tvMessage.text = "Account created, but user ID is unavailable."
                        return@addOnCompleteListener
                    }

                    val approvalStatus = when (role) {
                        "seller", "delivery" -> "PENDING"
                        "customer" -> "NOT_REQUIRED"
                        else -> "PENDING"
                    }

                    val user = User(
                        uid = uid,
                        name = name,
                        email = email,
                        role = role,
                        approvalStatus = approvalStatus
                    )

                    FirebaseHelper.db
                        .collection("users")
                        .document(uid)
                        .set(user)
                        .addOnSuccessListener {

                            if (role == "seller" || role == "delivery") {

                                FirebaseHelper.auth.signOut()

                                tvMessage.text =
                                    "Account created successfully! Waiting for admin approval."

                            } else {

                                openDashboard()
                            }
                        }
                        .addOnFailureListener { error ->
                            tvMessage.text =
                                "Profile saving failed: ${error.localizedMessage}"
                        }

                } else {
                    tvMessage.text =
                        task.exception?.localizedMessage ?: "Registration failed."
                }
            }
    }

    private fun loginUser() {

        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString()
        val selectedRole = getSelectedRole()

        if (email.isEmpty() || password.isEmpty()) {
            tvMessage.text = "Enter email and password."
            return
        }

        tvMessage.text = "Logging in..."

        FirebaseHelper.auth
            .signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->

                if (task.isSuccessful) {

                    val uid = FirebaseHelper.auth.currentUser?.uid

                    if (uid == null) {
                        tvMessage.text = "Unable to identify user."
                        return@addOnCompleteListener
                    }

                    FirebaseHelper.db
                        .collection("users")
                        .document(uid)
                        .get()
                        .addOnSuccessListener { document ->

                            if (!document.exists()) {
                                FirebaseHelper.auth.signOut()
                                tvMessage.text = "User profile not found."
                                return@addOnSuccessListener
                            }

                            val savedRole =
                                document.getString("role") ?: ""

                            val approvalStatus =
                                document.getString("approvalStatus") ?: "NOT_REQUIRED"

                            if (savedRole != selectedRole) {

                                FirebaseHelper.auth.signOut()
                                tvMessage.text =
                                    "Incorrect role selected. Please select $savedRole."

                            } else {
                                when (savedRole) {
                                    "admin" -> {
                                        startActivity(
                                            Intent(this, AdminDashboardActivity::class.java)
                                        )
                                        finish()
                                    }

                                    "customer" -> {
                                        openDashboard()
                                    }

                                    "seller" -> {
                                        startActivity(
                                            Intent(this, SellerDashboardActivity::class.java)
                                        )
                                        finish()
                                    }

                                    "delivery" -> {
                                        openDashboard()
                                    }

                                    else -> {
                                        FirebaseHelper.auth.signOut()
                                        tvMessage.text = "Invalid user role."
                                    }
                                }
                            }
                        }
                        .addOnFailureListener { error ->
                            FirebaseHelper.auth.signOut()
                            tvMessage.text =
                                error.localizedMessage ?: "Profile loading failed."
                        }

                } else {
                    tvMessage.text =
                        task.exception?.localizedMessage ?: "Login failed."
                }
            }
    }

    private fun openDashboard() {

        val intent = Intent(this, DashboardActivity::class.java)
        startActivity(intent)
        finish()
    }

    private fun checkLoggedInUser() {

        val uid = FirebaseHelper.auth.currentUser?.uid ?: return

        FirebaseHelper.db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->

                if (!document.exists()) {
                    FirebaseHelper.auth.signOut()
                    return@addOnSuccessListener
                }

                val role = document.getString("role") ?: ""

                when (role) {

                    "admin" -> {
                        val intent = Intent(this, AdminDashboardActivity::class.java)
                        startActivity(intent)
                        finish()
                    }

                    "customer", "delivery" -> {
                        openDashboard()
                    }

                    "seller" -> {
                        val intent = Intent(this, SellerDashboardActivity::class.java)
                        startActivity(intent)
                        finish()
                    }

                    else -> {
                        FirebaseHelper.auth.signOut()
                    }
                }
            }
            .addOnFailureListener {
                FirebaseHelper.auth.signOut()
            }
    }
}
