package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.ProductEntity

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProductListScreen(
    products: List<ProductEntity>,
    categories: List<String>,
    selectedCategory: String,
    searchQuery: String,
    filterLowStock: Boolean,
    onSearchChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onToggleLowStock: () -> Unit,
    onSaveProduct: (ProductEntity) -> Unit,
    onDeleteProduct: (ProductEntity) -> Unit,
    onImportStock: (sku: String, qty: Int, remarks: String, price: Double, op: String) -> Unit,
    onExportStock: (sku: String, qty: Int, remarks: String, price: Double, op: String) -> Boolean,
    preSelectedProduct: ProductEntity? = null,
    onClearPreSelected: () -> Unit = {}
) {
    var showAddEditDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var selectedProductForAction by remember { mutableStateOf<ProductEntity?>(null) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }

    // Handle initial preselected product
    LaunchedEffect(preSelectedProduct) {
        if (preSelectedProduct != null) {
            selectedProductForAction = preSelectedProduct
            showImportDialog = true
            onClearPreSelected()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("products_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search & Filter Header
            Surface(
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Tìm kiếm tên hoặc mã SKU...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Xóa")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_search_input"),
                        shape = MaterialTheme.shapes.medium
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Horizontal Categories filter
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(categories) { cat ->
                            val isSelected = cat == selectedCategory
                            FilterChip(
                                selected = isSelected,
                                onClick = { onCategorySelect(cat) },
                                label = { Text(cat) },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Low stock filter chip
                    FilterChip(
                        selected = filterLowStock,
                        onClick = onToggleLowStock,
                        label = { Text("Sắp hết hàng (Tồn ≤ ĐM)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (filterLowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = if (filterLowStock) {
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else FilterChipDefaults.filterChipColors()
                    )
                }
            }

            // Products list
            if (products.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Không tìm thấy sản phẩm nào",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(products, key = { it.id }) { product ->
                        ProductItemCard(
                            product = product,
                            onOptionClick = { action ->
                                selectedProductForAction = product
                                when (action) {
                                    ProductAction.IMPORT -> showImportDialog = true
                                    ProductAction.EXPORT -> showExportDialog = true
                                    ProductAction.EDIT -> {
                                        editingProduct = product
                                        showAddEditDialog = true
                                    }
                                    ProductAction.DELETE -> onDeleteProduct(product)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Add Floating Action Button (FAB)
        FloatingActionButton(
            onClick = {
                editingProduct = null
                showAddEditDialog = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_product_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Thêm sản phẩm")
        }
    }

    // --- DIALOGS ---

    // Add / Edit Product Dialog
    if (showAddEditDialog) {
        val prod = editingProduct
        AddEditProductDialog(
            product = prod,
            onDismiss = { showAddEditDialog = false },
            onConfirm = { saved ->
                onSaveProduct(saved)
                showAddEditDialog = false
            }
        )
    }

    // Import Stock Dialog
    if (showImportDialog && selectedProductForAction != null) {
        val prod = selectedProductForAction!!
        StockActionDialog(
            title = "Nhập Kho",
            product = prod,
            isImport = true,
            onDismiss = { showImportDialog = false },
            onConfirm = { qty, remarks, price, op ->
                onImportStock(prod.sku, qty, remarks, price, op)
                showImportDialog = false
            }
        )
    }

    // Export Stock Dialog
    if (showExportDialog && selectedProductForAction != null) {
        val prod = selectedProductForAction!!
        StockActionDialog(
            title = "Xuất Kho",
            product = prod,
            isImport = false,
            onDismiss = { showExportDialog = false },
            onConfirm = { qty, remarks, price, op ->
                val succeed = onExportStock(prod.sku, qty, remarks, price, op)
                showExportDialog = false
            }
        )
    }
}

enum class ProductAction {
    IMPORT, EXPORT, EDIT, DELETE
}

@Composable
fun ProductItemCard(
    product: ProductEntity,
    onOptionClick: (ProductAction) -> Unit
) {
    var expandedMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Category & Status Badge & More options
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = product.category.ifBlank { "Mặc định" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Status Badge
                    val isOutOfStock = product.quantity == 0
                    val isLowStock = product.quantity <= product.minStock

                    val (bg, txt, label) = when {
                        isOutOfStock -> Triple(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError, "Hết hàng")
                        isLowStock -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer, "Sắp hết")
                        else -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, "Đủ hàng")
                    }

                    Box(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(bg)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = txt)
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    boxMenuMore(expanded = expandedMenu, onExpandedChange = { expandedMenu = it }) {
                        DropdownMenuItem(
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Nhập kho")
                            } },
                            onClick = { onOptionClick(ProductAction.IMPORT); expandedMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Xuất kho")
                            } },
                            onClick = { onOptionClick(ProductAction.EXPORT); expandedMenu = false }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Chỉnh sửa")
                            } },
                            onClick = { onOptionClick(ProductAction.EDIT); expandedMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Xóa sản phẩm", color = MaterialTheme.colorScheme.error)
                            } },
                            onClick = { onOptionClick(ProductAction.DELETE); expandedMenu = false }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Body: Product name & SKU code
            Text(
                text = product.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Mã SKU: ${product.sku}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Footer Grid: Qty, price, location
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Số lượng tồn", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    Text("${product.quantity} lon/bộ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Đơn giá", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    Text(formatVnd(product.price), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("Vị trí", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    Text(product.location.ifBlank { "Chưa đặt" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }

            if (product.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = product.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun boxMenuMore(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Thao tác")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            content = content
        )
    }
}

// Add / Edit Dialog
@Composable
fun AddEditProductDialog(
    product: ProductEntity? = null,
    onDismiss: () -> Unit,
    onConfirm: (ProductEntity) -> Unit
) {
    var name by remember { mutableStateOf(product?.name ?: "") }
    var sku by remember { mutableStateOf(product?.sku ?: "") }
    var category by remember { mutableStateOf(product?.category ?: "Đồ uống") }
    var quantityStr by remember { mutableStateOf(product?.quantity?.toString() ?: "0") }
    var priceStr by remember { mutableStateOf(product?.price?.toInt()?.toString() ?: "0") }
    var minStockStr by remember { mutableStateOf(product?.minStock?.toString() ?: "5") }
    var location by remember { mutableStateOf(product?.location ?: "") }
    var description by remember { mutableStateOf(product?.description ?: "") }

    var isNameError by remember { mutableStateOf(false) }
    var isSkuError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (product == null) "Thêm Sản Phẩm Mới" else "Chỉnh Sửa Sản Phẩm") },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; isNameError = it.isBlank() },
                        label = { Text("Tên sản phẩm *") },
                        isError = isNameError,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it; isSkuError = it.isBlank() },
                        label = { Text("Mã SKU / Barcode *") },
                        isError = isSkuError,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Nhóm ngành hàng") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = quantityStr,
                            onValueChange = { quantityStr = it.filter { c -> c.isDigit() } },
                            label = { Text("SL ban đầu") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minStockStr,
                            onValueChange = { minStockStr = it.filter { c -> c.isDigit() } },
                            label = { Text("Định mức") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Đơn giá (đ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Vị trí lưu kho (kệ, hàng)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Mô tả ghi chú") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank() || sku.isBlank()) {
                        isNameError = name.isBlank()
                        isSkuError = sku.isBlank()
                        return@Button
                    }
                    val formattedQty = quantityStr.toIntOrNull() ?: 0
                    val formattedPrice = priceStr.toDoubleOrNull() ?: 0.0
                    val formattedMinStock = minStockStr.toIntOrNull() ?: 5

                    val result = product?.copy(
                        name = name,
                        sku = sku,
                        category = category,
                        quantity = formattedQty,
                        price = formattedPrice,
                        minStock = formattedMinStock,
                        location = location,
                        description = description,
                        updatedAt = System.currentTimeMillis()
                    ) ?: ProductEntity(
                        name = name,
                        sku = sku,
                        category = category,
                        quantity = formattedQty,
                        price = formattedPrice,
                        minStock = formattedMinStock,
                        location = location,
                        description = description,
                        updatedAt = System.currentTimeMillis()
                    )
                    onConfirm(result)
                }
            ) {
                Text("Lưu Lại")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

// Action Dialog: Import / Export
@Composable
fun StockActionDialog(
    title: String,
    product: ProductEntity,
    isImport: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (qty: Int, remarks: String, price: Double, op: String) -> Unit
) {
    var quantityStr by remember { mutableStateOf("10") }
    var remarks by remember { mutableStateOf("") }
    var operator by remember { mutableStateOf("Chị Vy Thủ kho") }
    var priceStr by remember { mutableStateOf(product.price.toInt().toString()) }

    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title - ${product.name}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Mặt hàng: ${product.name} (Hiện có: ${product.quantity})",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = quantityStr,
                    onValueChange = {
                        val num = it.filter { c -> c.isDigit() }
                        quantityStr = num
                        if (!isImport) {
                            val v = num.toIntOrNull() ?: 0
                            isError = v > product.quantity
                        }
                    },
                    label = { Text("Số lượng giao dịch") },
                    isError = isError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    supportingText = {
                        if (isError) {
                            Text("Không thể xuất quá số lượng tồn kho!", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { priceStr = it.filter { c -> c.isDigit() } },
                    label = { Text("Giá trị giao dịch đơn vị (đ)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = operator,
                    onValueChange = { operator = it },
                    label = { Text("Người thực hiện") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Ghi chú / Đối tác") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val q = quantityStr.toIntOrNull() ?: 0
                    if (q <= 0 || isError) return@Button
                    val p = priceStr.toDoubleOrNull() ?: 0.0
                    onConfirm(q, remarks, p, operator)
                },
                enabled = !isError && quantityStr.isNotBlank()
            ) {
                Text("Xác Nhận")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

// Helper
private fun mutableStateFlowOf(value: Boolean): MutableState<Boolean> = mutableStateOf(value)

private fun formatVnd(value: Number): String {
    return String.format(java.util.Locale("vi", "VN"), "%,.0f đ", value.toDouble())
}
