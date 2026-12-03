package com.switchbox.app

import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF07152F)
private val Panel = Color(0xFF10264A)
private val Cyan = Color(0xFF55D8ED)
private const val PREFS = "switchbox_library"
private const val GAMES = "game_uris"
private val SUPPORTED_GAME_EXTENSIONS = setOf("xci", "nsp", "nca", "nro")

data class GameItem(val uri: Uri, val name: String)

/** Launch a selected SAF content URI using the same ACTION_VIEW contract as Eden. */
private fun launchGameInEden(context: Context, uri: Uri) {
    // Eden's Android manifest handles ACTION_VIEW for content:// URIs.
    // Do not force a generic MIME type: it can prevent the intent filter matching.
    val intent = Intent(Intent.ACTION_VIEW).apply {
        data = uri
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = android.content.ClipData.newUri(
            context.contentResolver, "SwitchBox game file", uri
        )
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(
            context,
            "Eden SX2A is not installed or cannot open this file. Install Eden SX2A first.",
            Toast.LENGTH_LONG
        ).show()
    } catch (_: SecurityException) {
        Toast.makeText(
            context,
            "SwitchBox could not grant Eden access to this file. Remove it and add it again.",
            Toast.LENGTH_LONG
        ).show()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SwitchBoxApp() }
    }
}

private fun displayName(context: Context, uri: Uri): String {
    var name = uri.lastPathSegment ?: "Game file"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) name = it.getString(0) ?: name
    }
    return name
}

@Composable
fun SwitchBoxApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val games = remember { mutableStateListOf<GameItem>() }
    val covers = remember { mutableStateMapOf<String, Uri>() }
    var pendingCoverFor by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(GAMES, emptySet()).orEmpty()
        saved.forEach { raw ->
            runCatching {
                val uri = Uri.parse(raw)
                games.add(GameItem(uri, displayName(context, uri)))
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .filterKeys { it.startsWith("cover_") }
            .forEach { (key, value) -> runCatching { covers[key.removePrefix("cover_")] = Uri.parse(value as String) } }
    }

    val gamePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && games.none { it.uri == uri }) {
            val fileName = displayName(context, uri)
            val extension = fileName.substringAfterLast('.', "").lowercase()
            if (extension !in SUPPORTED_GAME_EXTENSIONS) {
                Toast.makeText(
                    context,
                    "Unsupported file. Choose XCI, NSP, NCA, or NRO.",
                    Toast.LENGTH_LONG
                ).show()
                return@rememberLauncherForActivityResult
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            games.add(GameItem(uri, displayName(context, uri)))
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(GAMES, games.map { it.uri.toString() }.toSet()).apply()
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val gameUri = pendingCoverFor
        if (uri != null && gameUri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            covers[gameUri.toString()] = uri
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("cover_${gameUri}", uri.toString()).apply()
        }
        pendingCoverFor = null
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyan, background = Navy, surface = Panel,
            onBackground = Color(0xFFF0F5FF), onSurface = Color(0xFFF0F5FF)
        )
    ) {
        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    NavigationBarItem(
                        selected = selectedTab == 0, onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Gamepad, contentDescription = "Library") },
                        label = { Text("Library") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1, onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF102B55), Navy)))
                    .padding(padding).padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.switchbox_joycons),
                        contentDescription = "SwitchBox controller artwork",
                        modifier = Modifier.size(76.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("SWITCHBOX", color = Cyan, fontSize = 18.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("ANDROID GAME LIBRARY", color = Color(0xFFB4C4DF),
                            fontSize = 10.sp, letterSpacing = 1.5.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (selectedTab == 0) {
                    Text("Your game space.", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("Keep your game files together.", color = Color(0xFFB4C4DF))
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { gamePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add game file", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("GAME LIBRARY", color = Cyan, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Spacer(Modifier.weight(1f))
                        Text("${games.size} items", color = Color(0xFF8298BA), fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (games.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Panel),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth().padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Gamepad, contentDescription = null,
                                    tint = Cyan, modifier = Modifier.size(34.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("Your library is empty", fontWeight = FontWeight.SemiBold)
                                Text("Tap Add game file to choose a file from your phone.",
                                    color = Color(0xFFB4C4DF), fontSize = 13.sp)
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(games, key = { it.uri.toString() }) { game ->
                                val coverUri = covers[game.uri.toString()]
                                val coverBitmap = remember(coverUri) {
                                    coverUri?.let { imageUri ->
                                        runCatching {
                                            context.contentResolver.openInputStream(imageUri)?.use {
                                                BitmapFactory.decodeStream(it)?.asImageBitmap()
                                            }
                                        }.getOrNull()
                                    }
                                }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Panel),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        launchGameInEden(context, game.uri)
                                    }
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        if (coverBitmap != null) {
                                            Image(bitmap = coverBitmap, contentDescription = "Cover for ${game.name}",
                                                modifier = Modifier.size(width = 58.dp, height = 76.dp))
                                        } else {
                                            Box(Modifier.size(width = 58.dp, height = 76.dp)
                                                .background(Color(0xFF1B3A68), RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Gamepad, contentDescription = null,
                                                    tint = Cyan, modifier = Modifier.size(30.dp))
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(game.name, fontWeight = FontWeight.Medium, maxLines = 2)
                                            Text("Tap to launch with Eden",
                                                color = Color(0xFF9CB2D2), fontSize = 11.sp)
                                            TextButton(onClick = {
                                                pendingCoverFor = game.uri
                                                coverPicker.launch(arrayOf("image/*"))
                                            }, contentPadding = PaddingValues(0.dp)) {
                                                Text("Choose cover")
                                            }
                                        }
                                        IconButton(onClick = {
                                            games.remove(game)
                                            covers.remove(game.uri.toString())
                                            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                                .edit().putStringSet(GAMES, games.map { it.uri.toString() }.toSet())
                                                .remove("cover_${game.uri}").apply()
                                            runCatching {
                                                context.contentResolver.releasePersistableUriPermission(
                                                    game.uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                )
                                            }
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove",
                                                tint = Color(0xFFFF8A8A))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Tap a game to open it in Eden SX2A. Eden must be installed separately.",
                        color = Color(0xFF8298BA), fontSize = 11.sp)
                } else {
                    Text("Settings", fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(20.dp))
                    Text("Language", color = Cyan, fontWeight = FontWeight.Bold)
                    Text("English / العربية", color = Color(0xFFB4C4DF))
                    Spacer(Modifier.height(20.dp))
                    Text("About SwitchBox", color = Cyan, fontWeight = FontWeight.Bold)
                    Text("An independent Android game library with an Eden SX2A launch bridge. The emulator engine is provided by the separately installed Eden app.",
                        color = Color(0xFFB4C4DF))
                    Spacer(Modifier.height(16.dp))
                    Text("Version 0.3.0 · Eden launch bridge preview",
                        color = Color(0xFF8298BA), fontSize = 12.sp)
                }
            }
        }
    }
}
