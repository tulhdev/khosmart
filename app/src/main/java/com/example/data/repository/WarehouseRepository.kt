package com.example.data.repository

import android.util.Log
import com.example.data.local.ProductDao
import com.example.data.local.TransactionDao
import com.example.data.models.ProductEntity
import com.example.data.models.TransactionEntity
import com.example.data.remote.MongoDbManager
import kotlinx.coroutines.flow.Flow

class WarehouseRepository(
    private val productDao: ProductDao,
    private val transactionDao: TransactionDao
) {
    val allProducts: Flow<List<ProductEntity>> = productDao.getAllProductsFlow()
    val allTransactions: Flow<List<TransactionEntity>> = transactionDao.getAllTransactionsFlow()

    suspend fun getProductBySku(sku: String): ProductEntity? {
        return productDao.getProductBySku(sku)
    }

    suspend fun getProductById(id: String): ProductEntity? {
        return productDao.getProductById(id)
    }

    suspend fun insertOrUpdate(product: ProductEntity) {
        productDao.insertOrUpdate(product)
        if (MongoDbManager.isConfigured) {
            try {
                MongoDbManager.upsertProductRemote(product)
            } catch (e: Exception) {
                Log.e("WarehouseRepository", "Async remote upsert failed for ${product.name}", e)
            }
        }
    }

    suspend fun deleteProduct(product: ProductEntity) {
        productDao.delete(product)
        if (MongoDbManager.isConfigured) {
            try {
                MongoDbManager.deleteProductRemote(product.id)
            } catch (e: Exception) {
                Log.e("WarehouseRepository", "Async remote delete failed for ${product.id}", e)
            }
        }
    }

    suspend fun addTransaction(transaction: TransactionEntity) {
        // 1. Save locally
        transactionDao.insert(transaction)

        // 2. Adjust local product stock quantity immediately
        val product = productDao.getProductBySku(transaction.sku)
        if (product != null) {
            val newQuantity = when (transaction.type) {
                "IMPORT" -> product.quantity + transaction.quantity
                "EXPORT" -> (product.quantity - transaction.quantity).coerceAtLeast(0)
                else -> product.quantity
            }
            val updatedProduct = product.copy(
                quantity = newQuantity,
                updatedAt = System.currentTimeMillis()
            )
            // Save local and sync update to remote
            productDao.insertOrUpdate(updatedProduct)
            if (MongoDbManager.isConfigured) {
                try {
                    MongoDbManager.upsertProductRemote(updatedProduct)
                } catch (e: Exception) {
                    Log.e("WarehouseRepository", "Async remote update failed during transaction sync", e)
                }
            }
        }

        // 3. Push transaction to MongoDB
        if (MongoDbManager.isConfigured) {
            try {
                MongoDbManager.pushTransactionsRemote(listOf(transaction))
            } catch (e: Exception) {
                Log.e("WarehouseRepository", "Async remote push transaction failed for $transaction", e)
            }
        }
    }

    // Bidirectional timestamp-based Merge Synchronization
    suspend fun syncWithMongoDB(): Result<String> {
        if (!MongoDbManager.isConfigured) {
            return Result.failure(Exception("MongoDB chưa được kết nối. Vui lòng thiết lập mật khẩu."))
        }
        return try {
            Log.d("WarehouseRepository", "Starting Sync with MongoDB...")
            // Fetch remote lists
            val remoteProducts = MongoDbManager.getAllProductsRemote()
            val remoteTxs = MongoDbManager.getAllTransactionsRemote()

            // Fetch local lists
            val localProducts = productDao.getAllProducts()
            val localTxs = transactionDao.getAllTransactions()

            val remoteProductMap = remoteProducts.associateBy { it.id }
            val localProductMap = localProducts.associateBy { it.id }

            var productsUploaded = 0
            var productsDownloaded = 0

            val localUpserts = mutableListOf<ProductEntity>()
            val allProductIds = remoteProductMap.keys + localProductMap.keys

            for (id in allProductIds) {
                val local = localProductMap[id]
                val remote = remoteProductMap[id]

                if (local != null && remote != null) {
                    // Conflict Resolution: newer timestamp wins
                    if (local.updatedAt > remote.updatedAt) {
                        MongoDbManager.upsertProductRemote(local)
                        productsUploaded++
                    } else if (remote.updatedAt > local.updatedAt) {
                        localUpserts.add(remote)
                        productsDownloaded++
                    }
                } else if (local != null) {
                    // Exists locally but not remotely -> Upload
                    MongoDbManager.upsertProductRemote(local)
                    productsUploaded++
                } else if (remote != null) {
                    // Exists remotely but not locally -> Download
                    localUpserts.add(remote)
                    productsDownloaded++
                }
            }

            if (localUpserts.isNotEmpty()) {
                productDao.insertOrUpdateList(localUpserts)
            }

            // Sync Transactions (Id comparison)
            val remoteTxIds = remoteTxs.map { it.id }.toSet()
            val localTxIds = localTxs.map { it.id }.toSet()

            var txsUploaded = 0
            var txsDownloaded = 0

            // Push locally created transactions that don't exist remotely
            val txsToPush = localTxs.filter { !remoteTxIds.contains(it.id) }
            if (txsToPush.isNotEmpty()) {
                MongoDbManager.pushTransactionsRemote(txsToPush)
                txsUploaded = txsToPush.size
            }

            // Pull remotely created transactions that don't exist locally
            val txsToPull = remoteTxs.filter { !localTxIds.contains(it.id) }
            if (txsToPull.isNotEmpty()) {
                transactionDao.insertList(txsToPull)
                txsDownloaded = txsToPull.size
            }

            Result.success(
                "Đồng bộ thành công!\n" +
                "- Đồng bộ sản phẩm: Tải lên $productsUploaded, Tải xuống $productsDownloaded\n" +
                "- Đồng bộ giao dịch: Gửi đi $txsUploaded, Nhận về $txsDownloaded"
            )
        } catch (e: Exception) {
            Log.e("WarehouseRepository", "Synchronization failed", e)
            Result.failure(e)
        }
    }
}
