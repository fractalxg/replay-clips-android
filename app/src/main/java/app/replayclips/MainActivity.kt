package app.replayclips

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val consent = result.data
        if (result.resultCode == Activity.RESULT_OK && consent != null) {
            startForegroundService(Intent(this, CaptureService::class.java).apply {
                action = CaptureService.START
                putExtra(CaptureService.CONSENT, consent)
            })
        }
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        requestCapture()
    }
    private var refresh by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        refresh++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val status by CaptureService.status.collectAsState()
            val saved by CaptureService.saved.collectAsState()
            val clips by produceState(emptyList<Clip>(), refresh, saved) {
                value = withContext(Dispatchers.IO) { readClips() }
            }
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFC9FF72),
                background = Color(0xFF111510),
                surface = Color(0xFF1C221B)
            )) {
                Scaffold { padding ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Text("Replay Clips", style = MaterialTheme.typography.headlineLarge)
                            Text("Salve até os últimos 30 segundos da partida.", style = MaterialTheme.typography.bodyLarge)
                        }
                        item {
                            Card {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(status.message, style = MaterialTheme.typography.titleMedium)
                                    if (status.active) {
                                        Button(onClick = { command(CaptureService.SAVE) }, enabled = !status.saving) {
                                            Text("Salvar clipe")
                                        }
                                        OutlinedButton(onClick = { command(CaptureService.STOP) }) {
                                            Text("Parar captura")
                                        }
                                    } else {
                                        Button(onClick = { begin() }) { Text("Iniciar captura") }
                                    }
                                    Text("Durante a partida, salve pela notificação. Os clipes são gravados sem áudio.")
                                }
                            }
                        }
                        item { Text("Clipes salvos", style = MaterialTheme.typography.titleLarge) }
                        if (clips.isEmpty()) item { Text("Seus clipes aparecem aqui e na galeria.") }
                        items(clips, key = { it.uri.toString() }) { clip ->
                            OutlinedCard(onClick = { play(clip.uri) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(clip.name, style = MaterialTheme.typography.titleSmall)
                                    Text(DateFormat.format("dd/MM/yyyy HH:mm", clip.dateMillis).toString())
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun begin() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestCapture()
        }
    }

    private fun requestCapture() {
        capture.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }

    private fun command(actionName: String) {
        startService(Intent(this, CaptureService::class.java).setAction(actionName))
    }

    private fun readClips(): List<Clip> {
        val media = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val id = MediaStore.Video.Media._ID
        val name = MediaStore.Video.Media.DISPLAY_NAME
        val date = MediaStore.Video.Media.DATE_ADDED
        val path = MediaStore.Video.Media.RELATIVE_PATH
        val pending = MediaStore.Video.Media.IS_PENDING
        return runCatching {
            contentResolver.query(media, arrayOf(id, name, date), "$path = ? AND $pending = 0",
                arrayOf(CaptureService.CLIPS_PATH), "$date DESC")?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(Clip(ContentUris.withAppendedId(media, cursor.getLong(0)),
                            cursor.getString(1), cursor.getLong(2) * 1000))
                    }
                }
            }.orEmpty()
        }.getOrElse { emptyList() }
    }

    private fun play(uri: Uri) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure {
            Toast.makeText(this, "Abra o vídeo pela galeria.", Toast.LENGTH_LONG).show()
        }
    }

    private data class Clip(val uri: Uri, val name: String, val dateMillis: Long)
}
