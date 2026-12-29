package com.atools.chordfinder

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AToolsApp() }
    }

    @Composable
    private fun AToolsApp() {
        var selectedUri by remember { mutableStateOf<Uri?>(null) }
        var selectedName by remember { mutableStateOf("No audio selected") }
        var status by remember { mutableStateOf("Choose an audio file. Analysis runs on this phone.") }
        var result by remember { mutableStateOf<AnalysisResult?>(null) }
        var busy by remember { mutableStateOf(false) }
        var transpose by remember { mutableIntStateOf(0) }
        var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
        var prepared by remember { mutableStateOf(false) }
        var playing by remember { mutableStateOf(false) }
        var durationMs by remember { mutableIntStateOf(0) }
        var positionMs by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()

        DisposableEffect(player) {
            val active = player
            onDispose { try { active?.release() } catch (_: Exception) {} }
        }

        LaunchedEffect(player, prepared, playing) {
            while (player != null && prepared && playing) {
                try { positionMs = player?.currentPosition ?: positionMs } catch (_: Exception) {}
                kotlinx.coroutines.delay(40)
            }
        }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                player?.let { try { it.stop() } catch (_: Exception) {} }
                player = null
                prepared = false
                playing = false
                durationMs = 0
                positionMs = 0
                selectedUri = uri
                selectedName = uri.lastPathSegment ?: "Selected audio"
                result = null
                transpose = 0
                status = "Audio ready. Tap Analyze offline."
            }
        }

        val currentChord = result?.chords?.lastOrNull { it.seconds <= positionMs / 1000.0 }
            ?: result?.chords?.firstOrNull()
        val currentIndex = currentChord?.let { result?.chords?.indexOf(it) } ?: -1
        val nextChord = if (currentIndex >= 0) result?.chords?.getOrNull(currentIndex + 1) else null
        val displayChord: (String) -> String = { transposeChord(it, transpose) }

        MaterialTheme(colorScheme = darkColorScheme(
            primary = Color(0xFF83DCCF), background = Color(0xFF0B1218), surface = Color(0xFF111D24)
        )) {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("A-tools", style = MaterialTheme.typography.headlineLarge)
                    Text("OFFLINE CHORD PLAYER", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text("Play audio with synchronized chord names. No instruments, API, upload or internet.")
                    Button(onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Choose audio file")
                    }
                    Text(selectedName, style = MaterialTheme.typography.bodyMedium)
                    Button(
                        enabled = selectedUri != null && !busy,
                        onClick = {
                            busy = true
                            result = null
                            status = "Analyzing chords on this device…"
                            scope.launch {
                                try {
                                    val analyzed = withContext(Dispatchers.Default) {
                                        OfflineChordAnalyzer.analyze(this@MainActivity, selectedUri!!)
                                    }
                                    result = analyzed
                                    status = "Offline analysis complete. Press Play to follow the chords."
                                } catch (e: Exception) {
                                    status = "Could not analyze this file: ${e.message ?: "unsupported audio"}"
                                } finally { busy = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Analyze chords offline")
                    }
                    Text(status, style = MaterialTheme.typography.bodyMedium)

                    if (result != null) {
                        HorizontalDivider()
                        Text("DETECTED KEY", color = MaterialTheme.colorScheme.primary)
                        Text(transposeKey(result!!.key, transpose), style = MaterialTheme.typography.headlineMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TRANSPOSE", color = MaterialTheme.colorScheme.primary)
                            Text(if (transpose > 0) "+$transpose semitones" else "$transpose semitones")
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { transpose = (transpose - 1).coerceAtLeast(-11) }, modifier = Modifier.weight(1f)) { Text("−") }
                            OutlinedButton(onClick = { transpose = 0 }, modifier = Modifier.weight(1f)) { Text("Reset") }
                            OutlinedButton(onClick = { transpose = (transpose + 1).coerceAtMost(11) }, modifier = Modifier.weight(1f)) { Text("+") }
                        }

                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF152832))) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("NOW PLAYING", color = MaterialTheme.colorScheme.primary)
                                Text(currentChord?.let { displayChord(it.name) } ?: "—",
                                    style = MaterialTheme.typography.displayLarge)
                                Text("NEXT: ${nextChord?.let { displayChord(it.name) } ?: "—"}",
                                    style = MaterialTheme.typography.titleMedium)
                                Text("CHORDS ONLY • NO INSTRUMENT TRACKS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                enabled = selectedUri != null,
                                onClick = {
                                    try {
                                        if (player == null) {
                                            val mp = android.media.MediaPlayer()
                                            mp.setDataSource(this@MainActivity, selectedUri!!)
                                            mp.setOnPreparedListener { ready ->
                                                durationMs = ready.duration.coerceAtLeast(0)
                                                prepared = true
                                                ready.start()
                                                playing = true
                                            }
                                            mp.setOnCompletionListener {
                                                playing = false
                                                positionMs = durationMs
                                            }
                                            player = mp
                                            mp.prepareAsync()
                                        } else if (prepared) {
                                            if (playing) { player?.pause(); playing = false }
                                            else { player?.start(); playing = true }
                                        }
                                    } catch (e: Exception) {
                                        status = "Playback error: ${e.message ?: "unable to play audio"}"
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (playing) "Pause" else if (prepared) "Play" else "Play audio") }
                            OutlinedButton(
                                enabled = prepared,
                                onClick = { player?.seekTo(0); positionMs = 0; if (!playing) { player?.start(); playing = true } }
                            ) { Text("Restart") }
                        }
                        if (prepared) {
                            Slider(
                                value = positionMs.toFloat().coerceIn(0f, durationMs.coerceAtLeast(1).toFloat()),
                                onValueChange = { positionMs = it.toInt() },
                                onValueChangeFinished = { player?.seekTo(positionMs) },
                                valueRange = 0f..durationMs.coerceAtLeast(1).toFloat()
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(formatTime(positionMs / 1000.0))
                                Text(formatTime(durationMs / 1000.0))
                            }
                        }

                        Text("CHORD TIMELINE", color = MaterialTheme.colorScheme.primary)
                        result!!.chords.forEachIndexed { index, chord ->
                            val active = index == currentIndex
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(displayChord(chord.name),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    style = if (active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge)
                                Text(formatTime(chord.seconds), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (active) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                        }
                        Text("Transpose changes displayed chord names only. Original audio pitch is unchanged.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Created by Atanu (kbatanu@yahoo.com)", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                    Text("100% on-device processing • Audio never leaves your phone",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    private fun formatTime(seconds: Double): String {
        val s = seconds.toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }
}

private fun transposeChord(chord: String, semitones: Int): String {
    if (chord == "N.C." || chord == "—") return chord
    val names = arrayOf("C","Db","D","Eb","E","F","Gb","G","Ab","A","Bb","B")
    val flatAliases = mapOf("C#" to 1, "D#" to 3, "F#" to 6, "G#" to 8, "A#" to 10)
    val rootMatch = Regex("^([A-G](?:#|b)?)(.*)$").find(chord) ?: return chord
    val root = rootMatch.groupValues[1]
    val suffix = rootMatch.groupValues[2]
    val index = names.indexOf(root).takeIf { it >= 0 } ?: flatAliases[root] ?: return chord
    return names[(index + semitones + 120) % 12] + suffix
}

private fun transposeKey(key: String, semitones: Int): String {
    val parts = key.split(" ", limit = 2)
    if (parts.size != 2) return key
    return transposeChord(parts[0], semitones) + " " + parts[1]
}

private data class ChordPoint(val name: String, val seconds: Double)
private data class AnalysisResult(val key: String, val chords: List<ChordPoint>)

private class FloatArrayBuilder {
    private var data = FloatArray(16_384)
    var size: Long = 0
        private set

    fun add(value: Float) {
        if (size >= Int.MAX_VALUE) return
        val index = size.toInt()
        if (index == data.size) data = data.copyOf((data.size * 2).coerceAtMost(Int.MAX_VALUE - 8))
        data[index] = value
        size++
    }

    fun toArray(): FloatArray = data.copyOf(size.toInt())
}

private object OfflineChordAnalyzer {
    private const val TARGET_RATE = 22050
    private const val FFT_SIZE = 4096
    private val notes = arrayOf("C","Db","D","Eb","E","F","Gb","G","Ab","A","Bb","B")
    private val major = intArrayOf(0,4,7)
    private val minor = intArrayOf(0,3,7)
    private val templates = (0..11).flatMap { root ->
        listOf(
            Triple(notes[root], major.map { (root + it) % 12 }, "maj"),
            Triple(notes[root] + "m", minor.map { (root + it) % 12 }, "min")
        )
    }

    fun analyze(context: android.content.Context, uri: Uri): AnalysisResult {
        val decoded = decode(context, uri)
        require(decoded.samples.size > TARGET_RATE) { "Audio is too short or could not be decoded." }
        val mono = resample(decoded.samples, decoded.rate, TARGET_RATE)
        val hop = 2048
        val frames = mutableListOf<Pair<Double, String>>()
        var offset = 0
        while (offset + FFT_SIZE <= mono.size) {
            val spectrum = fftMagnitudes(mono, offset)
            val chroma = DoubleArray(12)
            for (bin in 1 until spectrum.size) {
                val hz = bin.toDouble() * TARGET_RATE / FFT_SIZE
                if (hz < 55.0 || hz > 2000.0) continue
                val midi = (69.0 + 12.0 * ln(hz / 440.0) / ln(2.0)).roundToInt()
                val pc = ((midi % 12) + 12) % 12
                chroma[pc] += spectrum[bin]
            }
            val norm = sqrt(chroma.sumOf { it * it })
            if (norm > 1e-9) for (i in chroma.indices) chroma[i] /= norm
            val best = templates.maxByOrNull { t -> t.second.sumOf { chroma[it] } }!!
            val confidence = best.second.sumOf { chroma[it] }
            val name = if (confidence < 0.75) "N.C." else best.first
            frames.add(((offset + FFT_SIZE / 2).toDouble() / TARGET_RATE) to name)
            offset += hop
        }
        require(frames.isNotEmpty()) { "No usable audio frames found." }
        val counts = DoubleArray(12)
        frames.forEach { (_, chord) ->
            val root = notes.indexOf(chord.removeSuffix("m"))
            if (root >= 0) counts[root] += 1.0
        }
        val keyProfilesMajor = doubleArrayOf(6.35,2.23,3.48,2.33,4.38,4.09,2.52,5.19,2.39,3.66,2.29,2.88)
        val keyProfilesMinor = doubleArrayOf(6.33,2.68,3.52,5.38,2.60,3.53,2.54,4.75,3.98,2.69,3.34,3.17)
        var bestKey = "Unknown"
        var bestScore = Double.NEGATIVE_INFINITY
        for (root in 0..11) {
            for ((mode, profile) in listOf("major" to keyProfilesMajor, "minor" to keyProfilesMinor)) {
                val score = (0..11).sumOf { i -> counts[(i + root) % 12] * profile[i] }
                if (score > bestScore) { bestScore = score; bestKey = "${notes[root]} $mode" }
            }
        }
        // Smooth short-lived frame-to-frame changes before creating chord events.
        val rawLabels = frames.map { it.second }
        val smoothed = rawLabels.indices.map { index ->
            val from = (index - 2).coerceAtLeast(0)
            val to = (index + 2).coerceAtMost(rawLabels.lastIndex)
            val window = rawLabels.subList(from, to + 1).filter { it != "N.C." }
            if (window.isEmpty()) "N.C." else {
                val mostCommon = window.groupingBy { it }.eachCount().maxByOrNull { it.value }!!
                if (mostCommon.value >= 3) mostCommon.key else rawLabels[index]
            }
        }.toMutableList()

        // Bridge brief dropouts when the same chord is detected on both sides.
        var i = 1
        while (i < smoothed.lastIndex) {
            if (smoothed[i] == "N.C.") {
                val gapStart = i
                while (i < smoothed.size && smoothed[i] == "N.C.") i++
                val gapLength = i - gapStart
                if (gapLength <= 2 && gapStart > 0 && i < smoothed.size &&
                    smoothed[gapStart - 1] == smoothed[i]) {
                    for (j in gapStart until i) smoothed[j] = smoothed[gapStart - 1]
                }
            } else i++
        }

        val merged = mutableListOf<ChordPoint>()
        var last = smoothed.first()
        var start = frames.first().first
        for (index in 1 until smoothed.size) {
            val current = smoothed[index]
            if (current != last) {
                val duration = frames[index].first - start
                if (last != "N.C." && duration >= 0.45) merged.add(ChordPoint(last, start))
                last = current
                start = frames[index].first
            }
        }
        val finalDuration = frames.last().first - start + FFT_SIZE.toDouble() / TARGET_RATE
        if (last != "N.C." && finalDuration >= 0.45) merged.add(ChordPoint(last, start))
        return AnalysisResult(bestKey, merged.take(250))
    }

    private data class Decoded(val samples: FloatArray, val rate: Int)

    private fun decode(context: android.content.Context, uri: Uri): Decoded {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        var track = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; format = f; break }
        }
        require(track >= 0 && format != null) { "No audio track found." }
        extractor.selectTrack(track)
        val mime = format!!.getString(MediaFormat.KEY_MIME)!!
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()
        var outputRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var outputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val samples = FloatArrayBuilder()
        val maxSamples = outputRate.toLong() * 300L
        var inputDone = false
        var outputDone = false
        val info = MediaCodec.BufferInfo()
        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10000)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val outputIndex = codec.dequeueOutputBuffer(info, 10000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = codec.outputFormat
                        outputRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        val buffer = codec.getOutputBuffer(outputIndex)!!
                        if (info.size > 0) {
                            buffer.position(info.offset); buffer.limit(info.offset + info.size)
                            val pcm = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                            val encoding = if (codec.outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING))
                                codec.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) else 2
                            if (encoding == 4) {
                                while (pcm.remaining() >= 4 * outputChannels && samples.size < maxSamples) {
                                    var sum = 0.0
                                    repeat(outputChannels) { sum += pcm.float.toDouble() }
                                    samples.add((sum / outputChannels).toFloat())
                                }
                            } else {
                                while (pcm.remaining() >= 2 * outputChannels && samples.size < maxSamples) {
                                    var sum = 0.0
                                    repeat(outputChannels) { sum += pcm.short.toDouble() / 32768.0 }
                                    samples.add((sum / outputChannels).toFloat())
                                }
                            }
                        }
                        outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) || samples.size >= maxSamples
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
        } finally {
            codec.stop(); codec.release(); extractor.release()
        }
        require(samples.size > TARGET_RATE) { "No audio samples could be decoded." }
        return Decoded(samples.toArray(), outputRate)
    }

    private fun resample(input: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        if (sourceRate == targetRate) return input
        val outSize = (input.size.toLong() * targetRate / sourceRate).toInt()
        return FloatArray(outSize) { i ->
            val position = i.toDouble() * sourceRate / targetRate
            val left = position.toInt().coerceIn(0, input.lastIndex)
            val right = (left + 1).coerceAtMost(input.lastIndex)
            val fraction = position - left
            (input[left] * (1.0 - fraction) + input[right] * fraction).toFloat()
        }
    }

    private fun fftMagnitudes(samples: FloatArray, offset: Int): DoubleArray {
        val re = DoubleArray(FFT_SIZE)
        val im = DoubleArray(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
            re[i] = samples[offset + i] * window
        }
        var j = 0
        for (i in 1 until FFT_SIZE) {
            var bit = FFT_SIZE shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t }
        }
        var len = 2
        while (len <= FFT_SIZE) {
            val angle = -2.0 * PI / len
            val wLenR = cos(angle); val wLenI = sin(angle)
            var start = 0
            while (start < FFT_SIZE) {
                var wr = 1.0; var wi = 0.0
                for (k in 0 until len / 2) {
                    val uR = re[start + k]; val uI = im[start + k]
                    val vR = re[start + k + len / 2] * wr - im[start + k + len / 2] * wi
                    val vI = re[start + k + len / 2] * wi + im[start + k + len / 2] * wr
                    re[start + k] = uR + vR; im[start + k] = uI + vI
                    re[start + k + len / 2] = uR - vR; im[start + k + len / 2] = uI - vI
                    val nextWr = wr * wLenR - wi * wLenI
                    wi = wr * wLenI + wi * wLenR; wr = nextWr
                }
                start += len
            }
            len = len shl 1
        }
        return DoubleArray(FFT_SIZE / 2) { i -> hypot(re[i], im[i]) }
    }
}
