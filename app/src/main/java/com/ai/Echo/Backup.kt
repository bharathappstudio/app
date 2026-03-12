package com.ai.Echo

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.graphics.Color as SysColor
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.*

// --- MODERN M3 REFINED PALETTE ---
val ScreenBg = Color(0xFFFFF8E1)
val CardPeach = Color(0x80FFECB3)
val AccentBrown = Color(0xFF8D5B41)
val TextDark = Color(0xCC2D2724)
val TextSub = Color(0xFF756B67)

class DataBackupScreen : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // EDGE TO EDGE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        // Ensure navigation bar contrast is disabled to show background
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme {
                DataBackupUI()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DataBackupUI() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }
    val uid = user?.uid

    // State for Dialogs
    var showHistory by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    val logs = remember { mutableStateListOf<String>() }

    // Load History Logs
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("backup_prefs", Context.MODE_PRIVATE)
        val savedLogs = prefs.getStringSet("logs", emptySet()) ?: emptySet()
        logs.clear()
        logs.addAll(savedLogs.toList().sortedByDescending { it })
    }

    fun addLog(msg: String) {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val entry = "$date: $msg"
        logs.add(0, entry)
        val prefs = context.getSharedPreferences("backup_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("logs", logs.toSet()).apply()
    }

    // --- CLOUD SYNC LOGIC ---

    fun backupToCloud() {
        if (uid == null) {
            Toast.makeText(context, "Sign in first", Toast.LENGTH_SHORT).show()
            return
        }
        isSyncing = true
        scope.launch {
            // Show indicator for 10 seconds as requested
            val startTime = System.currentTimeMillis()
            
            fetchChats(uid) { chats ->
                if (chats.isEmpty()) {
                    isSyncing = false
                    Toast.makeText(context, "No data to backup", Toast.LENGTH_SHORT).show()
                    return@fetchChats
                }
                FirebaseDatabase.getInstance().reference.child("users").child(uid).child("cloud_backup")
                    .setValue(chats)
                    .addOnCompleteListener { task ->
                        scope.launch {
                            val elapsed = System.currentTimeMillis() - startTime
                            val remaining = 10000L - elapsed
                            if (remaining > 0) delay(remaining)
                            
                            isSyncing = false
                            if (task.isSuccessful) {
                                addLog("Cloud Backup Success")
                                Toast.makeText(context, "Synced to Google Cloud", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Sync Failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
            }
        }
    }

    fun restoreFromCloud() {
        if (uid == null) return
        isSyncing = true
        scope.launch {
            val startTime = System.currentTimeMillis()
            
            FirebaseDatabase.getInstance().reference.child("users").child(uid).child("cloud_backup")
                .get()
                .addOnCompleteListener { task ->
                    scope.launch {
                        val elapsed = System.currentTimeMillis() - startTime
                        val remaining = 10000L - elapsed
                        if (remaining > 0) delay(remaining)

                        if (task.isSuccessful) {
                            val list = task.result.children.mapNotNull { it.getValue(ChatMessage::class.java) }
                            if (list.isNotEmpty()) {
                                FirebaseDatabase.getInstance().reference.child("users").child(uid).child("chats")
                                    .setValue(list)
                                    .addOnSuccessListener {
                                        addLog("Restore from Cloud Success")
                                        Toast.makeText(context, "Data restored from cloud", Toast.LENGTH_SHORT).show()
                                    }
                            } else {
                                Toast.makeText(context, "No cloud backup found", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "Restore Failed", Toast.LENGTH_SHORT).show()
                        }
                        isSyncing = false
                    }
                }
        }
    }

    // --- GOOGLE SIGN IN LAUNCHER ---

    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                val credential = GoogleAuthProvider.getCredential(account.idToken, null)
                FirebaseAuth.getInstance().signInWithCredential(credential)
                    .addOnCompleteListener { authTask ->
                        if (authTask.isSuccessful) {
                            user = FirebaseAuth.getInstance().currentUser
                            addLog("Signed in as ${user?.email}")
                            Toast.makeText(context, "Connected to ${user?.email}", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Auth Failed", Toast.LENGTH_SHORT).show()
                        }
                    }
            } catch (e: Exception) {
                Toast.makeText(context, "Google Sign-In Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // --- ACTIVITY LAUNCHERS ---

    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let {
            if (uid == null) return@let
            isSyncing = true
            scope.launch {
                val startTime = System.currentTimeMillis()
                fetchChats(uid) { chats ->
                    try {
                        val json = chatsToJson(chats)
                        context.contentResolver.openOutputStream(it)?.use { out ->
                            out.write(json.toByteArray())
                        }
                        scope.launch {
                            val elapsed = System.currentTimeMillis() - startTime
                            val remaining = 10000L - elapsed
                            if (remaining > 0) delay(remaining)
                            isSyncing = false
                            addLog("Local Backup Created")
                            Toast.makeText(context, "Backup Saved Successfully", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        isSyncing = false
                        Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            if (uid == null) return@let
            isSyncing = true
            scope.launch {
                val startTime = System.currentTimeMillis()
                fetchChats(uid) { chats ->
                    try {
                        val csv = chatsToCsv(chats)
                        context.contentResolver.openOutputStream(it)?.use { out ->
                            out.write(csv.toByteArray())
                        }
                        scope.launch {
                            val elapsed = System.currentTimeMillis() - startTime
                            val remaining = 10000L - elapsed
                            if (remaining > 0) delay(remaining)
                            isSyncing = false
                            addLog("Exported to CSV")
                            Toast.makeText(context, "CSV Exported Successfully", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        isSyncing = false
                        Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            if (uid == null) return@let
            isSyncing = true
            scope.launch {
                val startTime = System.currentTimeMillis()
                try {
                    val inputStream = context.contentResolver.openInputStream(it)
                    val reader = BufferedReader(InputStreamReader(inputStream))
                    val json = reader.readText()
                    val chats = jsonToChats(json)
                    val dbRef = FirebaseDatabase.getInstance().reference.child("users").child(uid).child("chats")
                    
                    chats.forEach { chat ->
                        dbRef.child(chat.id).setValue(chat)
                    }
                    
                    val elapsed = System.currentTimeMillis() - startTime
                    val remaining = 10000L - elapsed
                    if (remaining > 0) delay(remaining)
                    
                    isSyncing = false
                    addLog("Data Restored from File")
                    Toast.makeText(context, "Restore Completed", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    isSyncing = false
                    Toast.makeText(context, "Restore Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // --- DIALOGS ---

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("Backup History", fontWeight = FontWeight.Bold) },
            text = {
                Box(Modifier.heightIn(max = 400.dp)) {
                    if (logs.isEmpty()) {
                        Text("No backup history available.")
                    } else {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            logs.forEach { log ->
                                Text(log, fontSize = 14.sp, color = TextDark, modifier = Modifier.padding(vertical = 8.dp))
                                HorizontalDivider(color = TextDark.copy(alpha = 0.1f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text("Close", color = AccentBrown) }
            },
            containerColor = ScreenBg
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear All Data?") },
            text = { Text("This will permanently delete all your chat history from the cloud. This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    if (uid != null) {
                        isSyncing = true
                        FirebaseDatabase.getInstance().reference.child("users").child(uid).child("chats").removeValue()
                            .addOnSuccessListener {
                                scope.launch {
                                    delay(2000)
                                    isSyncing = false
                                    addLog("All Data Cleared")
                                    Toast.makeText(context, "All data deleted", Toast.LENGTH_SHORT).show()
                                    showClearConfirm = false
                                }
                            }
                    }
                }) {
                    Text("Delete", color = Color.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            },
            containerColor = ScreenBg
        )
    }

    // --- MAIN UI ---

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // --- HEADER ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = TextDark,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { (context as? ComponentActivity)?.finish() }
                )

                Spacer(Modifier.width(16.dp))

                Text(
                    text = "Data & Backup",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextDark
                )
            }

            // --- SECTION: CLOUD ---
            SectionHeader("Cloud Backup")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (user == null) {
                    ModernBackupRow(
                        iconId = R.drawable.google,
                        title = "Select Google Account",
                        subtitle = "Sign in to enable cloud backup",
                        isTop = true,
                        isBottom = true,
                        onClick = {
                            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestEmail()
                                .requestIdToken("29905288838-r78elj83hglalullips44dsuq9p8ton8.apps.googleusercontent.com")
                                .build()
                            val client = GoogleSignIn.getClient(context, gso)
                            authLauncher.launch(client.signInIntent)
                        }
                    )
                } else {
                    ModernBackupRow(
                        iconId = R.drawable.drive,
                        title = "Cloud Update",
                        subtitle = "${user?.email}",
                        isTop = true,
                        onClick = { backupToCloud() }
                    )
                    ModernBackupRow(
                        iconId = R.drawable.cloud,
                        title = "Restore from Cloud",
                        subtitle = "Restore Data",
                        isBottom = true,
                        onClick = { restoreFromCloud() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // --- SECTION: MANAGEMENT ---
            SectionHeader("Management")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ModernBackupRow(
                    iconId = R.drawable.coupon_2,
                    title = "Create Local Backup",
                    subtitle = "Save snapshots to your device storage",
                    isTop = true,
                    onClick = {
                        if (uid != null) createBackupLauncher.launch("Echo_Local_Backup_${System.currentTimeMillis()}.json")
                        else Toast.makeText(context, "Sign in first", Toast.LENGTH_SHORT).show()
                    }
                )
                ModernBackupRow(
                    iconId = R.drawable.restore,
                    title = "Restore Data",
                    subtitle = "Recover from a local file",
                    onClick = {
                        if (uid != null) restoreLauncher.launch("*/*")
                        else Toast.makeText(context, "Sign in first", Toast.LENGTH_SHORT).show()
                    }
                )
                ModernBackupRow(
                    iconId = R.drawable.folder,
                    title = "Export to CSV",
                    subtitle = "View your data in Excel or Sheets",
                    isLocked = false,
                    onClick = {
                        if (uid != null) exportCsvLauncher.launch("Echo_Data_Export_${System.currentTimeMillis()}.csv")
                        else Toast.makeText(context, "Sign in first", Toast.LENGTH_SHORT).show()
                    }
                )

                ModernBackupRow(
                    iconId = R.drawable.cloud,
                    title = "Backup History",
                    subtitle = "View recent logs",
                    isBottom = true,
                    onClick = { showHistory = true }
                )
            }

            Spacer(modifier = Modifier.height(100.dp))
        }

        if (isSyncing) {
            val colors = listOf(Color(0xFFFFC107), Color(0xFFF44336), Color(0xFF4CAF50))
            var idx by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { while(true) { delay(800); idx = (idx + 1) % colors.size } }
            val animColor by animateColorAsState(colors[idx], tween(600), label = "loadingColor")

            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(0.15f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(100.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(8.dp)
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(40.dp).graphicsLayer(alpha = 0.99f).drawWithContent {
                            drawContent()
                            drawCircle(animColor, 3.dp.toPx())
                        },
                        color = animColor
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = AccentBrown,
        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
    )
}

@Composable
fun ModernBackupRow(
    iconId: Int,
    title: String,
    subtitle: String,
    isTop: Boolean = false,
    isBottom: Boolean = false,
    isLocked: Boolean = false,
    isDanger: Boolean = false,
    onClick: () -> Unit = {}
) {
    val shape = when {
        isTop && isBottom -> RoundedCornerShape(24.dp)
        isTop -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        isBottom -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
        else -> RoundedCornerShape(4.dp)
    }

    val contentColor = if (isDanger) Color(0xFFDC2626) else TextDark

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardPeach,
        shape = shape,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDanger) Color.White.copy(alpha = 0.5f) else Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = iconId),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    if (isLocked) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(id = R.drawable.wavy_check),
                            contentDescription = null,
                            tint = AccentBrown,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = TextSub,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

// --- HELPER FUNCTIONS ---

fun fetchChats(uid: String, onResult: (List<ChatMessage>) -> Unit) {
    FirebaseDatabase.getInstance().reference.child("users").child(uid).child("chats")
        .get().addOnSuccessListener { snapshot ->
            val list = snapshot.children.mapNotNull { it.getValue(ChatMessage::class.java) }
            onResult(list)
        }.addOnFailureListener {
            onResult(emptyList())
        }
}

fun chatsToJson(chats: List<ChatMessage>): String {
    val array = JSONArray()
    chats.forEach { chat ->
        val obj = JSONObject()
        obj.put("id", chat.id)
        obj.put("text", chat.text)
        obj.put("isUser", chat.isUser)
        obj.put("imageUri", chat.imageUri ?: JSONObject.NULL)
        obj.put("timestamp", chat.timestamp)
        array.put(obj)
    }
    return array.toString()
}

fun jsonToChats(json: String): List<ChatMessage> {
    val list = mutableListOf<ChatMessage>()
    try {
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(ChatMessage(
                id = obj.optString("id"),
                text = obj.optString("text"),
                isUser = obj.optBoolean("isUser"),
                imageUri = if (obj.isNull("imageUri")) null else obj.optString("imageUri"),
                timestamp = obj.optLong("timestamp")
            ))
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return list
}

fun chatsToCsv(chats: List<ChatMessage>): String {
    val sb = StringBuilder()
    sb.append("ID,Role,Message,Timestamp\n")
    chats.forEach { chat ->
        val role = if (chat.isUser) "User" else "Echo"
        val cleanText = chat.text.replace("\"", "\"\"")
        sb.append("${chat.id},$role,\"$cleanText\",${chat.timestamp}\n")
    }
    return sb.toString()
}
