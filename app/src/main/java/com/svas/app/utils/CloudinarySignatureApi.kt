package com.svas.app.utils

import com.google.firebase.auth.FirebaseAuth
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

object CloudinarySignatureApi {

    private val client = OkHttpClient()

    private const val BASE_URL = "http://127.0.0.1:3000"

    fun getSignature(
        onSuccess: (JSONObject) -> Unit,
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

                val json = JSONObject()

                val body = json.toString().toRequestBody(
                    "application/json".toMediaType()
                )

                val request = Request.Builder()
                    .url("$BASE_URL/generate-upload-signature")
                    .addHeader(
                        "Authorization",
                        "Bearer $token"
                    )
                    .post(body)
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

                            if (it.isSuccessful && responseBody != null) {
                                onSuccess(JSONObject(responseBody))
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
                onError(it.message ?: "Firebase authentication failed")
            }
    }
}