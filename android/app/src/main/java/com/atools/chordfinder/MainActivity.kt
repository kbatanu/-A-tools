package com.atools.chordfinder

import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AToolsApp() }
    }

    @Composable
    private fun AToolsApp() {
        var selectedUri by remember { mutableStateOf<Uri?>(null) }
        var selectedName by remember { mutableStateOf("No audio selected") }
        var endpoint by remember { mutableStateOf("https://YOUR-API-HOST/analyze") }
        var status by remember { mutableStateOf("Choose an audio file to begin.") }
        var response by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var player by remember { mutableStateOf<MediaPlayer?>(null) }

        val picker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                selectedUri = uri
                selectedName = uri.lastPathSegment ?: "Selected audio"
                status = "Audio ready. You can play it or send it for analysis."
                response = ""
            }
        }

        DisposableEffect(Unit) {
            onDispose { player?.release() }
        }

        MaterialTheme(colorScheme = darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF39D6C5),
            background = androidx.compose.ui.graphics.Color(0xFF0B1220),
            surface = androidx.compose.ui.graphics.Color(0xFF152235)
        )) {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("A-tools", style = MaterialTheme.typography.headlineLarge)
                    Text("CHORD FINDER", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text("Find the chords in your music.")

                    Button(onClick = { picker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.fillMaxWidth()) {
                        Text("Choose audio file")
                    }
                    Text(selectedName, style = MaterialTheme.typography.bodyMedium)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            enabled = selectedUri != null,
                            onClick = {
                                try {
                                    player?.release()
                                    player = MediaPlayer().apply {
                                        setDataSource(this@MainActivity, selectedUri!!)
                                        prepare()
                                        start()
                                    }
                                    status = "Playing audio…"
                                } catch (e: Exception) {
                                    status = "Could not play this file: ${e.message}"
                                }
                            }
                        ) { Text("Play") }
                        OutlinedButton(
                            enabled = player != null,
                            onClick = { player?.pause(); status = "Playback paused." }
                        ) { Text("Pause") }
                    }

                    HorizontalDivider()
                    Text("Cloud analysis", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it },
                        label = { Text("Analysis API URL") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        enabled = selectedUri != null && !busy && endpoint.startsWith("https://"),
                        onClick = {
                            busy = true
                            status = "Uploading audio for analysis…"
                            response = ""
                            lifecycleScope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    uploadAudio(selectedUri!!, endpoint)
                                }
                                response = result
                                status = if (result.startsWith("Error:")) "Analysis failed." else "Server response received."
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Analyze chords")
                    }
                    Text(status, style = MaterialTheme.typography.bodyMedium)
                    if (response.isNotBlank()) {
                        Text("Analysis result", style = MaterialTheme.typography.titleMedium)
                        Text(response)
                    }
                    Text("Created by Atanu (kbatanu@yahoo.com)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Hybrid mode: audio playback is on-device; chord detection uses your configured HTTPS API.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    private fun uploadAudio(uri: Uri, endpoint: String): String {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(endpoint).openConnection() as HttpURLConnection
            val boundary = "Atools-${UUID.randomUUID()}"
            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 60000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return "Error: Cannot read selected audio."
            connection.outputStream.use { raw ->
                DataOutputStream(raw).use { out ->
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"audio-upload\"\r\n")
                    out.writeBytes("Content-Type: application/octet-stream\r\n\r\n")
                    out.write(bytes)
                    out.writeBytes("\r\n--$boundary--\r\n")
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: "No response body."
            if (code in 200..299) body else "Error: HTTP $code\n$body"
        } catch (e: Exception) {
            "Error: ${e.message ?: "Network request failed"}"
        } finally {
            connection?.disconnect()
        }
    }
}
