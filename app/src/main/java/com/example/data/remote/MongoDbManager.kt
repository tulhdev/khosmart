package com.example.data.remote

import android.util.Log
import com.example.data.models.ProductEntity
import com.example.data.models.TransactionEntity
import com.mongodb.ConnectionString
import com.mongodb.MongoClientSettings
import com.mongodb.client.MongoClient
import com.mongodb.client.MongoClients
import com.mongodb.client.MongoCollection
import com.mongodb.client.MongoDatabase
import com.mongodb.client.model.ReplaceOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bson.Document
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object MongoDbManager {
    var isConfigured = false
        private set

    private var mongoClient: MongoClient? = null
    private var database: MongoDatabase? = null
    private var productCollection: MongoCollection<Document>? = null
    private var transactionCollection: MongoCollection<Document>? = null

    private fun getDatabaseName(connectionString: ConnectionString): String {
        val dbFromCs = connectionString.database
        if (!dbFromCs.isNullOrBlank()) {
            return dbFromCs
        }
        val uri = connectionString.toString()
        if (uri.contains("khosmart", ignoreCase = true)) {
            return "khosmart"
        }
        if (uri.contains("fhotel", ignoreCase = true)) {
            return "FHotel"
        }
        return "khosmart"
    }

    private suspend fun fetchDnsJson(name: String, type: String): JSONObject? = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://dns.google/resolve?name=${URLEncoder.encode(name, "UTF-8")}&type=${URLEncoder.encode(type, "UTF-8")}",
            "https://cloudflare-dns.com/dns-query?name=${URLEncoder.encode(name, "UTF-8")}&type=${URLEncoder.encode(type, "UTF-8")}"
        )
        for (urlString in urls) {
            try {
                val url = URL(urlString)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                conn.setRequestProperty("Accept", "application/dns-json")
                val code = conn.responseCode
                if (code == 200) {
                    val reader = BufferedReader(InputStreamReader(conn.inputStream))
                    val sb = StringBuilder()
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        sb.append(line)
                    }
                    reader.close()
                    return@withContext JSONObject(sb.toString())
                }
            } catch (e: Exception) {
                Log.e("MongoDbManager", "Error querying DNS-over-HTTPS from $urlString: ${e.message}")
            }
        }
        null
    }

    private suspend fun resolveSrv(host: String): List<String> {
        val srvName = "_mongodb._tcp.$host"
        val json = fetchDnsJson(srvName, "SRV") ?: return emptyList()
        val list = mutableListOf<String>()
        try {
            if (json.has("Answer")) {
                val answerArray = json.getJSONArray("Answer")
                for (i in 0 until answerArray.length()) {
                    val ans = answerArray.getJSONObject(i)
                    val type = ans.optInt("type", 0)
                    if (type == 33) { // SRV record type is 33
                        val data = ans.getString("data")
                        // Format is: "[Priority] [Weight] [Port] [Target]"
                        val parts = data.trim().split("\\s+".toRegex())
                        if (parts.size >= 4) {
                            val port = parts[2]
                            var target = parts[3]
                            if (target.endsWith(".")) {
                                target = target.substring(0, target.length - 1)
                            }
                            list.add("$target:$port")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Failed to parse SRV details: ${e.message}")
        }
        return list
    }

    private suspend fun resolveTxt(host: String): String? {
        val json = fetchDnsJson(host, "TXT") ?: return null
        try {
            if (json.has("Answer")) {
                val answerArray = json.getJSONArray("Answer")
                val txtParts = mutableListOf<String>()
                for (i in 0 until answerArray.length()) {
                    val ans = answerArray.getJSONObject(i)
                    val type = ans.optInt("type", 0)
                    if (type == 16) { // TXT record type is 16
                        var data = ans.getString("data")
                        if (data.startsWith("\"") && data.endsWith("\"")) {
                            data = data.substring(1, data.length - 1)
                        }
                        txtParts.add(data)
                    }
                }
                if (txtParts.isNotEmpty()) {
                    return txtParts.joinToString("&")
                }
            }
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Failed to parse TXT options: ${e.message}")
        }
        return null
    }

    private suspend fun convertToStandardMongoUri(uri: String): String {
        if (!uri.startsWith("mongodb+srv://")) {
            return uri
        }

        val cleanUri = uri.substring("mongodb+srv://".length)
        val atIndex = cleanUri.lastIndexOf('@')

        val credentials = if (atIndex >= 0) {
            cleanUri.substring(0, atIndex)
        } else {
            ""
        }

        val rest = if (atIndex >= 0) {
            cleanUri.substring(atIndex + 1)
        } else {
            cleanUri
        }

        val firstSlash = rest.indexOf('/')
        val firstQuestion = rest.indexOf('?')

        val hostEnd = when {
            firstSlash >= 0 && firstQuestion >= 0 -> minOf(firstSlash, firstQuestion)
            firstSlash >= 0 -> firstSlash
            firstQuestion >= 0 -> firstQuestion
            else -> rest.length
        }

        val host = rest.substring(0, hostEnd)

        var database = ""
        if (firstSlash >= 0) {
            val dbEnd = if (firstQuestion >= 0) firstQuestion else rest.length
            if (dbEnd > firstSlash + 1) {
                database = rest.substring(firstSlash + 1, dbEnd)
            }
        }

        var originalOptions = ""
        if (firstQuestion >= 0) {
            originalOptions = rest.substring(firstQuestion + 1)
        }

        Log.d("MongoDbManager", "Resolving DNS for Atlas Host: $host")
        val srvHosts = resolveSrv(host)
        if (srvHosts.isEmpty()) {
            Log.w("MongoDbManager", "No SRV records found or DNS resolution failed. Falling back to host directly.")
            val defaultHosts = "$host:27017"
            val fallbackUri = buildString {
                append("mongodb://")
                if (credentials.isNotEmpty()) {
                    append(credentials).append("@")
                }
                append(defaultHosts)
                append("/").append(database)

                val queryParams = mutableListOf<String>()
                queryParams.add("ssl=true")
                queryParams.add("authSource=admin")
                if (originalOptions.isNotEmpty()) {
                    queryParams.add(originalOptions)
                }
                append("?").append(queryParams.joinToString("&"))
            }
            return fallbackUri
        }

        val txtOptions = resolveTxt(host)
        Log.d("MongoDbManager", "Resolved SRV: $srvHosts, TXT: $txtOptions")

        val hostsPart = srvHosts.joinToString(",")

        val standardUri = buildString {
            append("mongodb://")
            if (credentials.isNotEmpty()) {
                append(credentials).append("@")
            }
            append(hostsPart)
            append("/").append(database)

            val queryParams = mutableListOf<String>()
            queryParams.add("ssl=true")

            val mergedKeys = mutableSetOf<String>()

            fun parseAndAddOptions(optionStr: String?) {
                if (optionStr.isNullOrBlank()) return
                val parts = optionStr.split('&')
                for (part in parts) {
                    val kv = part.split('=', limit = 2)
                    if (kv.isNotEmpty()) {
                        val key = kv[0].lowercase().trim()
                        if (key.isNotEmpty() && !mergedKeys.contains(key)) {
                            mergedKeys.add(key)
                            queryParams.add(part)
                        }
                    }
                }
            }

            parseAndAddOptions(originalOptions)
            parseAndAddOptions(txtOptions)

            if (!mergedKeys.contains("authsource")) {
                queryParams.add("authSource=admin")
            }

            if (queryParams.isNotEmpty()) {
                append("?").append(queryParams.joinToString("&"))
            }
        }

        return standardUri
    }

    suspend fun initializeConn(password: String): Boolean = withContext(Dispatchers.IO) {
        if (password.isBlank() || password == "PUT_PASSWORD_HERE" || password == "MY_GEMINI_API_KEY") {
            isConfigured = false
            close()
            return@withContext false
        }
        return@withContext try {
            val rawConnectionString = if (password.startsWith("mongodb+srv://") || password.startsWith("mongodb://")) {
                password
            } else {
                "mongodb+srv://lehoangtumaster:${password}@khosmart.qrqpjte.mongodb.net/?appName=khosmart"
            }
            
            val resolvedConnectionString = convertToStandardMongoUri(rawConnectionString)
            Log.d("MongoDbManager", "Bypassed JNDI. Resolved uri: $resolvedConnectionString")
            
            val connectionString = ConnectionString(resolvedConnectionString)
            val settings = MongoClientSettings.builder()
                .applyConnectionString(connectionString)
                .applyToSocketSettings { builder ->
                    builder.connectTimeout(12, TimeUnit.SECONDS)
                    builder.readTimeout(12, TimeUnit.SECONDS)
                }
                .applyToClusterSettings { builder ->
                    builder.serverSelectionTimeout(12, TimeUnit.SECONDS)
                }
                .build()

            close() // Close prior connection
            val client = MongoClients.create(settings)
            val dbName = getDatabaseName(connectionString)
            val db = client.getDatabase(dbName)
            productCollection = db.getCollection("products")
            transactionCollection = db.getCollection("transactions")
            mongoClient = client
            database = db
            isConfigured = true
            Log.d("MongoDbManager", "Successfully connected to MongoDB database: $dbName")
            true
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Failed to setup MongoDB connection", e)
            isConfigured = false
            close()
            false
        }
    }

    fun close() {
        try {
            mongoClient?.close()
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Error closing MongoClient", e)
        }
        mongoClient = null
        database = null
        productCollection = null
        transactionCollection = null
        isConfigured = false
    }

    suspend fun testConnection(password: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val success = initializeConn(password)
            if (!success) {
                return@withContext Result.failure(Exception("Mật khẩu hoặc chuỗi URI kết nối trống hoặc không hợp lệ"))
            }
            database?.runCommand(Document("ping", 1))
            Result.success(true)
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Ping database failed", e)
            isConfigured = false
            close()
            Result.failure(e)
        }
    }

    suspend fun getAllProductsRemote(): List<ProductEntity> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext emptyList<ProductEntity>()
        val list = mutableListOf<ProductEntity>()
        try {
            productCollection?.find()?.forEach { doc ->
                list.add(documentToProduct(doc))
            }
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Error fetching products", e)
        }
        list
    }

    suspend fun upsertProductRemote(product: ProductEntity): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext false
        try {
            val doc = productToDocument(product)
            val filter = Document("_id", product.id)
            val result = productCollection?.replaceOne(filter, doc, ReplaceOptions().upsert(true))
            result != null
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Error upserting product: ${product.name}", e)
            false
        }
    }

    suspend fun deleteProductRemote(id: String): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext false
        try {
            val result = productCollection?.deleteOne(Document("_id", id))
            result != null && result.deletedCount > 0
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Error deleting product id: $id", e)
            false
        }
    }

    suspend fun pushTransactionsRemote(transactions: List<TransactionEntity>): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured || transactions.isEmpty()) return@withContext false
        try {
            var successCount = 0
            transactions.forEach { tx ->
                val filter = Document("_id", tx.id)
                val doc = transactionToDocument(tx)
                val res = transactionCollection?.replaceOne(filter, doc, ReplaceOptions().upsert(true))
                if (res != null) successCount++
            }
            successCount == transactions.size
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Error pushing transactions", e)
            false
        }
    }

    suspend fun getAllTransactionsRemote(): List<TransactionEntity> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext emptyList()
        val list = mutableListOf<TransactionEntity>()
        try {
            transactionCollection?.find()?.forEach { doc ->
                list.add(documentToTransaction(doc))
            }
        } catch (e: Exception) {
            Log.e("MongoDbManager", "Error fetching transactions", e)
        }
        list
    }

    // Converters
    private fun productToDocument(product: ProductEntity): Document {
        return Document()
            .append("_id", product.id)
            .append("sku", product.sku)
            .append("name", product.name)
            .append("category", product.category)
            .append("quantity", product.quantity)
            .append("price", product.price)
            .append("minStock", product.minStock)
            .append("location", product.location)
            .append("description", product.description)
            .append("updatedAt", product.updatedAt)
    }

    private fun documentToProduct(doc: Document): ProductEntity {
        return ProductEntity(
            id = doc.getString("_id") ?: java.util.UUID.randomUUID().toString(),
            sku = doc.getString("sku") ?: "SKU_CONF",
            name = doc.getString("name") ?: "Sản phẩm chưa đặt tên",
            category = doc.getString("category") ?: "Mặc định",
            quantity = doc.getInteger("quantity") ?: doc.getDouble("quantity")?.toInt() ?: 0,
            price = doc.getDouble("price") ?: 0.0,
            minStock = doc.getInteger("minStock") ?: 5,
            location = doc.getString("location") ?: "",
            description = doc.getString("description") ?: "",
            updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
        )
    }

    private fun transactionToDocument(tx: TransactionEntity): Document {
        return Document()
            .append("_id", tx.id)
            .append("sku", tx.sku)
            .append("productName", tx.productName)
            .append("type", tx.type)
            .append("quantity", tx.quantity)
            .append("unitPrice", tx.unitPrice)
            .append("operator", tx.operator)
            .append("timestamp", tx.timestamp)
            .append("remarks", tx.remarks)
    }

    private fun documentToTransaction(doc: Document): TransactionEntity {
        return TransactionEntity(
            id = doc.getString("_id") ?: java.util.UUID.randomUUID().toString(),
            sku = doc.getString("sku") ?: "SKU_CONF",
            productName = doc.getString("productName") ?: "Sản phẩm không rõ",
            type = doc.getString("type") ?: "IMPORT",
            quantity = doc.getInteger("quantity") ?: 0,
            unitPrice = doc.getDouble("unitPrice") ?: 0.0,
            operator = doc.getString("operator") ?: "Nhân viên",
            timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
            remarks = doc.getString("remarks") ?: ""
        )
    }
}
