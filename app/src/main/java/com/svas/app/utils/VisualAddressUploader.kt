package com.svas.app.utils

import android.content.Context
import android.net.Uri
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.MultipartBody
import org.json.JSONObject
import java.io.File
import java.io.IOException

object VisualAddressUploader {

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
                    val timestamp = signatureData.getLong("timestamp")
                    val signature = signatureData.getString("signature")
                    val apiKey = signatureData.getString("apiKey")
                    val cloudName = signatureData.getString("cloudName")
                    val folder = signatureData.getString("folder")
                    val type = signatureData.getString("type")
                    val preset = signatureData.getString("uploadPreset")

                    val mimeType = context.contentResolver
                        .getType(fileUri) ?: "application/octet-stream"

                    val inputStream = context.contentResolver
                        .openInputStream(fileUri)
                        ?: throw Exception("Cannot open selected file")

                    val tempFile = File.createTempFile(
                        "visual_address_",
                        ".tmp",
                        context.cacheDir
                    )

                    inputStream.use { input ->
                        tempFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }

                    val fileBody = tempFile.asRequestBody(
                        mimeType.toMediaType()
                    )

                    val requestBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart(
                            "file",
                            tempFile.name,
                            fileBody
                        )
                        .addFormDataPart("api_key", apiKey)
                        .addFormDataPart("timestamp", timestamp.toString())
                        .addFormDataPart("signature", signature)
                        .addFormDataPart("folder", folder)
                        .addFormDataPart("type", type)
                        .addFormDataPart("upload_preset", preset)
                        .build()

                    val request = Request.Builder()
                        .url(
                            "https://api.cloudinary.com/v1_1/" +
                                    "$cloudName/$resourceType/upload"
                        )
                        .post(requestBody)
                        .build()

                    client.newCall(request).enqueue(object : Callback {

                        override fun onFailure(
                            call: Call,
                            e: IOException
                        ) {
                            tempFile.delete()
                            onError(e.message ?: "Upload failed")
                        }

                        override fun onResponse(
                            call: Call,
                            response: Response
                        ) {
                            response.use {

                                val responseText = it.body?.string()

                                tempFile.delete()

                                if (it.isSuccessful && responseText != null) {
                                    onSuccess(JSONObject(responseText))
                                } else {
                                    onError(
                                        responseText ?: "Cloudinary upload failed"
                                    )
                                }
                            }
                        }
                    })

                } catch (e: Exception) {
                    onError(e.message ?: "Upload preparation failed")
                }
            },

            onError = { error ->
                onError(error)
            }
        )
    }
}