package com.svas.app.activities

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.*
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper

class MyOrdersActivity : Activity() {

    private lateinit var ordersContainer: LinearLayout
    private lateinit var tvOrdersMessage: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_orders)

        ordersContainer = findViewById(R.id.ordersContainer)
        tvOrdersMessage = findViewById(R.id.tvOrdersMessage)

    }

    private fun loadMyOrders() {

        val uid = FirebaseHelper.currentUserId()

        if (uid == null) {
            Toast.makeText(this, "Please login first", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        tvOrdersMessage.text = "Loading your orders..."

        FirebaseHelper.db
            .collection("orders")
            .whereEqualTo("customerId", uid)
            .get()
            .addOnSuccessListener { result ->

                ordersContainer.removeAllViews()

                if (result.isEmpty) {
                    tvOrdersMessage.text = "You haven't placed any orders yet."
                    return@addOnSuccessListener
                }

                tvOrdersMessage.text = "Total Orders: ${result.size()}"

                val sortedOrders = result.documents.sortedByDescending {
                    it.getLong("createdAt") ?: 0L
                }

                for (document in sortedOrders) {

                    val orderId = document.id
                    val total = document.getDouble("totalAmount") ?: 0.0
                    val paymentMethod =
                        document.getString("paymentMethod") ?: "N/A"
                    val paymentStatus =
                        document.getString("paymentStatus") ?: "PENDING"
                    val orderStatus =
                        document.getString("orderStatus") ?: "PLACED"

                    val sellerStatuses =
                        document.get("sellerStatuses") as? Map<String, Any>
                            ?: emptyMap()

                    val deliveryStatuses =
                        document.get("deliveryStatuses") as? Map<String, Any>
                            ?: emptyMap()

                    val items =
                        document.get("items") as? List<Map<String, Any>>
                            ?: emptyList()

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(20, 20, 20, 20)
                        setBackgroundColor(Color.WHITE)
                    }

                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )

                    params.bottomMargin = 20

                    card.layoutParams = params

                    fun addText(text: String, bold: Boolean = false) {

                        val textView = TextView(this).apply {
                            this.text = text
                            textSize = 15f
                            setTextColor(Color.DKGRAY)

                            if (bold) {
                                setTypeface(null, Typeface.BOLD)
                            }

                            setPadding(0, 6, 0, 6)
                        }

                        card.addView(textView)
                    }

                    addText("Order ID: $orderId", true)

                    addText("Products:", true)

                    for (item in items) {

                        val name = item["name"]?.toString() ?: "Product"
                        val quantity =
                            (item["quantity"] as? Number)?.toInt() ?: 1

                        addText("$name × $quantity")
                    }

                    addText("Total Amount: ₹${String.format("%.2f", total)}", true)

                    addText("Payment Method: $paymentMethod")

                    addText("Payment Status: $paymentStatus")

                    val statusView = TextView(this).apply {
                        text = "Overall Order Status: $orderStatus"
                        textSize = 17f
                        setTextColor(Color.rgb(36, 87, 197))
                        setTypeface(null, Typeface.BOLD)
                        setPadding(0, 12, 0, 6)
                    }

                    card.addView(statusView)

                    addText("Seller-wise Order Status:", true)

                    if (sellerStatuses.isEmpty()) {

                        addText("Seller status not available yet.")

                    } else {

                        for ((sellerId, status) in sellerStatuses) {

                            addText("Seller: $sellerId")
                            addText("Status: ${status.toString()}")
                        }
                    }

                    addText("Delivery Tracking:", true)

                    if (deliveryStatuses.isEmpty()) {
                        addText("Delivery partner has not been assigned yet.")
                    } else {
                        for ((sellerId, status) in deliveryStatuses) {
                            addText("Seller: $sellerId")
                            addText("Delivery Status: ${status.toString()}")
                        }
                    }

                    ordersContainer.addView(card)
                }
            }
            .addOnFailureListener { error ->

                tvOrdersMessage.text = "Unable to load orders."

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Something went wrong",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    override fun onResume() {
        super.onResume()

        if (::ordersContainer.isInitialized) {
            loadMyOrders()
        }
    }
}