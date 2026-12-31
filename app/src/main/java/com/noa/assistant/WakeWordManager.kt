// language: Kotlin, file: WakeWordManager.kt, target: Android API 26+
// *Đọc AudioRecord 16kHz mono, chạy KWS sherpa-onnx, callback khi nghe "start noa"*
package com.noa.assistant

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class WakeWordManager(
    private val context: Context,
    private val onWakeWord: () -> Unit
) {
    private var spotter: KeywordSpotter? = null
    private var audioRecord: AudioRecord? = null
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val sampleRate = 16000

    private fun assetDir(): String {
        // sherpa-onnx cần đường dẫn file thật; copy từ assets ra cache nếu cần
        return "kws"
    }

    private fun copyAssetsIfNeeded(): File {
        val dst = File(context.filesDir, "kws")
        if (dst.exists() && File(dst, "encoder.onnx").exists()) return dst
        dst.mkdirs()
        val names = listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt", "en.phone", "keywords.txt")
        for (n in names) {
            val input = context.assets.open("kws/$n")
            val out = File(dst, n)
            input.use { ins -> out.outputStream().use { outs -> ins.copyTo(outs) } }
        }
        return dst
    }

    fun init() {
        try {
            val dir = copyAssetsIfNeeded()
            val config = KeywordSpotterConfig(
                featConfig = com.k2fsa.sherpa.onnx.FeatureConfig(sampleRate = sampleRate, featureDim = 80),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = File(dir, "encoder.onnx").absolutePath,
                        decoder = File(dir, "decoder.onnx").absolutePath,
                        joiner = File(dir, "joiner.onnx").absolutePath
                    ),
                    tokens = File(dir, "tokens.txt").absolutePath,
                    numThreads = 1,
                    provider = "cpu"
                ),
                keywordsFile = File(dir, "keywords.txt").absolutePath,
                keywordsScore = 1.5f,
                keywordsThreshold = 0.25f,
                maxActivePaths = 4
            )
            spotter = KeywordSpotter(config)
            NoaBus.emitLog("KWS sherpa-onnx khởi tạo xong")
        } catch (e: Exception) {
            NoaBus.emitLog("KWS init lỗi: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running.get()) return
        val sp = spotter ?: return
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, 3200)
            )
            audioRecord?.startRecording()
            running.set(true)
            worker = thread(name = "kws-worker") {
                val stream = sp.createStream()
                val buffer = ShortArray(1600) // 100ms
                var lastDetect = 0L
                while (running.get()) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (read > 0) {
                        val floatBuf = FloatArray(read) { buffer[it] / 32768.0f }
                        stream.acceptWaveform(floatBuf, sampleRate)
                        while (sp.isReady(stream)) {
                            sp.decode(stream)
                            val res = sp.getResult(stream)
                            if (res.keyword.isNotEmpty()) {
                                val now = System.currentTimeMillis()
                                if (now - lastDetect > 1500) {
                                    lastDetect = now
                                    NoaBus.emitLog("KWS bắt được: ${res.keyword}")
                                    mainHandler.post {
                                        stopInternal()
                                        onWakeWord()
                                    }
                                }
                            }
                            sp.reset(stream)
                        }
                    }
                }
                stream.release()
            }
        } catch (e: Exception) {
            NoaBus.emitLog("KWS start lỗi: ${e.message}")
        }
    }

    private fun stopInternal() {
        running.set(false)
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        worker = null
    }

    fun stop() {
        stopInternal()
    }

    fun release() {
        stopInternal()
        try { spotter?.release() } catch (_: Exception) {}
        spotter = null
    }
}
