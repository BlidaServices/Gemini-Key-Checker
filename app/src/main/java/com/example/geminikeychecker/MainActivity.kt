package com.example.geminikeychecker

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

private val CarbonBg = Color(0xFF121212)
private val CarbonSurface = Color(0xFF1E1E1E)
private val CarbonSurface2 = Color(0xFF2A2A2A)
private val CarbonAccent = Color(0xFF4FC3F7)
private val CarbonOk = Color(0xFF66BB6A)
private val CarbonErr = Color(0xFFEF5350)
private val CarbonWarn = Color(0xFFFFCA28)

@Composable
fun App() {
    val colors = darkColorScheme(
        primary = CarbonAccent,
        background = CarbonBg,
        surface = CarbonSurface,
        onBackground = Color(0xFFEAEAEA),
        onSurface = Color(0xFFEAEAEA),
        secondary = CarbonAccent
    )
    MaterialTheme(colorScheme = colors) {
        Surface(modifier = Modifier.fillMaxSize(), color = CarbonBg) {
            MainScreen()
        }
    }
}

data class CheckResult(val ok: Boolean, val code: Int, val message: String, val modelVersion: String = "")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gkc", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf(prefs.getString("last_key", "") ?: "") }
    var models by remember { mutableStateOf(loadModels(prefs)) }
    var selectedModel by remember { mutableStateOf(prefs.getString("selected_model", "") ?: "") }
    var modelsStatus by remember { mutableStateOf(if (models.isEmpty()) "No models loaded" else "${models.size} models loaded") }
    var checkStatus by remember { mutableStateOf("Idle") }
    var checkResult by remember { mutableStateOf<CheckResult?>(null) }
    var loadingModels by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }

    fun saveModels(list: List<String>) {
        prefs.edit().putString("models", list.joinToString("\n")).apply()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Gemini Key Checker", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Simple model/key health check", fontSize = 13.sp, color = Color(0xFFB0B0B0))
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = CarbonSurface), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            prefs.edit().putString("last_key", it).apply()
                        },
                        label = { Text("API Key") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val key = apiKey.trim()
                                if (key.isEmpty()) {
                                    modelsStatus = "Enter API key first"
                                } else {
                                    loadingModels = true
                                    modelsStatus = "Fetching models..."
                                    scope.launch {
                                        val res = fetchModels(key)
                                        loadingModels = false
                                        if (res.first.isNotEmpty()) {
                                            models = res.first
                                            saveModels(models)
                                            if (selectedModel !in models) {
                                                selectedModel = models.first()
                                                prefs.edit().putString("selected_model", selectedModel).apply()
                                            }
                                            modelsStatus = "${models.size} models loaded"
                                        } else {
                                            modelsStatus = res.second
                                        }
                                    }
                                }
                            },
                            enabled = !loadingModels,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (loadingModels) "Loading..." else "Fetch Models") }

                        OutlinedButton(
                            onClick = {
                                val key = apiKey.trim()
                                if (key.isEmpty()) {
                                    modelsStatus = "Enter API key first"
                                } else {
                                    loadingModels = true
                                    modelsStatus = "Refreshing models..."
                                    scope.launch {
                                        val res = fetchModels(key)
                                        loadingModels = false
                                        if (res.first.isNotEmpty()) {
                                            models = res.first
                                            saveModels(models)
                                            if (selectedModel !in models) {
                                                selectedModel = models.first()
                                                prefs.edit().putString("selected_model", selectedModel).apply()
                                            }
                                            modelsStatus = "Updated: ${models.size} models"
                                        } else {
                                            modelsStatus = res.second
                                        }
                                    }
                                }
                            },
                            enabled = !loadingModels
                        ) { Text("Refresh") }
                    }
                    Text(modelsStatus, color = Color(0xFFB0B0B0), fontSize = 12.sp)
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = CarbonSurface), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Model", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = selectedModel,
                        onValueChange = {
                            selectedModel = it
                            prefs.edit().putString("selected_model", it).apply()
                        },
                        label = { Text("Model name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Box {
                        OutlinedButton(onClick = { modelMenuExpanded = true }, enabled = models.isNotEmpty()) {
                            Text("Pick from loaded models (${models.size})")
                        }
                        DropdownMenu(expanded = modelMenuExpanded, onDismissRequest = { modelMenuExpanded = false }) {
                            models.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m) },
                                    onClick = {
                                        selectedModel = m
                                        prefs.edit().putString("selected_model", m).apply()
                                        modelMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val key = apiKey.trim()
                            val model = selectedModel.trim()
                            when {
                                key.isEmpty() -> checkStatus = "Enter API key first"
                                model.isEmpty() -> checkStatus = "Select a model first"
                                else -> {
                                    checking = true
                                    checkStatus = "Checking $model ..."
                                    checkResult = null
                                    scope.launch {
                                        val r = checkModel(key, model)
                                        checking = false
                                        checkResult = r
                                        checkStatus = if (r.ok) "OK" else "ERROR ${r.code}"
                                    }
                                }
                            }
                        },
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (checking) "Checking..." else "Check Model") }
                }
            }
        }

        item {
            val r = checkResult
            val bg = when {
                r == null -> CarbonSurface2
                r.ok -> Color(0xFF1B3A1D)
                r.code == 429 || r.code == 503 -> Color(0xFF3A3218)
                else -> Color(0xFF3A1B1B)
            }
            val fg = when {
                r == null -> Color(0xFFB0B0B0)
                r.ok -> CarbonOk
                r.code == 429 || r.code == 503 -> CarbonWarn
                else -> CarbonErr
            }
            Card(colors = CardDefaults.cardColors(containerColor = bg), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Result", fontWeight = FontWeight.SemiBold)
                    Text(checkStatus, color = fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (r != null) {
                        Text("HTTP: ${r.code}", color = fg)
                        if (r.modelVersion.isNotBlank()) Text("modelVersion: ${r.modelVersion}", color = Color(0xFFDADADA), fontSize = 12.sp)
                        Text(r.message, color = Color(0xFFDADADA), fontSize = 12.sp)
                    } else {
                        Text("Check a key/model to see status.", color = Color(0xFFB0B0B0), fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Text(
                "Tip: models stay saved. You can paste a new key and press Check Model without fetching models again.",
                color = Color(0xFF8A8A8A),
                fontSize = 12.sp
            )
        }
    }
}

fun loadModels(prefs: android.content.SharedPreferences): List<String> {
    val raw = prefs.getString("models", "") ?: ""
    return raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
}

suspend fun fetchModels(apiKey: String): Pair<List<String>, String> = withContext(Dispatchers.IO) {
    try {
        val all = mutableListOf<String>()
        var pageToken: String? = null
        var error: String? = null
        do {
            val tokenPart = if (pageToken.isNullOrBlank()) "" else "&pageToken=${java.net.URLEncoder.encode(pageToken, "UTF-8")}"
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey&pageSize=200$tokenPart")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20000
                readTimeout = 20000
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                error = "Models fetch failed: HTTP $code ${extractMessage(body)}"
                break
            }
            val json = JSONObject(body)
            val arr = json.optJSONArray("models")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val name = m.optString("name").removePrefix("models/")
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    var supportsGenerate = false
                    if (methods != null) {
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") { supportsGenerate = true; break }
                        }
                    }
                    if (name.isNotBlank() && (supportsGenerate || methods == null)) all.add(name)
                }
            }
            pageToken = json.optString("nextPageToken", "")
        } while (!pageToken.isNullOrBlank())
        if (error != null) {
            Pair(emptyList(), error!!)
        } else {
            val sorted = all.distinct().sorted()
            if (sorted.isEmpty()) Pair(emptyList(), "No models found") else Pair(sorted, "OK")
        }
    } catch (e: Exception) {
        Pair(emptyList(), "Error: ${e.message ?: e.javaClass.simpleName}")
    }
}

suspend fun checkModel(apiKey: String, model: String): CheckResult = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        val payload = """{"contents":[{"parts":[{"text":"hi"}]}],"generationConfig":{"maxOutputTokens":1}}"""
        conn.outputStream.use { it.write(payload.toByteArray()) }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
        conn.disconnect()
        val msg = extractMessage(body)
        val mv = extractModelVersion(body)
        if (code in 200..299) {
            CheckResult(true, code, if (msg.isBlank()) "Model responded successfully." else msg, mv)
        } else {
            CheckResult(false, code, msg.ifBlank { "HTTP $code" }, mv)
        }
    } catch (e: Exception) {
        CheckResult(false, 0, "Error: ${e.message ?: e.javaClass.simpleName}")
    }
}

fun extractMessage(body: String): String {
    return try {
        val json = JSONObject(body)
        val err = json.optJSONObject("error")
        if (err != null) err.optString("message").take(300) else ""
    } catch (_: Exception) {
        body.take(200)
    }
}

fun extractModelVersion(body: String): String {
    return try {
        val json = JSONObject(body)
        json.optString("modelVersion", "")
    } catch (_: Exception) {
        ""
    }
}
