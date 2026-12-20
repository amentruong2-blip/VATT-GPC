package com.vatt.gpc

import android.net.Uri
import android.os.Bundle
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.viewinterop.AndroidView

private val BackgroundColor = Color(0xFF101522)
private val CardColor = Color(0xFF202A3B)
private val AccentColor = Color(0xFF35C9A5)
private val MainTextColor = Color.White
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
                    onOpen = { currentScreen = it }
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
        "🎬",
        "Tạo video tự động",
        "Trung tâm tự động dựng video"
    ) {
        onOpen(AppScreen.AUTO_VIDEO)
    }

    HomeCard(
        "🧠",
        "AI Studio",
        "Trung tâm điều phối các bộ não AI"
    ) {
        onOpen(AppScreen.AI_STUDIO)
    }

    HomeCard(
        "🎨",
        "Template Studio",
        "Quản lý và lựa chọn mẫu video"
    ) {
        onOpen(AppScreen.TEMPLATE_STUDIO)
    }

    HomeCard(
        "📁",
        "Dự án của tôi",
        "Quản lý các dự án video"
    ) {
        onOpen(AppScreen.MY_PROJECTS)
    }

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
            Text(icon, fontSize = 30.sp)

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = MainTextColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    description,
                    color = SubTextColor,
                    fontSize = 12.sp
                )
            }

            Text(
                "›",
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
    var selectedVideo by remember {
        mutableStateOf<Uri?>(null)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedVideo = uri
        }
    }

    val title = when (screen) {
        AppScreen.AUTO_VIDEO -> "🎬 Tạo video tự động"
        AppScreen.AI_STUDIO -> "🧠 AI Studio"
        AppScreen.TEMPLATE_STUDIO -> "🎨 Template Studio"
        AppScreen.MY_PROJECTS -> "📁 Dự án của tôi"
        else -> "VATT-GPC"
    }

    val description = when (screen) {
        AppScreen.AUTO_VIDEO ->
            "Chọn video nguồn để bắt đầu quy trình biên tập."

        AppScreen.AI_STUDIO ->
            "Trung tâm quản lý và kết nối 8 bộ não AI."

        AppScreen.TEMPLATE_STUDIO ->
            "Quản lý thư viện template video."

        AppScreen.MY_PROJECTS ->
            "Quản lý các dự án video của Ngài."

        else -> ""
    }

    TextButton(onClick = onBack) {
        Text("← Quay lại", color = AccentColor)
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        title,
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
                description,
                color = MainTextColor,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (screen == AppScreen.AUTO_VIDEO) {

                Button(
                    onClick = {
                        videoPicker.launch("video/*")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentColor
                    )
                ) {
                    Text(
                        "📂 Chọn video từ điện thoại",
                        color = BackgroundColor
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (selectedVideo != null) {

                    Text(
                        "✓ Đã chọn video thành công",
                        color = AccentColor,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        "XEM TRƯỚC VIDEO",
                        color = MainTextColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        factory = { context ->
                            VideoView(context).apply {
                                setVideoURI(selectedVideo)
                                setOnPreparedListener { player ->
                                    player.isLooping = true
                                    start()
                                }
                                tag = selectedVideo.toString()
                            }
                        },
                        update = { videoView ->
                            val newUri = selectedVideo

                            if (newUri != null &&
                                videoView.tag != newUri.toString()
                            ) {
                                videoView.stopPlayback()
                                videoView.setVideoURI(newUri)

                                videoView.setOnPreparedListener { player ->
                                    player.isLooping = true
                                    videoView.start()
                                }

                                videoView.tag = newUri.toString()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        "Video đã sẵn sàng cho bước phân tích và tự động dựng.",
                        color = SubTextColor,
                        fontSize = 13.sp
                    )

                } else {
                    Text(
                        "Chưa có video được chọn.",
                        color = SubTextColor,
                        fontSize = 13.sp
                    )
                }

            } else {
                Text(
                    "Trạng thái: Đang phát triển",
                    color = AccentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    "Chức năng sẽ được triển khai trong các bước tiếp theo.",
                    color = SubTextColor,
                    fontSize = 13.sp
                )
            }
        }
    }
}
