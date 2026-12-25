package com.svas.app.activities

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.widget.*
import com.svas.app.R
import com.svas.app.utils.FirebaseHelper
import android.net.Uri
import android.content.Intent
import android.widget.Toast
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.svas.app.utils.SellerOrderApi
import com.google.firebase.auth.FirebaseAuth
import android.provider.OpenableColumns
import com.google.firebase.firestore.FieldValue

class CheckoutActivity : AppCompatActivity() {

    private lateinit var btnSelectVisualAddress: Button
    private lateinit var tvVisualAddressStatus: TextView

    private var selectedVisualAddressUri: Uri? = null
    private var visualAddressResourceType: String = ""
    private lateinit var etCustomerName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etAddress: EditText
    private lateinit var rgPaymentMethod: RadioGroup
    private lateinit var tvCheckoutTotal: TextView
    private lateinit var btnPlaceOrder: Button

    private var cameraImageUri: Uri? = null
    private var cameraVideoUri: Uri? = null
    private var totalAmount = 0.0
    private var cartItems = arrayListOf<HashMap<String, Any>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_checkout)

        etCustomerName = findViewById(R.id.etCustomerName)
        etPhone = findViewById(R.id.etPhone)
        etAddress = findViewById(R.id.etAddress)
        rgPaymentMethod = findViewById(R.id.rgPaymentMethod)
        tvCheckoutTotal = findViewById(R.id.tvCheckoutTotal)
        btnPlaceOrder = findViewById(R.id.btnPlaceOrder)

        btnSelectVisualAddress =
            findViewById(R.id.btnSelectVisualAddress)

        tvVisualAddressStatus =
            findViewById(R.id.tvVisualAddressStatus)


        loadCartItems()

        btnPlaceOrder.setOnClickListener {
            validateAndPlaceOrder()
        }

        btnSelectVisualAddress = findViewById(R.id.btnSelectVisualAddress)

        tvVisualAddressStatus = findViewById(R.id.tvVisualAddressStatus)

        btnSelectVisualAddress.setOnClickListener {

            val options = arrayOf(
                "Choose from Gallery",
                "Capture Photo",
                "Record Video"
            )

            android.app.AlertDialog.Builder(this)
                .setTitle("Add Visual Address")
                .setItems(options) { _, position ->

                    when (position) {

                        0 -> openVisualAddressPicker()

                        1 -> checkCameraPermission(false)

                        2 -> checkCameraPermission(true)
                    }
                }
                .show()
        }
    }

    private var pendingCameraAction: Boolean? = null

    private val cameraPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->

            if (isGranted) {

                pendingCameraAction?.let { isVideo ->
                    openVisualAddressCamera(isVideo)
                }

            } else {

                Toast.makeText(
                    this,
                    "Camera permission is required to capture photo or video.",
                    Toast.LENGTH_LONG
                ).show()
            }

            pendingCameraAction = null
        }

    private fun checkCameraPermission(isVideo: Boolean) {

        val permissionStatus = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        )

        if (permissionStatus == PackageManager.PERMISSION_GRANTED) {

            openVisualAddressCamera(isVideo)

        } else {

            pendingCameraAction = isVideo

            cameraPermissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }


    private val takeVisualPhoto =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->

            if (success) {
                selectedVisualAddressUri = cameraImageUri
                visualAddressResourceType = "image"

                tvVisualAddressStatus.text = "House photo captured ✓"
            } else {
                Toast.makeText(
                    this,
                    "Photo capture cancelled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }


    private val takeVisualVideo =
        registerForActivityResult(ActivityResultContracts.CaptureVideo()) { success ->

            if (success) {
                selectedVisualAddressUri = cameraVideoUri
                visualAddressResourceType = "video"

                tvVisualAddressStatus.text = "House video captured ✓"
            } else {
                Toast.makeText(
                    this,
                    "Video capture cancelled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    private fun openVisualAddressCamera(isVideo: Boolean) {

        try {

            val fileName = if (isVideo) {
                "visual_address_${System.currentTimeMillis()}.mp4"
            } else {
                "visual_address_${System.currentTimeMillis()}.jpg"
            }

            val file = File(cacheDir, fileName)

            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )

            if (isVideo) {
                cameraVideoUri = uri
                takeVisualVideo.launch(uri)
            } else {
                cameraImageUri = uri
                takeVisualPhoto.launch(uri)
            }

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Camera error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val PICK_VISUAL_ADDRESS = 1001

    private fun openVisualAddressPicker() {

        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)

        intent.type = "*/*"

        intent.putExtra(
            Intent.EXTRA_MIME_TYPES,
            arrayOf("image/*", "video/*")
        )

        intent.addCategory(Intent.CATEGORY_OPENABLE)

        startActivityForResult(intent, PICK_VISUAL_ADDRESS)
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PICK_VISUAL_ADDRESS &&
            resultCode == RESULT_OK
        ) {

            val uri = data?.data ?: return

            val mimeType = contentResolver.getType(uri) ?: ""

            if (mimeType.startsWith("image/")) {

                visualAddressResourceType = "image"

            } else if (mimeType.startsWith("video/")) {

                visualAddressResourceType = "video"

            } else {

                Toast.makeText(
                    this,
                    "Please select an image or video",
                    Toast.LENGTH_SHORT
                ).show()

                return
            }

            selectedVisualAddressUri = uri

            tvVisualAddressStatus.text =
                if (visualAddressResourceType == "image")
                    "House photo selected ✓"
                else
                    "House video selected ✓"
        }
    }
    private fun loadCartItems() {

        val uid = FirebaseHelper.currentUserId()

        if (uid == null) {
            Toast.makeText(this, "Please login first", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        FirebaseHelper.db
            .collection("carts")
            .document(FirebaseAuth.getInstance().currentUser!!.uid)
            .collection("items")
            .get()
            .addOnSuccessListener { result ->

                cartItems.clear()
                totalAmount = 0.0

                for (document in result.documents) {

                    val item = document.data ?: continue

                    val price = document.getDouble("price") ?: 0.0
                    val quantity = document.getLong("quantity")?.toInt() ?: 0

                    totalAmount += price * quantity

                    val itemData = HashMap<String, Any>(item)
                    itemData["productId"] = document.id

                    cartItems.add(itemData)
                }

                tvCheckoutTotal.text =
                    "Total: ₹${String.format("%.2f", totalAmount)}"

                if (cartItems.isEmpty()) {
                    Toast.makeText(this, "Your cart is empty", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Unable to load cart: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun validateAndPlaceOrder() {

        val name = etCustomerName.text.toString().trim()
        val phone = etPhone.text.toString().trim()
        val address = etAddress.text.toString().trim()

        if (name.isEmpty()) {
            etCustomerName.error = "Enter your name"
            return
        }

        if (phone.length != 10) {
            etPhone.error = "Enter a valid 10-digit mobile number"
            return
        }

        if (address.isEmpty()) {
            etAddress.error = "Enter delivery address"
            return
        }

        if (cartItems.isEmpty()) {
            Toast.makeText(this, "Your cart is empty", Toast.LENGTH_SHORT).show()
            return
        }

        when (rgPaymentMethod.checkedRadioButtonId) {

            R.id.rbCOD -> {
                placeCODOrder(name, phone, address)
            }

            R.id.rbRazorpay -> {
                Toast.makeText(
                    this,
                    "Razorpay integration is the next step.",
                    Toast.LENGTH_LONG
                ).show()
            }

            else -> {
                Toast.makeText(this, "Select a payment method", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun placeCODOrder(
        name: String,
        phone: String,
        address: String
    ) {
        btnPlaceOrder.isEnabled = false
        btnPlaceOrder.text = "Uploading Visual Address..."

        val uri = selectedVisualAddressUri

        android.util.Log.d(
            "SVAS_VISUAL",
            "Selected URI: $uri"
        )

        android.util.Log.d(
            "SVAS_VISUAL",
            "Resource Type: $visualAddressResourceType"
        )

        // If customer has not selected any photo or video
        if (uri == null) {
            saveOrderToFirestore(name, phone, address, null)
            return
        }

        // Upload selected photo/video to Cloudinary
        com.svas.app.utils.VisualAddressUploadApi.upload(
            context = this,
            fileUri = uri,
            resourceType = visualAddressResourceType,

            onSuccess = { response ->

                runOnUiThread {

                    val publicId = response.optString("public_id")

                    android.util.Log.d(
                        "SVAS_VISUAL",
                        "Cloudinary Response: $response"
                    )

                    val resourceType = response.optString("resource_type")
                    val deliveryType = response.optString("type")

                    if (publicId.isBlank()) {
                        btnPlaceOrder.isEnabled = true
                        btnPlaceOrder.text = "PLACE ORDER"

                        Toast.makeText(
                            this,
                            "Visual Address upload failed. Please try again.",
                            Toast.LENGTH_LONG
                        ).show()

                        return@runOnUiThread
                    }

                    val visualAddressData = hashMapOf<String, Any>(
                        "publicId" to publicId,
                        "resourceType" to resourceType,
                        "type" to deliveryType,
                        "format" to response.optString("format")
                    )

                    saveOrderToFirestore(
                        name,
                        phone,
                        address,
                        visualAddressData
                    )
                }
            },

            onError = { error ->

                runOnUiThread {

                    btnPlaceOrder.isEnabled = true
                    btnPlaceOrder.text = "PLACE ORDER"

                    Toast.makeText(
                        this,
                        "Visual Address upload failed: $error",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    private fun saveOrderToFirestore(
        name: String,
        phone: String,
        address: String,
        visualAddressData: HashMap<String, Any>?
    ) {

        val uid = FirebaseHelper.currentUserId() ?: return

        btnPlaceOrder.isEnabled = false
        btnPlaceOrder.text = "Placing Order..."

        val orderData = hashMapOf<String, Any>(
            "customerId" to uid,
            "customerName" to name,
            "phone" to phone,
            "deliveryAddress" to address,
            "items" to cartItems,
            "totalAmount" to totalAmount,
            "paymentMethod" to "COD",
            "paymentStatus" to "PENDING",
            "orderStatus" to "PLACED",
            "createdAt" to System.currentTimeMillis()
        )

        if (visualAddressData != null) {
            orderData["visualAddress"] = visualAddressData
        }

        val orderRef = FirebaseHelper.db
            .collection("orders")
            .document()

        android.util.Log.d(
            "SVAS_VISUAL",
            "Final Order Data: $orderData"
        )

        android.util.Log.d(
            "SVAS_VISUAL",
            "Visual Address Data: $visualAddressData"
        )

        orderRef.set(orderData)
            .addOnSuccessListener {

                SellerOrderApi.createSellerOrders(
                    orderId = orderRef.id,

                    onSuccess = {
                        runOnUiThread {
                            clearCartAfterOrder(
                                "Order placed successfully!"
                            )
                        }
                    },

                    onError = { errorMessage ->

                        runOnUiThread {

                            clearCartAfterOrder(
                                "Order placed, but seller order sync failed. Please contact support."
                            )

                            android.util.Log.e(
                                "SellerOrder",
                                "Seller order sync error: $errorMessage"
                            )
                        }
                    }
                )
            }
            .addOnFailureListener { error ->

                btnPlaceOrder.isEnabled = true
                btnPlaceOrder.text = "PLACE ORDER"

                Toast.makeText(
                    this,
                    "Order failed: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }


    private fun clearCartAfterOrder(message: String) {

        FirebaseHelper.db
            .collection("carts")
            .document(FirebaseAuth.getInstance().currentUser!!.uid)
            .collection("items")
            .get()
            .addOnSuccessListener { result ->

                val batch = FirebaseHelper.db.batch()

                for (document in result.documents) {
                    batch.delete(document.reference)
                }

                batch.commit()
                    .addOnSuccessListener {

                        Toast.makeText(
                            this,
                            message,
                            Toast.LENGTH_LONG
                        ).show()

                        finish()
                    }
                    .addOnFailureListener {

                        Toast.makeText(
                            this,
                            "$message Cart could not be cleared.",
                            Toast.LENGTH_LONG
                        ).show()

                        finish()
                    }
            }
            .addOnFailureListener {

                Toast.makeText(
                    this,
                    "$message Cart could not be cleared.",
                    Toast.LENGTH_LONG
                ).show()

                finish()
            }
    }
}