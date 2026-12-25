package com.svas.app.activities

import androidx.appcompat.app.AppCompatActivity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*

import com.svas.app.R
import com.svas.app.utils.FirebaseHelper
import com.svas.app.utils.CloudinaryConfig

import com.cloudinary.android.MediaManager
import com.cloudinary.android.callback.UploadCallback
import com.cloudinary.android.callback.ErrorInfo

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File


class AddEditProductActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var etDescription: EditText
    private lateinit var etPrice: EditText
    private lateinit var etCategory: EditText
    private lateinit var etStock: EditText

    private lateinit var ivProductImage: ImageView
    private lateinit var btnSave: Button
    private lateinit var progressUpload: ProgressBar

    private var sellerId = ""
    private var productId = ""
    private var existingImageUrl = ""

    private var selectedImageUri: Uri? = null

    private var cameraImageUri: Uri? = null

    private var isNewProduct = true


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_add_edit_product)

        // Initialize views
        etName = findViewById(R.id.etProductName)
        etDescription = findViewById(R.id.etDescription)
        etPrice = findViewById(R.id.etPrice)
        etCategory = findViewById(R.id.etCategory)
        etStock = findViewById(R.id.etStock)

        ivProductImage = findViewById(R.id.ivProductImage)

        btnSave = findViewById(R.id.btnSaveProduct)

        progressUpload = findViewById(R.id.progressUpload)

        val btnSelectImage =
            findViewById<Button>(R.id.btnSelectImage)


        // Get seller ID
        sellerId = FirebaseHelper.currentUserId() ?: ""

        if (sellerId.isEmpty()) {
            finish()
            return
        }


        // Get product ID
        productId = intent.getStringExtra("productId") ?: ""

        isNewProduct = productId.isEmpty()


        // Gallery + Camera options
        btnSelectImage.setOnClickListener {

            val options = arrayOf(
                "Choose from Gallery",
                "Capture Photo"
            )

            android.app.AlertDialog.Builder(this)
                .setTitle("Select Product Image")
                .setItems(options) { _, position ->

                    when (position) {

                        0 -> openGallery()

                        1 -> checkProductCameraPermission()
                    }
                }
                .show()
        }


        // Save product button
        btnSave.setOnClickListener {
            saveProduct()
        }


        // Edit existing product
        if (!isNewProduct) {

            findViewById<TextView>(R.id.tvFormTitle).text =
                "Edit Product"

            btnSave.text = "Update Product"

            loadProduct()
        }
    }

    private val cameraPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->

            if (isGranted) {
                openProductCamera()
            } else {
                Toast.makeText(
                    this,
                    "Camera permission is required!",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val takeProductPhoto =
        registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { success ->

            if (success) {

                selectedImageUri = cameraImageUri

                selectedImageUri?.let {
                    ivProductImage.setImageURI(it)
                }

                Toast.makeText(
                    this,
                    "Product photo captured!",
                    Toast.LENGTH_SHORT
                ).show()

            } else {

                Toast.makeText(
                    this,
                    "Photo capture cancelled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    private fun checkProductCameraPermission() {

        val permissionStatus = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        )

        if (permissionStatus == PackageManager.PERMISSION_GRANTED) {

            openProductCamera()

        } else {

            cameraPermissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    private fun openProductCamera() {

        try {

            val file = File(
                cacheDir,
                "product_${System.currentTimeMillis()}.jpg"
            )

            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )

            cameraImageUri = uri

            takeProductPhoto.launch(uri)

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Camera error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }



    // Open gallery
    private fun openGallery() {

        val intent = Intent(Intent.ACTION_GET_CONTENT)

        intent.type = "image/*"

        startActivityForResult(intent, 101)
    }


    // Handle selected image
    @Deprecated("Using legacy activity result API")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 101 && resultCode == RESULT_OK) {

            selectedImageUri = data?.data

            selectedImageUri?.let {
                ivProductImage.setImageURI(it)
            }
        }
    }


    // Load existing product
    private fun loadProduct() {

        FirebaseHelper.db.collection("products")
            .document(productId)
            .get()
            .addOnSuccessListener { document ->

                if (!document.exists() ||
                    document.getString("sellerId") != sellerId
                ) {

                    Toast.makeText(
                        this,
                        "Product not found or access denied",
                        Toast.LENGTH_LONG
                    ).show()

                    finish()
                    return@addOnSuccessListener
                }


                etName.setText(
                    document.getString("name") ?: ""
                )

                etDescription.setText(
                    document.getString("description") ?: ""
                )

                etPrice.setText(
                    document.getDouble("price")?.toString() ?: ""
                )

                etCategory.setText(
                    document.getString("category") ?: ""
                )

                etStock.setText(
                    document.getLong("stock")?.toString() ?: ""
                )


                existingImageUrl =
                    document.getString("imageUrl") ?: ""
            }

            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    error.localizedMessage ?: "Product loading failed",
                    Toast.LENGTH_LONG
                ).show()

                finish()
            }
    }


    // Validate and save product
    private fun saveProduct() {

        val name = etName.text.toString().trim()

        val description =
            etDescription.text.toString().trim()

        val category =
            etCategory.text.toString().trim()

        val price =
            etPrice.text.toString().toDoubleOrNull()

        val stock =
            etStock.text.toString().toIntOrNull()


        // Empty field validation
        if (
            name.isEmpty() ||
            description.isEmpty() ||
            category.isEmpty() ||
            price == null ||
            stock == null
        ) {

            Toast.makeText(
                this,
                "Please enter all product details correctly",
                Toast.LENGTH_SHORT
            ).show()

            return
        }


        // Price and stock validation
        if (price <= 0 || stock < 0) {

            Toast.makeText(
                this,
                "Enter a valid price and stock",
                Toast.LENGTH_SHORT
            ).show()

            return
        }


        btnSave.isEnabled = false
        btnSave.text = "Saving..."


        // Upload new image
        if (selectedImageUri != null) {

            uploadImage(
                name,
                description,
                category,
                price,
                stock
            )

        }

        // Use existing image while editing
        else if (existingImageUrl.isNotEmpty()) {

            saveProductToFirestore(
                name,
                description,
                category,
                price,
                stock,
                existingImageUrl
            )

        }

        // Image required
        else {

            btnSave.isEnabled = true
            btnSave.text = "Save Product"

            Toast.makeText(
                this,
                "Please select a product image",
                Toast.LENGTH_SHORT
            ).show()
        }
    }


    // Upload image to Cloudinary
    private fun uploadImage(
        name: String,
        description: String,
        category: String,
        price: Double,
        stock: Int
    ) {

        val uri = selectedImageUri ?: return

        progressUpload.visibility = View.VISIBLE

        btnSave.isEnabled = false


        // Generate product ID only once
        if (isNewProduct && productId.isEmpty()) {

            productId = FirebaseHelper.db
                .collection("products")
                .document().id
        }


        MediaManager.get()
            .upload(uri)
            .unsigned(CloudinaryConfig.UPLOAD_PRESET)

            .callback(object : UploadCallback {

                override fun onStart(requestId: String) {
                    // Upload started
                }


                override fun onProgress(
                    requestId: String,
                    bytes: Long,
                    totalBytes: Long
                ) {
                    // Upload progress
                }


                override fun onSuccess(
                    requestId: String,
                    resultData: Map<*, *>
                ) {

                    val imageUrl =
                        resultData["secure_url"] as? String


                    if (imageUrl != null) {

                        saveProductToFirestore(
                            name,
                            description,
                            category,
                            price,
                            stock,
                            imageUrl
                        )

                    } else {

                        progressUpload.visibility = View.GONE

                        btnSave.isEnabled = true

                        Toast.makeText(
                            this@AddEditProductActivity,
                            "Image URL not received!",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }


                override fun onError(
                    requestId: String,
                    error: ErrorInfo
                ) {

                    progressUpload.visibility = View.GONE

                    btnSave.isEnabled = true

                    btnSave.text =
                        if (isNewProduct) "Save Product"
                        else "Update Product"


                    Toast.makeText(
                        this@AddEditProductActivity,
                        error.description ?: "Image upload failed",
                        Toast.LENGTH_LONG
                    ).show()
                }


                override fun onReschedule(
                    requestId: String,
                    error: ErrorInfo
                ) {
                    // Upload will be retried
                }

            })
            .dispatch()
    }


    // Save product details to Firestore
    private fun saveProductToFirestore(
        name: String,
        description: String,
        category: String,
        price: Double,
        stock: Int,
        imageUrl: String
    ) {

        val id = productId


        val productData = hashMapOf<String, Any>(

            "productId" to id,

            "sellerId" to sellerId,

            "name" to name,

            "description" to description,

            "price" to price,

            "category" to category,

            "stock" to stock,

            "imageUrl" to imageUrl,

            "updatedAt" to System.currentTimeMillis()
        )


        val document = FirebaseHelper.db
            .collection("products")
            .document(id)


        // Create new product or update existing product
        val operation = if (isNewProduct) {

            productData["createdAt"] =
                System.currentTimeMillis()

            document.set(productData)

        } else {

            document.update(productData)
        }


        operation

            .addOnSuccessListener {

                progressUpload.visibility = View.GONE

                Toast.makeText(
                    this,
                    "Product saved successfully!",
                    Toast.LENGTH_SHORT
                ).show()

                finish()
            }


            .addOnFailureListener { error ->

                progressUpload.visibility = View.GONE

                btnSave.isEnabled = true

                btnSave.text =
                    if (isNewProduct) "Save Product"
                    else "Update Product"


                Toast.makeText(
                    this,
                    error.localizedMessage
                        ?: "Product saving failed",
                    Toast.LENGTH_LONG
                ).show()
            }
    }
}