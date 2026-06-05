package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodels.SyncUiState

@Composable
fun SyncScreen(
    localProductCount: Int,
    localTxCount: Int,
    mongoPassword: String,
    isMongoConnected: Boolean,
    syncState: SyncUiState,
    onPasswordChange: (String) -> Unit,
    onTestClick: () -> Unit,
    onSyncClick: () -> Unit,
    onClearState: () -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("sync_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome and explanation
        item {
            Column {
                Text(
                    text = "Đồng Bộ Cloud MongoDB",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Lưu trữ dữ liệu đồng bộ nhóm KhoSmart liên kết Cluster Atlas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
        }

        // Configuration Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cấu Hình MongoDB Atlas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val displayUri = remember(mongoPassword) {
                        if (mongoPassword.startsWith("mongodb+srv://") || mongoPassword.startsWith("mongodb://")) {
                            try {
                                val passStart = mongoPassword.indexOf("://") + 3
                                val credentialEnd = mongoPassword.indexOf("@", passStart)
                                if (credentialEnd > passStart) {
                                    val credentials = mongoPassword.substring(passStart, credentialEnd)
                                    if (credentials.contains(":")) {
                                        val parts = credentials.split(":", limit = 2)
                                        val user = parts[0]
                                        val maskedPass = "******"
                                        mongoPassword.substring(0, passStart) + "$user:$maskedPass" + mongoPassword.substring(credentialEnd)
                                    } else {
                                        mongoPassword
                                    }
                                } else {
                                    mongoPassword
                                }
                            } catch (e: Exception) {
                                "mongodb+srv://[Được bảo mật]..."
                            }
                        } else {
                            val maskedPass = if (mongoPassword.isBlank()) "<db_password>" else "******"
                            "mongodb+srv://lehoangtumaster:$maskedPass@khosmart.qrqpjte.mongodb.net/?appName=khosmart"
                        }
                    }

                    Text(
                        text = "URI: $displayUri",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // Password Input
                    OutlinedTextField(
                        value = mongoPassword,
                        onValueChange = onPasswordChange,
                        label = { Text("Địa chỉ URI kết nối (hoặc Mật khẩu)") },
                        placeholder = { Text("Dán URI mongodb+srv://... hoặc nhập mật khẩu") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(Icons.Default.Lock, contentDescription = "Xem mật khẩu")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mongo_password_input")
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons: Test Connection & Connect
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kiểm tra kết nối", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Sync Status Diagram Indicator
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Trạng Thái Đồng Bộ Cơ Sở",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Start)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Local Box
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Local DB", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("$localProductCount SP • $localTxCount GD", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }

                        // Status Arrow Line
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val cloudColor = if (isMongoConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = cloudColor,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isMongoConnected) "CONNECTED" else "DISCONNECTED",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = cloudColor
                            )
                        }

                        // Remote Box
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isMongoConnected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = if (isMongoConnected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("MongoDB", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(if (isMongoConnected) "Đang hoạt động" else "Ngoại tuyến", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Sync action button
                    Button(
                        onClick = onSyncClick,
                        enabled = isMongoConnected && syncState !is SyncUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sync_action_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đồng Bộ 2 Chiều Ngay", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Reactive sync feedback states
        item {
            AnimatedVisibility(
                visible = syncState !is SyncUiState.Idle,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = when (syncState) {
                        is SyncUiState.Loading -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f))
                        is SyncUiState.Success -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                        is SyncUiState.Error -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
                        else -> CardDefaults.cardColors()
                    }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val indicatorIcon = when (syncState) {
                                    is SyncUiState.Loading -> Icons.Default.Info
                                    is SyncUiState.Success -> Icons.Default.CheckCircle
                                    is SyncUiState.Error -> Icons.Default.Warning
                                    else -> Icons.Default.Info
                                }
                                val iconColor = when (syncState) {
                                    is SyncUiState.Loading -> MaterialTheme.colorScheme.primary
                                    is SyncUiState.Success -> MaterialTheme.colorScheme.primary
                                    is SyncUiState.Error -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Icon(
                                    imageVector = indicatorIcon,
                                    contentDescription = null,
                                    tint = iconColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when (syncState) {
                                        is SyncUiState.Loading -> "Tiến Trình Chạy..."
                                        is SyncUiState.Success -> "Thành Công"
                                        is SyncUiState.Error -> "Gặp Sự Cố"
                                        else -> ""
                                    },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            IconButton(
                                onClick = onClearState,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Tắt", modifier = Modifier.size(16.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val messageText = when (syncState) {
                            is SyncUiState.Loading -> syncState.message
                            is SyncUiState.Success -> syncState.message
                            is SyncUiState.Error -> syncState.error
                            else -> ""
                        }

                        Text(
                            text = messageText,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp
                        )

                        if (syncState is SyncUiState.Loading) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // REQUIRED SECURITY WARNING
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Cảnh báo bảo mật",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cảnh Báo Bảo Mật",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Security Warning: I have included your API keys in the generated APK file for this prototype. Please be aware that Android APKs can be easily decompiled, and these keys can be extracted by anyone who has access to the file. Do not share this APK file publicly or with unauthorized individuals to prevent potential misuse.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Start,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
