package com.example.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sku: String,
    val productName: String,
    val type: String, // "IMPORT" (Nhập kho) or "EXPORT" (Xuất kho)
    val quantity: Int,
    val unitPrice: Double,
    val operator: String = "Nhân viên",
    val timestamp: Long = System.currentTimeMillis(),
    val remarks: String = ""
)
