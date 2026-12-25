package com.svas.app.activities

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface
import com.bumptech.glide.Glide
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper
import android.content.Intent
import android.widget.Button

class CartActivity : Activity() {

    private lateinit var cartContainer: LinearLayout
    private lateinit var tvTotal: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_cart)

        val btnProceedCheckout = findViewById<Button>(R.id.btnProceedCheckout)

        btnProceedCheckout.setOnClickListener {
            startActivity(
                Intent(this, CheckoutActivity::class.java)
            )
        }

        cartContainer = findViewById(R.id.cartContainer)
        tvTotal = findViewById(R.id.tvCartTotal)

        loadCart()
    }

    private fun loadCart() {

        val uid = FirebaseHelper.currentUserId()

        if (uid == null) {
            finish()
            return
        }

        FirebaseHelper.db
            .collection("carts")
            .document(uid)
            .collection("items")
            .get()
            .addOnSuccessListener { result ->

                cartContainer.removeAllViews()

                var total = 0.0

                if (result.isEmpty) {

                    val emptyText = TextView(this).apply {
                        text = "Your cart is empty!"
                        textSize = 20f
                        gravity = Gravity.CENTER
                        setPadding(20, 50, 20, 50)
                    }

                    cartContainer.addView(emptyText)
                    tvTotal.text = "Total: ₹0.00"

                    return@addOnSuccessListener
                }

                for (document in result.documents) {

                    val productId = document.id

                    val name =
                        document.getString("name") ?: "Product"

                    val imageUrl =
                        document.getString("imageUrl") ?: ""

                    val price =
                        document.getDouble("price") ?: 0.0

                    val quantity =
                        document.getLong("quantity")?.toInt() ?: 1

                    total += price * quantity

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(12, 12, 12, 12)
                        setBackgroundColor(Color.WHITE)
                        gravity = Gravity.CENTER_VERTICAL
                    }

                    val image = ImageView(this).apply {

                        layoutParams = LinearLayout.LayoutParams(
                            100,
                            100
                        )

                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }

                    if (imageUrl.isNotEmpty()) {

                        Glide.with(this@CartActivity)
                            .load(imageUrl)
                            .placeholder(
                                android.R.drawable.ic_menu_gallery
                            )
                            .error(
                                android.R.drawable.ic_menu_report_image
                            )
                            .into(image)
                    }

                    val details = LinearLayout(this).apply {

                        orientation = LinearLayout.VERTICAL

                        layoutParams =
                            LinearLayout.LayoutParams(
                                0,
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                1f
                            )

                        setPadding(15, 0, 10, 0)
                    }

                    details.addView(TextView(this).apply {
                        text = name
                        textSize = 17f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.BLACK)
                    })

                    details.addView(TextView(this).apply {
                        text = "Price: ₹$price"
                        textSize = 14f
                    })

                    details.addView(TextView(this).apply {
                        text = "Quantity: $quantity"
                        textSize = 14f
                    })

                    val btnRemove = Button(this).apply {

                        text = "Remove"

                        setOnClickListener {

                            removeCartItem(productId)
                        }
                    }

                    details.addView(btnRemove)

                    card.addView(image)
                    card.addView(details)

                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )

                    params.setMargins(0, 0, 0, 15)

                    cartContainer.addView(card, params)
                }

                tvTotal.text = "Total: ₹${"%.2f".format(total)}"
            }
            .addOnFailureListener {

                Toast.makeText(
                    this,
                    "Unable to load cart",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun removeCartItem(productId: String) {

        val uid = FirebaseHelper.currentUserId() ?: return

        FirebaseHelper.db
            .collection("carts")
            .document(uid)
            .collection("items")
            .document(productId)
            .delete()
            .addOnSuccessListener {

                Toast.makeText(
                    this,
                    "Product removed from cart",
                    Toast.LENGTH_SHORT
                ).show()

                loadCart()
            }
    }
}