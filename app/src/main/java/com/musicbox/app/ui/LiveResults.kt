package com.musicbox.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicbox.app.L
import com.musicbox.app.net.DownloadService
import com.musicbox.app.net.Engine
import com.musicbox.app.net.EngineStatus
import com.musicbox.app.net.Found
import com.musicbox.app.net.Searcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Варіанти пісень під полем пошуку: ▶ — послухати без скачування, стрілка — скачати. */
@Composable
fun LiveResults(query: String, now: Int, video: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preview = remember { Preview(context) }
    DisposableEffect(Unit) { onDispose { preview.release() } }
    var found by remember { mutableStateOf<List<Found>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf<String?>(null) }   // чекаємо посилання для прослуховування
    var saved by remember { mutableStateOf(setOf<String>()) }
    val failed = L("Не вдалося. Спробуйте ще раз", "Failed. Try again", "Не получилось. Попробуйте ещё раз", "Error. Inténtalo de nuevo", "Falhou. Tente de novo")
    val nothing = L("Нічого не знайдено", "Nothing found", "Ничего не найдено", "Sin resultados", "Nada encontrado")

    // шукаємо самі, коли перестали друкувати, або одразу з клавіатури
    var lastNow by remember { mutableStateOf(now) }
    LaunchedEffect(query, now) {
        message = ""
        if (query.length < 2) { found = emptyList(); busy = false; return@LaunchedEffect }
        if (now == lastNow) delay(900)
        lastNow = now
        busy = true
        try {
            while (Engine.status.value == EngineStatus.STARTING) delay(500)
            found = withContext(Dispatchers.IO) { Engine.searchRaw(query, 30) }
            if (found.isEmpty()) message = nothing
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            message = failed
        }
        busy = false
    }

    fun play(f: Found) {
        val id = "s:" + f.id
        if (preview.trackId == id && preview.playing) { preview.pause(); return }
        loading = f.id
        scope.launch {
            try {
                val s = withContext(Dispatchers.IO) { Engine.stream(Searcher.videoUrl(f.id)) }
                if (loading == f.id) preview.toggleStream(id, s.first, s.second, 0L) { message = failed }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = failed
            }
            if (loading == f.id) loading = null
        }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (busy) CircularProgressIndicator(Modifier.size(28.dp), color = CAccent)
        if (message.isNotEmpty()) Text(message, color = CMuted)
        LazyColumn(Modifier.fillMaxWidth()) {
            items(found, key = { it.id }) { f ->
                val playing = preview.trackId == "s:" + f.id && preview.playing
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { play(f) }) {
                        if (loading == f.id) CircularProgressIndicator(Modifier.size(22.dp), color = CAccent)
                        else Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play", tint = CAccent)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(f.title, color = CText, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val time = "%d:%02d".format(f.durationSec / 60, f.durationSec % 60)
                        Text(listOf(f.channel, time).filter { it.isNotBlank() }.joinToString(" · "), color = CMuted, fontSize = 13.sp, maxLines = 1)
                    }
                    IconButton(enabled = f.id !in saved, onClick = {
                        saved = saved + f.id
                        DownloadService.enqueue(context, Searcher.videoUrl(f.id), mode = Searcher.modeOf(video))
                    }) {
                        Icon(if (f.id in saved) Icons.Filled.Check else Icons.Filled.Download, "Download", tint = CText)
                    }
                }
            }
        }
    }
}
