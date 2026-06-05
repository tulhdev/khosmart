package com.example.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sku: String,
    val name: String,
    val category: String,
    val quantity: Int = 0,
    val price: Double = 0.0,
    val minStock: Int = 5,
    val location: String = "",
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)
