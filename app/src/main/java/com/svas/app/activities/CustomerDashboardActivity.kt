package com.svas.app.activities

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.*
import android.graphics.Typeface
import android.graphics.Color
import com.bumptech.glide.Glide
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper
import com.google.firebase.firestore.DocumentSnapshot
import android.util.Log
import com.svas.app.utils.CloudinarySignatureApi
class CustomerDashboardActivity : Activity() {

    private lateinit var tvWelcome: TextView
    private lateinit var etSearch: EditText
    private lateinit var productsContainer: LinearLayout

    private var productList = listOf<DocumentSnapshot>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_customer_dashboard)

        Log.e("SVAS_SIGNATURE", "TEST: Customer Dashboard opened")

        CloudinarySignatureApi.getSignature(

            onSuccess = { response ->

                Log.d("SVAS_SIGNATURE", "SUCCESS: $response")

            },

            onError = { error ->

                Log.e("SVAS_SIGNATURE", "ERROR: $error")

            }

        )

        tvWelcome = findViewById(R.id.tvCustomerWelcome)
        etSearch = findViewById(R.id.etSearchProducts)
        productsContainer = findViewById(R.id.productsContainer)

        val btnLogout = findViewById<Button>(R.id.btnCustomerLogout)
        val btnOpenCart = findViewById<Button>(R.id.btnOpenCart)

        btnOpenCart.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    CartActivity::class.java
                )
            )
        }

        val btnMyOrders = findViewById<Button>(R.id.btnMyOrders)

        btnMyOrders.setOnClickListener {
            startActivity(
                Intent(this, MyOrdersActivity::class.java)
            )
        }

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

                val name = document.getString("name") ?: "Customer"
                tvWelcome.text = "Hello, $name!"
            }

        loadProducts()

        etSearch.addTextChangedListener(object : TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?, start: Int, count: Int, after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?, start: Int, before: Int, count: Int
            ) {
                showProducts(s.toString())
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        btnLogout.setOnClickListener {
            FirebaseHelper.auth.signOut()
            goToLogin()
        }
    }

    private fun loadProducts() {

        FirebaseHelper.db.collection("products")
            .get()
            .addOnSuccessListener { result ->

                productList = result.documents
                showProducts("")
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Unable to load products",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun showProducts(search: String) {

        productsContainer.removeAllViews()

        val filteredProducts = productList.filter {
            val name = it.getString("name") ?: ""
            val category = it.getString("category") ?: ""

            name.contains(search, ignoreCase = true) ||
                    category.contains(search, ignoreCase = true)
        }

        if (filteredProducts.isEmpty()) {

            val emptyText = TextView(this).apply {
                text = "No products found."
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(20, 30, 20, 30)
            }

            productsContainer.addView(emptyText)
            return
        }

        filteredProducts.forEach { document ->

            val name = document.getString("name") ?: "Product"
            val description = document.getString("description") ?: ""
            val category = document.getString("category") ?: ""
            val imageUrl = document.getString("imageUrl") ?: ""
            val price = document.getDouble("price") ?: 0.0

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16, 16, 16, 16)
                setBackgroundColor(Color.WHITE)
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }

            details.addView(TextView(this).apply {
                text = name
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.BLACK)
            })

            details.addView(TextView(this).apply {
                text = description
                textSize = 13f
                maxLines = 3
                setTextColor(Color.DKGRAY)
                setPadding(0, 8, 0, 8)
            })

            details.addView(TextView(this).apply {
                text = "Category: $category"
                textSize = 13f
                setTextColor(Color.GRAY)
            })

            details.addView(TextView(this).apply {
                text = "₹$price"
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.rgb(36, 87, 197))
                setPadding(0, 8, 0, 0)
            })

            val image = ImageView(this).apply {

                layoutParams = LinearLayout.LayoutParams(
                    (110 * resources.displayMetrics.density).toInt(),
                    (110 * resources.displayMetrics.density).toInt()
                )

                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(0xFFE5EAF3.toInt())
                contentDescription = name
            }

            if (imageUrl.isNotEmpty()) {
                Glide.with(this@CustomerDashboardActivity)
                    .load(imageUrl)
                    .placeholder(android.R.drawable.ic_menu_gallery)
                    .error(android.R.drawable.ic_menu_report_image)
                    .into(image)
            }

            row.addView(details)
            row.addView(image)

            card.addView(row)

            // Add to Cart Button
            val btnAddToCart = Button(this).apply {

                text = "ADD TO CART"
                textSize = 14f

                setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(
                        Color.rgb(36, 87, 197)
                    )
                )

                setTextColor(Color.WHITE)

                setOnClickListener {

                    addToCart(
                        document.id,
                        name,
                        description,
                        price,
                        imageUrl,
                        document.getString("sellerId") ?: ""
                    )
                }
            }

            card.addView(btnAddToCart)

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            params.setMargins(0, 0, 0, 16)

            productsContainer.addView(card, params)
        }
    }

    private fun addToCart(
        productId: String,
        name: String,
        description: String,
        price: Double,
        imageUrl: String,
        sellerId: String
    ) {

        val uid = FirebaseHelper.currentUserId()

        if (uid == null) {
            Toast.makeText(
                this,
                "Please login first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val cartItemRef = FirebaseHelper.db
            .collection("carts")
            .document(uid)
            .collection("items")
            .document(productId)

        FirebaseHelper.db.runTransaction { transaction ->

            val snapshot = transaction.get(cartItemRef)

            if (snapshot.exists()) {

                val currentQuantity =
                    snapshot.getLong("quantity") ?: 0L

                transaction.update(
                    cartItemRef,
                    "quantity",
                    currentQuantity + 1
                )

            } else {

                val cartData = hashMapOf(
                    "productId" to productId,
                    "sellerId" to sellerId,
                    "name" to name,
                    "description" to description,
                    "price" to price,
                    "imageUrl" to imageUrl,
                    "quantity" to 1
                )

                transaction.set(cartItemRef, cartData)
            }

        }.addOnSuccessListener {

            Toast.makeText(
                this,
                "$name added to cart!",
                Toast.LENGTH_SHORT
            ).show()

        }.addOnFailureListener { error ->

            Toast.makeText(
                this,
                "Unable to add product: ${error.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun goToLogin() {

        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }
}