package com.svas.app.activities

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface
import com.svas.app.R
import com.google.firebase.auth.FirebaseAuth
import okhttp3.*
import org.json.JSONObject
import org.json.JSONArray
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

class SellerOrdersActivity : Activity() {

    private lateinit var ordersContainer: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmpty: TextView

    private val client = OkHttpClient()

    private val baseUrl = "http://127.0.0.1:3000"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_seller_orders)

        ordersContainer = findViewById(R.id.ordersContainer)
        progressBar = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)

    }

    private fun loadSellerOrders() {

        progressBar.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        ordersContainer.removeAllViews()

        val user = FirebaseAuth.getInstance().currentUser

        if (user == null) {
            progressBar.visibility = View.GONE
            Toast.makeText(this, "Please login first", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        user.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token ?: return@addOnSuccessListener

                val request = Request.Builder()
                    .url("$baseUrl/seller-orders")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(call: Call, e: IOException) {
                        runOnUiThread {
                            progressBar.visibility = View.GONE
                            Toast.makeText(
                                this@SellerOrdersActivity,
                                "Network error: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {

                        val body = response.body?.string()

                        runOnUiThread {

                            progressBar.visibility = View.GONE

                            if (!response.isSuccessful || body == null) {
                                Toast.makeText(
                                    this@SellerOrdersActivity,
                                    "Unable to load orders",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@runOnUiThread
                            }

                            try {
                                val json = JSONObject(body)
                                val orders = json.getJSONArray("orders")

                                if (orders.length() == 0) {
                                    tvEmpty.visibility = View.VISIBLE
                                    return@runOnUiThread
                                }

                                for (i in 0 until orders.length()) {
                                    displayOrder(orders.getJSONObject(i))
                                }

                            } catch (e: Exception) {
                                Toast.makeText(
                                    this@SellerOrdersActivity,
                                    "Error: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                })
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                Toast.makeText(this, "Authentication failed", Toast.LENGTH_SHORT).show()
            }
    }

    private fun displayOrder(order: JSONObject) {

        val orderId = order.getString("orderId")
        val customerName = order.optString("customerName", "Customer")
        val total = order.optDouble("totalAmount", 0.0)
        val status = order.optString("orderStatus", "PLACED")
        val paymentMethod = order.optString("paymentMethod", "COD")

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(20, 20, 20, 20)
        card.setBackgroundColor(Color.WHITE)

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        params.setMargins(0, 0, 0, 20)
        card.layoutParams = params

        addText(card, "Order ID: $orderId", 15, true)
        addText(card, "Customer: $customerName", 16, true)

        addText(card, "Payment: $paymentMethod", 14, false)

        addText(card, "Total: ₹$total", 16, true)

        addText(card, "Status: $status", 16, true)

        val items = order.optJSONArray("items") ?: JSONArray()

        addText(card, "Ordered Products:", 15, true)

        for (i in 0 until items.length()) {

            val item = items.getJSONObject(i)

            val name = item.optString("name", "Product")
            val quantity = item.optInt("quantity", 1)
            val price = item.optDouble("price", 0.0)

            addText(
                card,
                "$name  |  Qty: $quantity  |  ₹$price",
                14,
                false
            )
        }

        val btnUpdate = Button(this)

        when (status) {

            "PLACED" -> {
                btnUpdate.text = "CONFIRM ORDER"
                btnUpdate.setOnClickListener {
                    updateOrderStatus(orderId, "CONFIRMED")
                }
            }

            "CONFIRMED" -> {
                btnUpdate.text = "START PROCESSING"
                btnUpdate.setOnClickListener {
                    updateOrderStatus(orderId, "PROCESSING")
                }
            }

            "PROCESSING" -> {
                btnUpdate.text = "READY FOR PICKUP"
                btnUpdate.setOnClickListener {
                    updateOrderStatus(orderId, "READY_FOR_PICKUP")
                }
            }

            else -> {
                btnUpdate.visibility = View.GONE
            }
        }

        card.addView(btnUpdate)

        if (status == "PLACED" || status == "CONFIRMED") {

            val btnCancel = Button(this)
            btnCancel.text = "CANCEL ORDER"

            btnCancel.setOnClickListener {
                updateOrderStatus(orderId, "CANCELLED")
            }

            card.addView(btnCancel)
        }

        ordersContainer.addView(card)
    }

    private fun addText(
        parent: LinearLayout,
        value: String,
        size: Int,
        bold: Boolean
    ) {

        val textView = TextView(this)

        textView.text = value
        textView.textSize = size.toFloat()
        textView.setTextColor(Color.BLACK)

        if (bold) {
            textView.setTypeface(null, Typeface.BOLD)
        }

        textView.setPadding(0, 6, 0, 6)

        parent.addView(textView)
    }

    private fun updateOrderStatus(orderId: String, newStatus: String) {

        val user = FirebaseAuth.getInstance().currentUser ?: return

        user.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token ?: return@addOnSuccessListener

                val json = JSONObject()
                json.put("orderStatus", newStatus)

                val body = json.toString().toRequestBody(
                    "application/json".toMediaType()
                )

                val request = Request.Builder()
                    .url("$baseUrl/seller-orders/$orderId/status")
                    .addHeader("Authorization", "Bearer $token")
                    .patch(body)
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(call: Call, e: IOException) {

                        runOnUiThread {
                            Toast.makeText(
                                this@SellerOrdersActivity,
                                "Network error: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {

                        val responseBody = response.body?.string()

                        runOnUiThread {

                            if (response.isSuccessful) {

                                Toast.makeText(
                                    this@SellerOrdersActivity,
                                    "Order status updated!",
                                    Toast.LENGTH_SHORT
                                ).show()

                                loadSellerOrders()

                            } else {

                                Toast.makeText(
                                    this@SellerOrdersActivity,
                                    responseBody ?: "Status update failed",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                })
            }
            .addOnFailureListener {
                Toast.makeText(this, "Authentication failed", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onResume() {
        super.onResume()

        if (::ordersContainer.isInitialized) {
            loadSellerOrders()
        }
    }
}