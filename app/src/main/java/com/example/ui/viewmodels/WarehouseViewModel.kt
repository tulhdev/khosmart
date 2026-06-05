package com.example.ui.viewmodels

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.WarehouseDatabase
import com.example.data.models.ProductEntity
import com.example.data.models.TransactionEntity
import com.example.data.remote.MongoDbManager
import com.example.data.repository.WarehouseRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class WarehouseViewModel(application: Application) : AndroidViewModel(application) {
    private val db = WarehouseDatabase.getDatabase(application)
    private val repository = WarehouseRepository(db.productDao(), db.transactionDao())

    // Products Flow
    val products: StateFlow<List<ProductEntity>> = repository.allProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Transactions Flow
    val transactions: StateFlow<List<TransactionEntity>> = repository.allTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Search and Categories
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("Tất cả")
    val selectedCategory = _selectedCategory.asStateFlow()

    // Filter statuses
    private val _filterLowStock = MutableStateFlow(false)
    val filterLowStock = _filterLowStock.asStateFlow()

    // Filtered products list
    val filteredProducts: StateFlow<List<ProductEntity>> = combine(
        products, searchQuery, selectedCategory, filterLowStock
    ) { list, query, category, lowStockOnly ->
        list.filter { product ->
            val matchQuery = product.name.contains(query, ignoreCase = true) || product.sku.contains(query, ignoreCase = true)
            val matchCategory = category == "Tất cả" || product.category.equals(category, ignoreCase = true)
            val matchLowStock = !lowStockOnly || product.quantity <= product.minStock
            matchQuery && matchCategory && matchLowStock
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Unique Categories list extracted dynamically
    val categories: StateFlow<List<String>> = products.map { list ->
        val cats = list.map { it.category }.distinct().filter { it.isNotBlank() }.toMutableList()
        cats.add(0, "Tất cả")
        cats
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("Tất cả"))

    // Sync state
    private val _syncState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncState = _syncState.asStateFlow()

    // MongoDB connection password
    private val _mongoPassword = MutableStateFlow("")
    val mongoPassword = _mongoPassword.asStateFlow()

    private val _isMongoConnected = MutableStateFlow(false)
    val isMongoConnected = _isMongoConnected.asStateFlow()

    init {
        // Load default password from SharedPreferences or BuildConfig
        val prefs = application.getSharedPreferences("warehouse_prefs", Context.MODE_PRIVATE)
        val savedPassword = prefs.getString("mongo_pwd", "") ?: ""

        val initialPassword = if (savedPassword.isNotBlank()) {
            savedPassword
        } else {
            val fromConfig = try {
                BuildConfig.MONGODB_PASSWORD.takeIf { it.isNotBlank() && it != "PUT_PASSWORD_HERE" } ?: ""
            } catch (e: Exception) {
                ""
            }
            if (fromConfig.isNotBlank()) {
                fromConfig
            } else {
                "mongodb+srv://lehoangtumaster:123@khosmart.qrqpjte.mongodb.net/?appName=khosmart"
            }
        }

        _mongoPassword.value = initialPassword
        if (initialPassword.isNotBlank()) {
            viewModelScope.launch {
                val success = MongoDbManager.initializeConn(initialPassword)
                _isMongoConnected.value = success
            }
        }

        // Populate sample data if products list is empty
        viewModelScope.launch {
            products.first { true } // Trigger collection
            if (products.value.isEmpty()) {
                insertSampleData()
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun toggleLowStockFilter() {
        _filterLowStock.value = !_filterLowStock.value
    }

    fun updateMongoPassword(password: String) {
        _mongoPassword.value = password
        // Save to SharedPrefs
        val prefs = getApplication<Application>().getSharedPreferences("warehouse_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("mongo_pwd", password).apply()

        // Re-initialize connection
        viewModelScope.launch {
            val success = MongoDbManager.initializeConn(password)
            _isMongoConnected.value = success
        }
    }

    fun saveProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.insertOrUpdate(product)
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.deleteProduct(product)
        }
    }

    fun importStock(sku: String, quantity: Int, remarks: String, price: Double, operator: String) {
        viewModelScope.launch {
            val product = repository.getProductBySku(sku)
            val name = product?.name ?: "Sản phẩm mới ($sku)"
            val tx = TransactionEntity(
                sku = sku,
                productName = name,
                type = "IMPORT",
                quantity = quantity,
                unitPrice = price,
                operator = operator,
                remarks = remarks
            )
            repository.addTransaction(tx)
        }
    }

    fun exportStock(sku: String, quantity: Int, remarks: String, price: Double, operator: String): Boolean {
        var success = false
        viewModelScope.launch {
            val product = repository.getProductBySku(sku) ?: return@launch
            if (product.quantity >= quantity) {
                val tx = TransactionEntity(
                    sku = sku,
                    productName = product.name,
                    type = "EXPORT",
                    quantity = quantity,
                    unitPrice = price,
                    operator = operator,
                    remarks = remarks
                )
                repository.addTransaction(tx)
                success = true
            }
        }
        return success
    }

    fun testConnection() {
        _syncState.value = SyncUiState.Loading("Đang kết nối MongoDB...")
        viewModelScope.launch {
            val result = MongoDbManager.testConnection(_mongoPassword.value)
            result.onSuccess {
                _isMongoConnected.value = true
                _syncState.value = SyncUiState.Success("Kết nối thành công tới MongoDB!")
            }.onFailure { err ->
                _isMongoConnected.value = false
                _syncState.value = SyncUiState.Error(formatMongoError(err))
            }
        }
    }

    private fun formatMongoError(err: Throwable): String {
        val msg = err.localizedMessage ?: err.message ?: ""
        return if (msg.contains("TLSV1_ALERT_INTERNAL_ERROR") || 
                   msg.contains("Boringssl", ignoreCase = true) || 
                   msg.contains("SSLHandshakeException", ignoreCase = true) ||
                   msg.contains("SSLProtocolException", ignoreCase = true) ||
                   err.cause?.localizedMessage?.contains("TLSV1_ALERT_INTERNAL_ERROR") == true) {
            "Lỗi SSL/TLS (Alert 80 - Internal Error).\n\n" +
            "👉 Nguyên nhân: Địa chỉ IP của thiết bị mô phỏng/ứng dụng chưa được cho phép (Whitelisted) trong cấu hình bảo mật Network Access của MongoDB Atlas.\n\n" +
            "Cách khắc phục:\n" +
            "1. Đăng nhập vào trang quản trị MongoDB Atlas.\n" +
            "2. Truy cập mục Security -> Network Access.\n" +
            "3. Bấm 'Add IP Address' và đăng ký IP '0.0.0.0/0' (Allow Access From Anywhere) để cho phép mọi thiết bị kết nối tạm thời.\n" +
            "4. Đợi khoảng 1 phút rồi bấm 'Kiểm tra kết nối' lại."
        } else if (msg.contains("Timeout", ignoreCase = true) || msg.contains("ConnectTimeout", ignoreCase = true)) {
            "Lỗi quá thời gian kết nối (Timeout).\n\n" +
            "👉 Nguyên nhân: Thiết bị không thể thiết lập kết nối tới các máy chủ MongoDB Atlas.\n\n" +
            "Hãy kiểm tra xem:\n" +
            "1. Bạn đã thêm IP 0.0.0.0/0 vào mục IP Whitelist / Network Access của MongoDB Atlas chưa.\n" +
            "2. Kết nối mạng Internet của thiết bị/giả lập của bạn có ổn định không."
        } else {
            "Kết nối thất bại: $msg"
        }
    }

    fun syncNow() {
        _syncState.value = SyncUiState.Loading("Đang bắt đầu đồng bộ...")
        viewModelScope.launch {
            // Reinitialize Connection just to be sure
            val connected = MongoDbManager.initializeConn(_mongoPassword.value)
            if (!connected) {
                _syncState.value = SyncUiState.Error("Vui lòng cấu hình chính xác mật khẩu MongoDB trước khi đồng bộ.")
                return@launch
            }
            _isMongoConnected.value = true
            val result = repository.syncWithMongoDB()
            result.onSuccess { msg ->
                _syncState.value = SyncUiState.Success(msg)
            }.onFailure { err ->
                _syncState.value = SyncUiState.Error(formatMongoError(err))
            }
        }
    }

    fun clearState() {
        _syncState.value = SyncUiState.Idle
    }

    // Sample warehouse stock products (for initial presentation)
    private suspend fun insertSampleData() {
        val sampleProducts = listOf(
            ProductEntity(sku = "FHB01", name = "Bia Heineken Lon (24 Lon/Thùng)", category = "Đồ uống", quantity = 45, price = 420000.0, minStock = 10, location = "Khu A - Kệ 1", description = "Bia chất lượng cao cho phòng tiệc/mini-bar"),
            ProductEntity(sku = "FHW02", name = "Nước suối Aquafina 500ml", category = "Đồ uống", quantity = 120, price = 6000.0, minStock = 20, location = "Khu A - Kệ 2", description = "Nước tinh khiết phục vụ hội nghị"),
            ProductEntity(sku = "FHM03", name = "Dầu gội Sunsilk gói nhỏ (Dây 12 gói)", category = "Hóa mỹ phẩm", quantity = 5, price = 15000.0, minStock = 15, location = "Khu B - Kệ 3", description = "Đồ dùng tiêu hao (Amenities) cho phòng tắm khách sạn"),
            ProductEntity(sku = "FHM04", name = "Bàn chải & Kem đánh răng bộ", category = "Hóa mỹ phẩm", quantity = 8, price = 4500.0, minStock = 50, location = "Khu B - Kệ 4", description = "Amenities phòng standard"),
            ProductEntity(sku = "FHC05", name = "Chăn bông Everon M1", category = "Nội thất", quantity = 15, price = 1850000.0, minStock = 4, location = "Khu C - Hàng 1", description = "Chăn dự phòng cho phòng Suite"),
            ProductEntity(sku = "FHC06", name = "Gối lông vũ FHotel Premium", category = "Nội thất", quantity = 35, price = 320000.0, minStock = 8, location = "Khu C - Hàng 2", description = "Gối siêu mềm cao cấp")
        )
        sampleProducts.forEach { repository.insertOrUpdate(it) }

        // Initial transaction logs
        val sampleTxs = listOf(
            TransactionEntity(sku = "FHB01", productName = "Bia Heineken Lon (24 Lon/Thùng)", type = "IMPORT", quantity = 45, unitPrice = 420000.0, operator = "Anh Bình Admin", remarks = "Nhập số dư kho ban đầu"),
            TransactionEntity(sku = "FHW02", productName = "Nước suối Aquafina 500ml", type = "IMPORT", quantity = 120, unitPrice = 6000.0, operator = "Anh Bình Admin", remarks = "Chuẩn bị cho hội nghị nhóm 20"),
            TransactionEntity(sku = "FHM03", productName = "Dầu gội Sunsilk gói nhỏ (Dây 12 gói)", type = "IMPORT", quantity = 10, unitPrice = 15000.0, operator = "Chị Vy Thủ kho", remarks = "Nhập bổ sung từ nhà cung cấp"),
            TransactionEntity(sku = "FHM03", productName = "Dầu gội Sunsilk gói nhỏ (Dây 12 gói)", type = "EXPORT", quantity = 5, unitPrice = 15000.0, operator = "Chị Vy Thủ kho", remarks = "Cấp phát set phòng VIP 502")
        )
        sampleTxs.forEach { db.transactionDao().insert(it) }
    }
}

sealed class SyncUiState {
    object Idle : SyncUiState()
    data class Loading(val message: String) : SyncUiState()
    data class Success(val message: String) : SyncUiState()
    data class Error(val error: String) : SyncUiState()
}
