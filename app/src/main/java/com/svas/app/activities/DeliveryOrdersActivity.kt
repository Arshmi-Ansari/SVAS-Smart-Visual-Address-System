package com.svas.app.activities

import android.app.Activity
import android.app.Dialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Matrix
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.*
import android.net.Uri
import android.graphics.Typeface
import android.widget.FrameLayout
import com.google.firebase.auth.FirebaseAuth
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import com.bumptech.glide.Glide
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import android.widget.ImageView
import android.content.Context
import androidx.appcompat.widget.AppCompatImageView

class DeliveryOrdersActivity : Activity() {

    private lateinit var ordersContainer: LinearLayout
    private lateinit var tvMessage: TextView

    private val client = OkHttpClient()
    private val baseUrl = "http://127.0.0.1:3000"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(com.svas.app.R.layout.activity_delivery_orders)

        ordersContainer = findViewById(
            com.svas.app.R.id.deliveryOrdersContainer
        )

        tvMessage = findViewById(
            com.svas.app.R.id.tvDeliveryMessage
        )
    }

    private fun loadDeliveryOrders() {

        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            tvMessage.text = "Please login first."
            return
        }

        tvMessage.text = "Loading your deliveries..."

        currentUser.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token

                if (token == null) {
                    tvMessage.text = "Authentication token missing."
                    return@addOnSuccessListener
                }

                val request = Request.Builder()
                    .url("$baseUrl/delivery/my-orders")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(call: Call, e: IOException) {
                        runOnUiThread {
                            tvMessage.text =
                                "Connection failed: ${e.message}"
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response
                    ) {
                        val responseBody = response.body?.string()

                        runOnUiThread {

                            if (!response.isSuccessful) {
                                tvMessage.text =
                                    "Error: ${response.code} - ${responseBody ?: ""}"
                                return@runOnUiThread
                            }

                            try {
                                val json = JSONObject(responseBody ?: "{}")
                                val orders = json.optJSONArray("orders")

                                ordersContainer.removeAllViews()

                                if (orders == null || orders.length() == 0) {
                                    tvMessage.text =
                                        "No deliveries assigned yet."
                                    return@runOnUiThread
                                }

                                tvMessage.text =
                                    "${orders.length()} assigned delivery orders"

                                for (i in 0 until orders.length()) {
                                    addOrderCard(orders.getJSONObject(i))
                                }

                            } catch (e: Exception) {
                                tvMessage.text =
                                    "Data error: ${e.message}"
                            }
                        }
                    }
                })
            }
            .addOnFailureListener { error ->
                tvMessage.text =
                    "Authentication failed: ${error.message}"
            }
    }

    private fun addOrderCard(order: JSONObject) {

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            setBackgroundColor(Color.WHITE)
        }

        val sellerOrderId = order.optString("sellerOrderId")
        val customerName = order.optString("customerName")
        val phone = order.optString("phone")
        val address = order.optString("deliveryAddress")
        val deliveryStatus = order.optString("deliveryStatus")
        val totalAmount = order.optDouble("totalAmount", 0.0)

        addText(card, "Order ID: $sellerOrderId", true)
        addText(card, "Customer: $customerName")
        addText(card, "Phone: $phone")
        addText(card, "Address: $address")
        addText(card, "Amount: ₹$totalAmount")
        addText(card, "Delivery Status: $deliveryStatus", true)

        val items = order.optJSONArray("items")

        if (items != null) {
            addText(card, "Products:", true)

            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue

                val name = item.optString("name", "Product")
                val quantity = item.optInt("quantity", 1)

                addText(card, "$name × $quantity")
            }
        }

        // VISUAL ADDRESS BUTTON

        val hasVisualAddress =
            order.optBoolean("hasVisualAddress", false)

        if (hasVisualAddress && deliveryStatus != "DELIVERED") {

            val btnVisualAddress = Button(this).apply {
                text = "View Visual Address"
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(22, 131, 74))
            }

            btnVisualAddress.setOnClickListener {
                viewVisualAddress(sellerOrderId)
            }

            card.addView(btnVisualAddress)
        }

        // DELIVERY STATUS BUTTONS

        when (deliveryStatus) {

            "ASSIGNED" -> {
                addStatusButton(
                    card,
                    "Mark as Picked Up",
                    sellerOrderId,
                    "PICKED_UP"
                )
            }

            "PICKED_UP" -> {
                addStatusButton(
                    card,
                    "Out for Delivery",
                    sellerOrderId,
                    "OUT_FOR_DELIVERY"
                )
            }

            "OUT_FOR_DELIVERY" -> {

                addStatusButton(
                    card,
                    "Mark as Delivered",
                    sellerOrderId,
                    "DELIVERED"
                )

                addStatusButton(
                    card,
                    "Delivery Failed",
                    sellerOrderId,
                    "DELIVERY_FAILED"
                )
            }

            "DELIVERY_FAILED" -> {
                addStatusButton(
                    card,
                    "Retry Delivery",
                    sellerOrderId,
                    "OUT_FOR_DELIVERY"
                )
            }

            "DELIVERED" -> {
                addText(card, "Order successfully delivered ✓", true)
            }
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        params.bottomMargin = 20

        ordersContainer.addView(card, params)
    }

    // CREATE STATUS BUTTON

    private fun addStatusButton(
        card: LinearLayout,
        buttonText: String,
        sellerOrderId: String,
        newStatus: String
    ) {

        val button = Button(this).apply {
            text = buttonText
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(30, 110, 190))
        }

        button.setOnClickListener {
            updateDeliveryStatus(
                sellerOrderId,
                newStatus,
                button
            )
        }

        card.addView(button)
    }

    // UPDATE DELIVERY STATUS API

    private fun updateDeliveryStatus(
        sellerOrderId: String,
        newStatus: String,
        button: Button
    ) {

        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            Toast.makeText(
                this,
                "Please login first.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        button.isEnabled = false
        button.text = "Updating..."

        currentUser.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token

                if (token == null) {
                    button.isEnabled = true
                    button.text = newStatus
                    return@addOnSuccessListener
                }

                val json = JSONObject().apply {
                    put("deliveryStatus", newStatus)
                }

                val body = RequestBody.create(
                    "application/json; charset=utf-8".toMediaTypeOrNull(),
                    json.toString()
                )

                val request = Request.Builder()
                    .url("$baseUrl/delivery/$sellerOrderId/status")
                    .addHeader("Authorization", "Bearer $token")
                    .patch(body)
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(
                        call: Call,
                        e: IOException
                    ) {
                        runOnUiThread {
                            button.isEnabled = true
                            button.text = "Retry"

                            Toast.makeText(
                                this@DeliveryOrdersActivity,
                                "Connection failed: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response
                    ) {

                        val responseBody = response.body?.string()

                        runOnUiThread {

                            try {

                                val resultJson = JSONObject(
                                    responseBody ?: "{}"
                                )

                                if (response.isSuccessful &&
                                    resultJson.optBoolean("success")
                                ) {

                                    Toast.makeText(
                                        this@DeliveryOrdersActivity,
                                        "Status updated: $newStatus",
                                        Toast.LENGTH_SHORT
                                    ).show()

                                    loadDeliveryOrders()

                                } else {

                                    button.isEnabled = true
                                    button.text = "Retry"

                                    Toast.makeText(
                                        this@DeliveryOrdersActivity,
                                        resultJson.optString(
                                            "message",
                                            "Status update failed."
                                        ),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }

                            } catch (e: Exception) {
                                button.isEnabled = true
                                button.text = "Retry"

                                Toast.makeText(
                                    this@DeliveryOrdersActivity,
                                    "Error: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                })
            }
            .addOnFailureListener {
                button.isEnabled = true
                button.text = "Retry"

                Toast.makeText(
                    this,
                    "Authentication failed.",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    // FETCH SECURE VISUAL ADDRESS URL

    private fun viewVisualAddress(sellerOrderId: String) {

        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            Toast.makeText(
                this,
                "Please login first.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        Toast.makeText(
            this,
            "Loading Visual Address...",
            Toast.LENGTH_SHORT
        ).show()

        currentUser.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token
                    ?: return@addOnSuccessListener

                val request = Request.Builder()
                    .url("$baseUrl/delivery/$sellerOrderId/visual-address")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(
                        call: Call,
                        e: IOException
                    ) {
                        runOnUiThread {
                            Toast.makeText(
                                this@DeliveryOrdersActivity,
                                "Connection failed: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response
                    ) {

                        val responseBody = response.body?.string()

                        runOnUiThread {

                            if (!response.isSuccessful) {
                                Toast.makeText(
                                    this@DeliveryOrdersActivity,
                                    "Access failed: ${response.code}",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@runOnUiThread
                            }

                            try {
                                val json = JSONObject(
                                    responseBody ?: "{}"
                                )

                                val url = json.getString("url")
                                val resourceType =
                                    json.getString("resourceType")

                                showVisualAddress(url, resourceType)

                            } catch (e: Exception) {
                                Toast.makeText(
                                    this@DeliveryOrdersActivity,
                                    "Error: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                })
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Authentication failed.",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    // FULL SCREEN PHOTO / VIDEO VIEWER

    private fun showVisualAddress(
        url: String,
        resourceType: String
    ) {

        val dialog = Dialog(this)

        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        if (resourceType == "image") {

            val imageView = ZoomableImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
            }

            frame.addView(imageView)

            Glide.with(this)
                .load(url)
                .fitCenter()
                .into(imageView)

        } else if (resourceType == "video") {

            val videoView = VideoView(this)

            videoView.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )

            frame.addView(videoView)

            videoView.setVideoURI(Uri.parse(url))

            videoView.setOnPreparedListener { mediaPlayer ->
                mediaPlayer.isLooping = false
                videoView.start()
            }

            videoView.setOnErrorListener { _, _, _ ->
                Toast.makeText(
                    this,
                    "Unable to play video.",
                    Toast.LENGTH_SHORT
                ).show()
                true
            }

        } else {

            Toast.makeText(
                this,
                "Unsupported Visual Address format.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // CLOSE BUTTON

        val closeButton = TextView(this).apply {
            text = "✕"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(20, 15, 20, 15)
            setBackgroundColor(Color.DKGRAY)
        }

        val closeParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END
        )

        frame.addView(closeButton, closeParams)

        closeButton.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setContentView(frame)

        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.black)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
        }

        dialog.show()

        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
    }

    // TEXT VIEW HELPER

    private fun addText(
        parent: LinearLayout,
        value: String,
        bold: Boolean = false
    ) {

        val textView = TextView(this).apply {
            text = value
            textSize = 15f
            setTextColor(Color.BLACK)

            if (bold) {
                setTypeface(null, Typeface.BOLD)
            }

            setPadding(0, 6, 0, 6)
        }

        parent.addView(textView)
    }

    override fun onResume() {
        super.onResume()

        if (::ordersContainer.isInitialized) {
            loadDeliveryOrders()
        }
    }

    // ZOOMABLE IMAGE VIEW

    private class ZoomableImageView(
        context: android.content.Context
    ) : AppCompatImageView(context) {

        private var scaleFactor = 1f
        private var lastX = 0f
        private var lastY = 0f

        private val scaleDetector =
            ScaleGestureDetector(
                context,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {

                    override fun onScale(
                        detector: ScaleGestureDetector
                    ): Boolean {

                        val newScale =
                            (scaleFactor * detector.scaleFactor)
                                .coerceIn(1f, 5f)

                        val factor = newScale / scaleFactor

                        pivotX = detector.focusX
                        pivotY = detector.focusY

                        scaleFactor = newScale

                        scaleX = scaleFactor
                        scaleY = scaleFactor

                        return true
                    }
                }
            )

        override fun onTouchEvent(event: MotionEvent): Boolean {

            scaleDetector.onTouchEvent(event)

            when (event.actionMasked) {

                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                    return true
                }

                MotionEvent.ACTION_MOVE -> {

                    if (!scaleDetector.isInProgress &&
                        scaleFactor > 1f
                    ) {

                        val dx = event.x - lastX
                        val dy = event.y - lastY

                        translationX += dx
                        translationY += dy
                    }

                    lastX = event.x
                    lastY = event.y

                    return true
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    performClick()
                    return true
                }
            }

            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}