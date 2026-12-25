package com.svas.app.activities

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.*
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper
import com.bumptech.glide.Glide

class SellerDashboardActivity : Activity() {

    private lateinit var tvWelcome: TextView
    private lateinit var tvApprovalStatus: TextView
    private lateinit var btnAddProduct: Button

    private lateinit var btnMyOrders: Button
    private lateinit var productsContainer: LinearLayout

    private var sellerId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_seller_dashboard)

        tvWelcome = findViewById(R.id.tvWelcome)
        tvApprovalStatus = findViewById(R.id.tvApprovalStatus)
        btnAddProduct = findViewById(R.id.btnAddProduct)
        btnMyOrders = findViewById(R.id.btnMyOrders)
        productsContainer = findViewById(R.id.productsContainer)

        val btnLogout = findViewById<Button>(R.id.btnLogout)

        sellerId = FirebaseHelper.currentUserId() ?: ""

        if (sellerId.isEmpty()) {
            logout()
            return
        }

        btnAddProduct.setOnClickListener {

            val intent = Intent(
                this,
                AddEditProductActivity::class.java
            )

            startActivity(intent)
        }

        btnMyOrders.setOnClickListener {

            val intent = Intent(
                this,
                SellerOrdersActivity::class.java
            )

            startActivity(intent)
        }

        btnLogout.setOnClickListener {
            logout()
        }

    }

    override fun onResume() {
        super.onResume()

        if (sellerId.isNotEmpty()) {
            loadSellerProfile()
        }
    }

    private fun loadSellerProfile() {

        FirebaseHelper.db.collection("users")
            .document(sellerId)
            .get()
            .addOnSuccessListener { document ->

                if (!document.exists() ||
                    document.getString("role") != "seller"
                ) {
                    logout()
                    return@addOnSuccessListener
                }

                val name = document.getString("name") ?: "Seller"

                val status = document.getString("approvalStatus")
                    ?: "PENDING"

                tvWelcome.text = "Welcome, $name!"

                when (status) {

                    "APPROVED" -> {

                        tvApprovalStatus.text =
                            "Account Status: Approved"

                        btnAddProduct.isEnabled = true
                        btnMyOrders.isEnabled = true

                        loadMyProducts()
                    }

                    "PENDING" -> {

                        tvApprovalStatus.text =
                            "Your account is waiting for admin approval."

                        btnAddProduct.isEnabled = false
                        btnMyOrders.isEnabled = false

                        productsContainer.removeAllViews()
                    }

                    "REJECTED" -> {

                        tvApprovalStatus.text =
                            "Your seller application has been rejected."

                        btnAddProduct.isEnabled = false
                        btnMyOrders.isEnabled = false

                        productsContainer.removeAllViews()
                    }

                    else -> {

                        tvApprovalStatus.text =
                            "Unable to verify account status."

                        btnAddProduct.isEnabled = false
                    }
                }
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Profile loading failed",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun loadMyProducts() {

        productsContainer.removeAllViews()

        FirebaseHelper.db.collection("products")
            .whereEqualTo("sellerId", sellerId)
            .get()
            .addOnSuccessListener { result ->

                if (result.isEmpty) {

                    productsContainer.addView(
                        TextView(this).apply {
                            text = "You have not added any products yet."
                            textSize = 15f
                            setPadding(0, 15, 0, 15)
                        }
                    )

                    return@addOnSuccessListener
                }

                for (document in result.documents) {

                    val productId = document.id

                    val name =
                        document.getString("name") ?: "Product"

                    val imageUrl =
                        document.getString("imageUrl") ?: ""

                    val description =
                        document.getString("description") ?: ""

                    val price =
                        document.getDouble("price") ?: 0.0

                    val stock =
                        document.getLong("stock")?.toInt() ?: 0

                    // Main Product Card
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(16, 16, 16, 16)
                        setBackgroundColor(0xFFFFFFFF.toInt())
                    }

// Horizontal row: Details left, Image right
                    val productRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }

// Left side product details
                    val detailsLayout = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                    }

// Product name
                    detailsLayout.addView(TextView(this).apply {
                        text = name
                        textSize = 18f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(0xFF222222.toInt())
                    })

// Product description
                    detailsLayout.addView(TextView(this).apply {
                        text = description
                        textSize = 13f
                        setTextColor(0xFF666666.toInt())
                        maxLines = 2
                    })

// Price and stock
                    detailsLayout.addView(TextView(this).apply {
                        text = "Price: ₹$price\nStock: $stock"
                        textSize = 14f
                        setPadding(0, 10, 0, 0)
                    })

// Right side product image
                    val productImage = ImageView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            (100 * resources.displayMetrics.density).toInt(),
                            (100 * resources.displayMetrics.density).toInt()
                        )
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = "Product Image"
                        setBackgroundColor(0xFFE5EAF3.toInt())
                    }

// Load Cloudinary image
                    if (imageUrl.isNotEmpty()) {
                        Glide.with(this@SellerDashboardActivity)
                            .load(imageUrl)
                            .placeholder(android.R.drawable.ic_menu_gallery)
                            .error(android.R.drawable.ic_menu_report_image)
                            .into(productImage)
                    }

                    productRow.addView(detailsLayout)
                    productRow.addView(productImage)

                    card.addView(productRow)

// Edit and Delete buttons
                    val buttons = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 10, 0, 0)
                    }

                    val editButton = Button(this).apply {
                        text = "Edit"
                        setOnClickListener {
                            val intent = Intent(
                                this@SellerDashboardActivity,
                                AddEditProductActivity::class.java
                            )
                            intent.putExtra("productId", productId)
                            startActivity(intent)
                        }
                    }

                    val deleteButton = Button(this).apply {
                        text = "Delete"
                        setOnClickListener {
                            deleteProduct(productId)
                        }
                    }

                    buttons.addView(editButton)
                    buttons.addView(deleteButton)

                    card.addView(buttons)

                    val params = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )

                    params.bottomMargin = 18

                    productsContainer.addView(card, params)
                }
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Products loading failed",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun deleteProduct(productId: String) {

        FirebaseHelper.db.collection("products")
            .document(productId)
            .delete()
            .addOnSuccessListener {

                Toast.makeText(
                    this,
                    "Product deleted successfully",
                    Toast.LENGTH_SHORT
                ).show()

                loadMyProducts()
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Delete failed",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun logout() {

        FirebaseHelper.auth.signOut()

        val intent = Intent(
            this,
            MainActivity::class.java
        )

        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)

        finish()
    }
}