package com.svas.app.utils

import com.google.firebase.auth.FirebaseAuth
import okhttp3.*
import java.io.IOException

object SellerOrderApi {

    private val client = OkHttpClient()

    private const val BASE_URL = "http://127.0.0.1:3000"

    fun createSellerOrders(
        orderId: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {

        val user = FirebaseAuth.getInstance().currentUser

        if (user == null) {
            onError("User is not logged in")
            return
        }

        user.getIdToken(true)
            .addOnSuccessListener { result ->

                val token = result.token

                if (token == null) {
                    onError("Firebase token not available")
                    return@addOnSuccessListener
                }

                val request = Request.Builder()
                    .url("$BASE_URL/seller-orders/create/$orderId")
                    .addHeader(
                        "Authorization",
                        "Bearer $token"
                    )
                    .post(
                        RequestBody.create(
                            null,
                            ByteArray(0)
                        )
                    )
                    .build()

                client.newCall(request).enqueue(object : Callback {

                    override fun onFailure(
                        call: Call,
                        e: IOException
                    ) {
                        onError(e.message ?: "Network error")
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response
                    ) {
                        response.use {

                            val responseBody = it.body?.string()

                            if (it.isSuccessful) {
                                onSuccess(
                                    responseBody ?: "Seller orders created"
                                )
                            } else {
                                onError(
                                    responseBody ?: "Backend request failed"
                                )
                            }
                        }
                    }
                })
            }
            .addOnFailureListener {
                onError(it.message ?: "Authentication failed")
            }
    }
}