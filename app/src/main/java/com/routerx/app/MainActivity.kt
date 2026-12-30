package com.routerx.app

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RouterXApp() }
    }
}

@Composable
private fun RouterXApp() {
    val context = LocalContext.current
    var host by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Ready") }
    var busy by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }
    var remoteMode by remember { mutableStateOf(false) }

    fun gateway(): String? = try {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wifi.dhcpInfo.gateway
        if (ip == 0) null else (0..3).joinToString(".") { ((ip shr (it * 8)) and 255).toString() }
    } catch (_: Exception) { null }

    suspend fun detect(input: String, remote: Boolean = false): String? = withContext(Dispatchers.IO) {
        val raw = input.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        val clean = if (remote && !raw.substringAfterLast('/').contains(":")) "$raw:8080" else raw
        for (scheme in listOf("https", "http")) {
            try {
                val c = URL("$scheme://$clean").openConnection() as HttpURLConnection
                c.connectTimeout = 2500; c.readTimeout = 2500; c.instanceFollowRedirects = true
                c.requestMethod = "GET"; c.connect()
                val code = c.responseCode; c.disconnect()
                if (code in 200..499) return@withContext "$scheme://$clean"
            } catch (_: Exception) { }
        }
        null
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF16834A))) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("RouterX", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
            Text("Universal Router Access")
            Card { Column(Modifier.padding(16.dp)) {
                Text("LOCAL ROUTER", style = MaterialTheme.typography.titleMedium)
                Text("Connect your phone to the router's Wi-Fi.")
                Button(onClick = {
                    val ip = gateway()
                    if (ip == null) message = "Gateway not detected. Enter IP manually."
                    else host = ip
                }, modifier = Modifier.fillMaxWidth()) { Text("Detect Wi-Fi Gateway") }
            } }
            OutlinedTextField(host, { host = it }, label = { Text("Router IP / domain") }, placeholder = { Text("192.168.1.1") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(enabled = host.isNotBlank() && !busy, onClick = { busy = true }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Checking..." else "Connect · Auto HTTP/HTTPS") }
            OutlinedButton(enabled = host.isNotBlank(), onClick = {
                val h = host.trim().removePrefix("http://").removePrefix("https://")
                remoteMode = true
                busy = true
                message = "Checking remote HTTPS and HTTP on port 8080..."
            }, modifier = Modifier.fillMaxWidth()) { Text("Remote Access · Port 8080") }

            LaunchedEffect(busy, host) {
                if (busy && host.isNotBlank()) {
                    message = "Checking HTTPS then HTTP..."
                    val found = detect(host, remoteMode)
                    remoteMode = false
                    opened = found
                    message = if (found == null) "No response. Check address, Wi-Fi and router settings." else "Opening $found"
                    busy = false
                }
            }
            Text(message, style = MaterialTheme.typography.bodyMedium)
            opened?.let { url ->
                Text("Router admin page", style = MaterialTheme.typography.titleMedium)
                AndroidView(factory = { ctx -> WebView(ctx).apply {
                    webViewClient = WebViewClient()
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    loadUrl(url)
                } }, update = { it.loadUrl(url) }, modifier = Modifier.fillMaxWidth().height(480.dp))
            }
            Text("Remote access depends on router configuration and network permissions. Use authorized devices only.", style = MaterialTheme.typography.bodySmall)
            Text("RouterX · Developed By Alif Sheikh", style = MaterialTheme.typography.labelSmall)
        }
    }
}
