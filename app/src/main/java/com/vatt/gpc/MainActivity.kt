package com.vatt.gpc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BackgroundColor = Color(0xFF101522)
private val CardColor = Color(0xFF202A3B)
private val AccentColor = Color(0xFF35C9A5)
private val MainTextColor = Color(0xFFFFFFFF)
private val SubTextColor = Color(0xFFB8C2D1)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                VattGpcApp()
            }
        }
    }
}

private enum class AppScreen {
    HOME,
    AUTO_VIDEO,
    AI_STUDIO,
    TEMPLATE_STUDIO,
    MY_PROJECTS
}

@Composable
private fun VattGpcApp() {
    var currentScreen by remember {
        mutableStateOf(AppScreen.HOME)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BackgroundColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = "VATT-GPC",
                color = AccentColor,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "AI VIDEO AUTO STUDIO",
                color = SubTextColor,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (currentScreen == AppScreen.HOME) {
                HomeScreen(
                    onOpen = { screen ->
                        currentScreen = screen
                    }
                )
            } else {
                DetailScreen(
                    screen = currentScreen,
                    onBack = {
                        currentScreen = AppScreen.HOME
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    onOpen: (AppScreen) -> Unit
) {
    Text(
        text = "Xin chào!",
        color = MainTextColor,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold
    )

    Text(
        text = "Chào mừng đến với VATT-GPC",
        color = SubTextColor,
        fontSize = 14.sp
    )

    Spacer(modifier = Modifier.height(24.dp))

    HomeCard(
        icon = "🎬",
        title = "Tạo video tự động",
        description = "Trung tâm tự động dựng video",
        onClick = { onOpen(AppScreen.AUTO_VIDEO) }
    )

    HomeCard(
        icon = "🧠",
        title = "AI Studio",
        description = "Trung tâm điều phối các bộ não AI",
        onClick = { onOpen(AppScreen.AI_STUDIO) }
    )

    HomeCard(
        icon = "🎨",
        title = "Template Studio",
        description = "Quản lý và lựa chọn mẫu video",
        onClick = { onOpen(AppScreen.TEMPLATE_STUDIO) }
    )

    HomeCard(
        icon = "📁",
        title = "Dự án của tôi",
        description = "Quản lý các dự án video",
        onClick = { onOpen(AppScreen.MY_PROJECTS) }
    )

    Spacer(modifier = Modifier.height(20.dp))

    Text(
        text = "VATT-GPC • Version 1.0.0",
        color = SubTextColor,
        fontSize = 11.sp
    )
}

@Composable
private fun HomeCard(
    icon: String,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = icon,
                fontSize = 30.sp
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    color = MainTextColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = description,
                    color = SubTextColor,
                    fontSize = 12.sp
                )
            }

            Text(
                text = "›",
                color = AccentColor,
                fontSize = 30.sp
            )
        }
    }
}

@Composable
private fun DetailScreen(
    screen: AppScreen,
    onBack: () -> Unit
) {
    val title = when (screen) {
        AppScreen.AUTO_VIDEO -> "🎬 Tạo video tự động"
        AppScreen.AI_STUDIO -> "🧠 AI Studio"
        AppScreen.TEMPLATE_STUDIO -> "🎨 Template Studio"
        AppScreen.MY_PROJECTS -> "📁 Dự án của tôi"
        else -> "VATT-GPC"
    }

    val description = when (screen) {
        AppScreen.AUTO_VIDEO ->
            "Khu vực xây dựng quy trình tự động phân tích, dựng và xuất video."

        AppScreen.AI_STUDIO ->
            "Trung tâm quản lý và kết nối 8 bộ não AI của VATT-GPC."

        AppScreen.TEMPLATE_STUDIO ->
            "Khu vực quản lý thư viện template và cấu hình dựng video."

        AppScreen.MY_PROJECTS ->
            "Nơi quản lý các dự án video của Ngài."

        else -> ""
    }

    TextButton(onClick = onBack) {
        Text(
            text = "← Quay lại",
            color = AccentColor,
            fontSize = 15.sp
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        text = title,
        color = MainTextColor,
        fontSize = 23.sp,
        fontWeight = FontWeight.Bold
    )

    Spacer(modifier = Modifier.height(16.dp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Text(
                text = description,
                color = MainTextColor,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Trạng thái: Đang phát triển",
                color = AccentColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Chức năng của khu vực này sẽ được triển khai ở các bước tiếp theo.",
                color = SubTextColor,
                fontSize = 13.sp
            )
        }
    }
}
