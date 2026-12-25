package com.svas.app.models

data class Product(

    val productId: String = "",

    val sellerId: String = "",

    val name: String = "",

    val description: String = "",

    val price: Double = 0.0,

    val category: String = "",

    val stock: Int = 0,

    val imageUrl: String = "",

    val createdAt: Long = System.currentTimeMillis(),

    val updatedAt: Long = System.currentTimeMillis()

)