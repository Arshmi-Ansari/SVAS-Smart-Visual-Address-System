package com.svas.app.utils

import android.content.Context
import android.net.Uri
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException

object VisualAddressUploadApi {

    private val client = OkHttpClient()

    fun upload(
        context: Context,
        fileUri: Uri,
        resourceType: String,
        onSuccess: (JSONObject) -> Unit,
        onError: (String) -> Unit
    ) {

        CloudinarySignatureApi.getSignature(
            onSuccess = { signatureData ->

                try {
                    val cloudName =
                        signatureData.getString("cloudName")

                    val apiKey =
                        signatureData.getString("apiKey")

                    val signature =
                        signatureData.getString("signature")

                    val timestamp =
                        signatureData.getLong("timestamp")

                    val folder =
                        signatureData.getString("folder")

                    val uploadPreset =
                        signatureData.getString("uploadPreset")

                    val deliveryType =
                        signatureData.getString("type")

                    val mimeType =
                        context.contentResolver.getType(fileUri)
                            ?: if (resourceType == "video") {
                                "video/mp4"
                            } else {
                                "image/jpeg"
                            }

                    val inputStream =
                        context.contentResolver.openInputStream(fileUri)
                            ?: throw IOException("Cannot read selected file")

                    val fileBytes = inputStream.use {
                        it.readBytes()
                    }

                    val fileBody = RequestBody.create(
                        mimeType.toMediaTypeOrNull(),
                        fileBytes
                    )

                    val multipartBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)

                        .addFormDataPart(
                            "file",
                            "visual_address",
                            fileBody
                        )

                        .addFormDataPart("api_key", apiKey)
                        .addFormDataPart("timestamp", timestamp.toString())
                        .addFormDataPart("signature", signature)
                        .addFormDataPart("folder", folder)
                        .addFormDataPart("type", deliveryType)
                        .addFormDataPart("upload_preset", uploadPreset)

                        .build()

                    val uploadUrl =
                        "https://api.cloudinary.com/v1_1/$cloudName/auto/upload"

                    val request = Request.Builder()
                        .url(uploadUrl)
                        .post(multipartBody)
                        .build()

                    client.newCall(request).enqueue(object : Callback {

                        override fun onFailure(
                            call: Call,
                            e: IOException
                        ) {
                            onError(
                                e.message ?: "Cloudinary upload failed"
                            )
                        }

                        override fun onResponse(
                            call: Call,
                            response: Response
                        ) {

                            response.use {

                                val responseText =
                                    it.body?.string()

                                if (it.isSuccessful &&
                                    responseText != null
                                ) {

                                    onSuccess(
                                        JSONObject(responseText)
                                    )

                                } else {

                                    onError(
                                        responseText
                                            ?: "Upload failed"
                                    )
                                }
                            }
                        }
                    })

                } catch (e: Exception) {

                    onError(
                        e.message ?: "Unable to prepare Visual Address"
                    )
                }
            },

            onError = { error ->
                onError(error)
            }
        )
    }
}
