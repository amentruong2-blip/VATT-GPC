

package com.vatt.gpc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            VATTGPCApp()
        }
    }
}

@Composable
fun VATTGPCApp() {
    val backgroundColor = Color(0xFF101522)
    val cardColor = Color(0xFF202A3B)
    val accentColor = Color(0xFF35C9A5)

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(35.dp))

            Text(
                text = "VATT-GPC",
                color = accentColor,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "AI VIDEO AUTO STUDIO",
                color = Color.LightGray,
                fontSize = 13.sp
            )

            Spacer(modifier = Modifier.height(35.dp))

            Text(
                text = "Xin chào!",
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Sáng tạo video bằng AI",
                color = Color.LightGray,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(30.dp))

            HomeCard(
                title = "🎬  Tạo video tự động",
                description = "Biến nội dung thành video"
            )

            HomeCard(
                title = "🧠  AI Studio",
                description = "Phân tích và xử lý video thông minh"
            )

            HomeCard(
                title = "🎨  Template Studio",
                description = "Phân tích và tạo phong cách video"
            )

            HomeCard(
                title = "📁  Dự án của tôi",
                description = "Quản lý video và dự án"
            )

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "VATT-GPC • Version 1.0.0",
                color = Color.Gray,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun HomeCard(title: String, description: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF202A3B)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = description,
                color = Color.LightGray,
                fontSize = 13.sp
            )
        }
    }
}
