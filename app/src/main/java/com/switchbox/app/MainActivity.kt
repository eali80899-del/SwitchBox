package com.switchbox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF07152F)
private val Panel = Color(0xFF10264A)
private val Cyan = Color(0xFF55D8ED)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SwitchBoxApp() }
    }
}

@Composable
fun SwitchBoxApp() {
    var selectedTab by remember { mutableStateOf(0) }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyan,
            background = Navy,
            surface = Panel,
            onBackground = Color(0xFFF0F5FF),
            onSurface = Color(0xFFF0F5FF)
        )
    ) {
        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Gamepad, contentDescription = "Library") },
                        label = { Text("Library") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF102B55), Navy)))
                    .padding(padding)
                    .padding(22.dp)
            ) {
                Text("SWITCHBOX", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.height(26.dp))
                if (selectedTab == 0) {
                    Text("Your game space.", fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    Text("A new way to organize your supported games.", color = Color(0xFFB4C4DF))
                    Spacer(Modifier.height(28.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Panel),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(22.dp)) {
                            Text("GAME LIBRARY", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("Nothing here yet", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            Text("Game importing and emulator support are planned for future versions.", color = Color(0xFFB4C4DF))
                            Spacer(Modifier.height(18.dp))
                            OutlinedButton(onClick = { }, enabled = false) { Text("Add game — coming soon") }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Version 0.1.0 · Early development", color = Color(0xFF8298BA), fontSize = 12.sp)
                } else {
                    Text("Settings", fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(20.dp))
                    Text("Language", color = Cyan, fontWeight = FontWeight.Bold)
                    Text("English / العربية — language selection will be added soon.", color = Color(0xFFB4C4DF))
                    Spacer(Modifier.height(20.dp))
                    Text("About SwitchBox", color = Cyan, fontWeight = FontWeight.Bold)
                    Text("An independent Android emulator research project. No emulator core is integrated yet.", color = Color(0xFFB4C4DF))
                }
            }
        }
    }
}
