package com.svas.app.activities

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import android.app.AlertDialog

class AdminDashboardActivity : Activity() {

    private lateinit var sellerContainer: LinearLayout
    private lateinit var deliveryContainer: LinearLayout
    private lateinit var readyOrdersContainer: LinearLayout

    private val client = OkHttpClient()
    private val baseUrl = "http://127.0.0.1:3000"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uid = FirebaseHelper.auth.currentUser?.uid

        if (uid == null) {
            finish()
            return
        }

        FirebaseHelper.db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->

                if (!document.exists() ||
                    document.getString("role") != "admin" ||
                    document.getString("approvalStatus") != "APPROVED"
                ) {
                    FirebaseHelper.auth.signOut()
                    finish()
                    return@addOnSuccessListener
                }

                setContentView(R.layout.activity_admin_dashboard)

                sellerContainer = findViewById(R.id.sellerContainer)
                deliveryContainer = findViewById(R.id.deliveryContainer)
                readyOrdersContainer =
                    findViewById(R.id.readyOrdersContainer)

                val btnLogout = findViewById<Button>(R.id.btnLogout)

                btnLogout.setOnClickListener {
                    logoutAdmin()
                }

                loadRequests()
                loadReadyOrders()
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Admin verification failed",
                    Toast.LENGTH_LONG
                ).show()

                finish()
            }
    }

    private fun logoutAdmin() {

        FirebaseHelper.auth.signOut()

        val intent = Intent(this, MainActivity::class.java)

        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }

    // SELLER AND DELIVERY APPROVAL

    private fun loadRequests() {

        loadPending("seller", sellerContainer)
        loadPending("delivery", deliveryContainer)
    }

    private fun loadPending(
        role: String,
        container: LinearLayout
    ) {

        container.removeAllViews()

        FirebaseHelper.db.collection("users")
            .whereEqualTo("role", role)
            .whereEqualTo("approvalStatus", "PENDING")
            .get()
            .addOnSuccessListener { result ->

                if (result.isEmpty) {
                    container.addView(TextView(this).apply {
                        text = "No pending applications."
                        textSize = 14f
                    })
                    return@addOnSuccessListener
                }

                for (document in result.documents) {

                    val uid = document.id
                    val name = document.getString("name") ?: "Unknown"
                    val email = document.getString("email") ?: ""

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(20, 18, 20, 18)
                        setBackgroundColor(0xFFFFFFFF.toInt())
                    }

                    card.addView(TextView(this).apply {
                        text = name
                        textSize = 18f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(0xFF171717.toInt())
                    })

                    card.addView(TextView(this).apply {
                        text = email
                        textSize = 14f
                        setPadding(0, 6, 0, 12)
                    })

                    val buttons = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.START
                    }

                    val approve = Button(this).apply {
                        text = "Approve"
                        setOnClickListener {
                            updateApproval(uid, "APPROVED")
                        }
                    }

                    val reject = Button(this).apply {
                        text = "Reject"
                        setOnClickListener {
                            updateApproval(uid, "REJECTED")
                        }
                    }

                    buttons.addView(approve)
                    buttons.addView(reject)
                    card.addView(buttons)

                    addCard(container, card)
                }
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Unable to load applications",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun updateApproval(uid: String, status: String) {

        FirebaseHelper.db.collection("users")
            .document(uid)
            .update("approvalStatus", status)
            .addOnSuccessListener {

                Toast.makeText(
                    this,
                    "Application $status successfully",
                    Toast.LENGTH_SHORT
                ).show()

                loadRequests()
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Update failed",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // READY ORDERS

    private fun loadReadyOrders() {

        readyOrdersContainer.removeAllViews()

        readyOrdersContainer.addView(TextView(this).apply {
            text = "Loading ready orders..."
            textSize = 14f
        })

        FirebaseHelper.db.collection("sellerOrders")
            .whereEqualTo("orderStatus", "READY_FOR_PICKUP")
            .get()
            .addOnSuccessListener { result ->

                readyOrdersContainer.removeAllViews()

                if (result.isEmpty) {

                    readyOrdersContainer.addView(
                        TextView(this).apply {
                            text = "No orders waiting for delivery."
                            textSize = 14f
                            setPadding(0, 10, 0, 10)
                        }
                    )

                    return@addOnSuccessListener
                }

                for (document in result.documents) {

                    val sellerOrderId = document.id
                    val sellerId =
                        document.getString("sellerId") ?: ""

                    val customerName =
                        document.getString("customerName") ?: "Customer"

                    val amount =
                        document.getDouble("totalAmount") ?: 0.0

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(20, 18, 20, 18)
                        setBackgroundColor(0xFFFFFFFF.toInt())
                    }

                    addCardText(
                        card,
                        "Order ID: $sellerOrderId",
                        true
                    )

                    addCardText(card, "Customer: $customerName")
                    addCardText(card, "Seller ID: $sellerId")
                    addCardText(card, "Amount: ₹$amount")
                    addCardText(card, "Status: READY FOR PICKUP", true)

                    val assignButton = Button(this).apply {
                        text = "Assign Delivery Partner"

                        setOnClickListener {
                            showDeliveryPartners(sellerOrderId)
                        }
                    }

                    card.addView(assignButton)

                    addCard(readyOrdersContainer, card)
                }
            }
            .addOnFailureListener { error ->

                readyOrdersContainer.removeAllViews()

                addCardText(
                    readyOrdersContainer,
                    "Unable to load orders: ${error.message}"
                )
            }
    }

    // SHOW APPROVED DELIVERY PARTNERS

    private fun showDeliveryPartners(sellerOrderId: String) {

        FirebaseHelper.db.collection("users")
            .whereEqualTo("role", "delivery")
            .whereEqualTo("approvalStatus", "APPROVED")
            .get()
            .addOnSuccessListener { result ->

                if (result.isEmpty) {

                    Toast.makeText(
                        this,
                        "No approved delivery partners available.",
                        Toast.LENGTH_LONG
                    ).show()

                    return@addOnSuccessListener
                }

                val partners = result.documents

                val partnerNames = partners.map {
                    "${it.getString("name") ?: "Delivery Partner"} (${it.getString("email") ?: ""})"
                }

                AlertDialog.Builder(this@AdminDashboardActivity)
                    .setTitle("Select Delivery Partner")
                    .setItems(partnerNames.toTypedArray()) { _, position ->

                        val selectedPartnerId = partners[position].id

                        assignOrder(
                            sellerOrderId,
                            selectedPartnerId
                        )
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Unable to load partners",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // ASSIGN ORDER THROUGH BACKEND API

    private fun assignOrder(
        sellerOrderId: String,
        deliveryPartnerId: String
    ) {

        val currentUser = FirebaseHelper.auth.currentUser ?: return

        currentUser.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token

                if (token == null) {
                    Toast.makeText(
                        this,
                        "Authentication token missing",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@addOnSuccessListener
                }

                val json = JSONObject().apply {
                    put("sellerOrderId", sellerOrderId)
                    put("deliveryPartnerId", deliveryPartnerId)
                }

                val body = json.toString()
                    .toRequestBody("application/json; charset=utf-8".toMediaType())

                val request = Request.Builder()
                    .url("$baseUrl/delivery/assign")
                    .addHeader("Authorization", "Bearer $token")
                    .post(body)
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(
                        call: Call,
                        e: IOException
                    ) {
                        runOnUiThread {

                            Toast.makeText(
                                this@AdminDashboardActivity,
                                "Connection failed: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response
                    ) {

                        val responseText = response.body?.string()

                        runOnUiThread {

                            try {

                                val jsonResponse =
                                    JSONObject(responseText ?: "{}")

                                val message =
                                    jsonResponse.optString(
                                        "message",
                                        "Assignment request completed"
                                    )

                                Toast.makeText(
                                    this@AdminDashboardActivity,
                                    message,
                                    Toast.LENGTH_LONG
                                ).show()

                                if (response.isSuccessful) {
                                    loadReadyOrders()
                                }

                            } catch (e: Exception) {

                                Toast.makeText(
                                    this@AdminDashboardActivity,
                                    "Response error: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                })
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    "Authentication failed: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // HELPER FUNCTIONS

    private fun addCardText(
        parent: LinearLayout,
        value: String,
        bold: Boolean = false
    ) {

        parent.addView(TextView(this).apply {

            text = value
            textSize = 15f
            setTextColor(0xFF222222.toInt())
            setPadding(0, 5, 0, 5)

            if (bold) {
                setTypeface(null, Typeface.BOLD)
            }
        })
    }

    private fun addCard(
        container: LinearLayout,
        card: LinearLayout
    ) {

        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        params.bottomMargin = 16

        container.addView(card, params)
    }
}