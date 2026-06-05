package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.models.ProductEntity
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProductListScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SyncScreen
import com.example.ui.screens.TransactionHistoryScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodels.WarehouseViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainAppLayout()
            }
        }
    }
}

enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Tổng quan", Icons.Default.Home),
    PRODUCTS("Sản phẩm", Icons.Default.List),
    SCANNER("Quét mã", Icons.Default.Search),
    HISTORY("Giao dịch", Icons.Default.Refresh),
    SYNC("Đồng bộ", Icons.Default.Settings)
}

@Composable
fun MainAppLayout() {
    val viewModel: WarehouseViewModel = viewModel()

    var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var preSelectedProduct by remember { mutableStateOf<ProductEntity?>(null) }

    // UI State Observational collectors
    val products by viewModel.filteredProducts.collectAsState()
    val allProductsRaw by viewModel.products.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val filterLowStock by viewModel.filterLowStock.collectAsState()

    val mongoPassword by viewModel.mongoPassword.collectAsState()
    val isMongoConnected by viewModel.isMongoConnected.collectAsState()
    val syncState by viewModel.syncState.collectAsState()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                AppTab.values().forEach { tab ->
                    val isSelected = currentTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { currentTab = tab },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.DASHBOARD -> DashboardScreen(
                    products = allProductsRaw,
                    onNavigateToProducts = { currentTab = AppTab.PRODUCTS },
                    onRestockClick = { prod ->
                        preSelectedProduct = prod
                        currentTab = AppTab.PRODUCTS
                    }
                )
                AppTab.PRODUCTS -> ProductListScreen(
                    products = products,
                    categories = categories,
                    selectedCategory = selectedCategory,
                    searchQuery = searchQuery,
                    filterLowStock = filterLowStock,
                    onSearchChange = viewModel::updateSearchQuery,
                    onCategorySelect = viewModel::selectCategory,
                    onToggleLowStock = viewModel::toggleLowStockFilter,
                    onSaveProduct = viewModel::saveProduct,
                    onDeleteProduct = viewModel::deleteProduct,
                    onImportStock = viewModel::importStock,
                    onExportStock = viewModel::exportStock,
                    preSelectedProduct = preSelectedProduct,
                    onClearPreSelected = { preSelectedProduct = null }
                )
                AppTab.SCANNER -> ScannerScreen(
                    products = allProductsRaw,
                    onSelectProduct = { prod ->
                        preSelectedProduct = prod
                        currentTab = AppTab.PRODUCTS
                    }
                )
                AppTab.HISTORY -> TransactionHistoryScreen(
                    transactions = transactions
                )
                AppTab.SYNC -> SyncScreen(
                    localProductCount = allProductsRaw.size,
                    localTxCount = transactions.size,
                    mongoPassword = mongoPassword,
                    isMongoConnected = isMongoConnected,
                    syncState = syncState,
                    onPasswordChange = viewModel::updateMongoPassword,
                    onTestClick = viewModel::testConnection,
                    onSyncClick = viewModel::syncNow,
                    onClearState = viewModel::clearState
                )
            }
        }
    }
}
