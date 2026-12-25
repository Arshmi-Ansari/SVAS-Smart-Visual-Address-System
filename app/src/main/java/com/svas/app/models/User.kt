
package com.svas.app.models

data class User(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "",
    val approvalStatus: String = "NOT_REQUIRED",
    val createdAt: Long = System.currentTimeMillis()
)