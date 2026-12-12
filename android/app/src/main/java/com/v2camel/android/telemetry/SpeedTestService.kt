package com.v2camel.android.telemetry

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.random.Random

enum class SpeedTestRoute(val label: String) {
    REAL_NET("RealNet"),
    IRAN_ACCESS("IranAccess"),
}

enum class SpeedTestPhase(val tag: String, val description: String) {
    IDLE("READY", "Ready to test"),
    SELECTING_SERVER("CONNECTING", "Selecting best server…"),
    PING("PING", "Measuring latency & jitter…"),
    DOWNLOAD("DOWNLOAD", "Testing download speed…"),
    UPLOAD("UPLOAD", "Testing upload speed…"),
    COMPLETED("COMPLETE", "Speed test finished"),
    CANCELLED("CANCELLED", "Test cancelled"),
    ERROR("ERROR", "Unable to reach server"),
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val serverName: String = "Cloudflare Global Edge",
    val serverHost: String = "speed.cloudflare.com",
    val pingMs: Double? = null,
    val jitterMs: Double? = null,
    val currentMbps: Double = 0.0,
    val downloadMbps: Double? = null,
    val downloadPeakMbps: Double? = null,
    val uploadMbps: Double? = null,
    val uploadPeakMbps: Double? = null,
    val phaseProgress: Float = 0f,
    val errorMessage: String? = null,
)

/**
 * Pure-Kotlin port of FilterCheck's SpeedTestService:
 * Server HEAD probe (+ cf-ray POP), Ping/Jitter (1 warm-up + 6 samples),
 * Download (4 parallel streams, 8s), Upload (2 parallel streams, 7s).
 */
object SpeedTestService {

    private data class ServerCandidate(
        val displayName: String,
        val host: String,
        val pingUrl: String,
        val downloadUrl: String,
        val uploadUrl: String?,
    )

    private val realNetCandidates = listOf(
        ServerCandidate(
            displayName = "Cloudflare Global Edge",
            host = "speed.cloudflare.com",
            pingUrl = "https://speed.cloudflare.com/__down?bytes=0",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=25000000",
            uploadUrl = "https://speed.cloudflare.com/__up",
        )
    )

    private val iranAccessCandidates = listOf(
        ServerCandidate(
            displayName = "ArvanCloud Mirror (Tehran)",
            host = "mirror.arvancloud.ir",
            pingUrl = "https://mirror.arvancloud.ir/",
            downloadUrl = "https://mirror.arvancloud.ir/ubuntu/ls-lR.gz",
            uploadUrl = "https://mirror.arvancloud.ir/",
        ),
        ServerCandidate(
            displayName = "IranServer Mirror (Iran)",
            host = "mirror.iranserver.com",
            pingUrl = "https://mirror.iranserver.com/",
            downloadUrl = "https://mirror.iranserver.com/ubuntu/ls-lR.gz",
            uploadUrl = "https://aparat.com/",
        ),
        ServerCandidate(
            displayName = "ArvanCloud Debian Mirror (Tehran)",
            host = "mirror.arvancloud.ir",
            pingUrl = "https://mirror.arvancloud.ir/",
            downloadUrl = "https://mirror.arvancloud.ir/debian/ls-lR.gz",
            uploadUrl = "https://mirror.arvancloud.ir/",
        ),
    )

    fun defaultServerPreview(route: SpeedTestRoute): Pair<String, String> {
        val first = if (route == SpeedTestRoute.REAL_NET) realNetCandidates.first() else iranAccessCandidates.first()
        return first.displayName to first.host
    }

    suspend fun runTest(
        route: SpeedTestRoute,
        onProgress: (SpeedTestProgress) -> Unit,
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        val candidates = if (route == SpeedTestRoute.REAL_NET) realNetCandidates else iranAccessCandidates
        var serverName = candidates.first().displayName
        var serverHost = candidates.first().host

        onProgress(
            SpeedTestProgress(
                phase = SpeedTestPhase.SELECTING_SERVER,
                serverName = serverName,
                serverHost = serverHost,
                phaseProgress = 0.05f,
            )
        )

        // 1. Select best reachable server
        var selected: ServerCandidate? = null
        var edgePop: String? = null
        for (candidate in candidates) {
            if (!isActive) throw CancellationException()
            val found = runCatching {
                val req = Request.Builder()
                    .url(candidate.downloadUrl)
                    .head()
                    .header("User-Agent", "V2Camel/0.2.0")
                    .header("Cache-Control", "no-cache")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code < 400) {
                        val ray = resp.header("cf-ray")
                        if (!ray.isNullOrBlank() && ray.contains('-')) {
                            edgePop = ray.substringAfterLast('-').trim().uppercase()
                        }
                        true
                    } else false
                }
            }.getOrDefault(false)
            if (found) {
                selected = candidate
                break
            }
        }

        if (selected == null) {
            val err = SpeedTestProgress(
                phase = SpeedTestPhase.ERROR,
                serverName = serverName,
                serverHost = serverHost,
                errorMessage = if (route == SpeedTestRoute.REAL_NET) {
                    "Unable to reach RealNet speed test server. Check your connection or VPN."
                } else {
                    "Unable to reach IranAccess domestic mirror servers."
                },
            )
            onProgress(err)
            return@withContext err
        }

        serverName = if (edgePop.isNullOrBlank()) selected.displayName else "${selected.displayName} ($edgePop)"
        serverHost = selected.host

        // 2. Ping & Jitter (1 warm-up + 6 measured samples)
        onProgress(SpeedTestProgress(SpeedTestPhase.PING, serverName, serverHost, phaseProgress = 0.05f))
        val rttSamples = mutableListOf<Double>()
        val pingAttempts = 7
        for (i in 0 until pingAttempts) {
            if (!isActive) throw CancellationException()
            runCatching {
                val sep = if (selected.pingUrl.contains('?')) "&" else "?"
                val req = Request.Builder()
                    .url("${selected.pingUrl}${sep}_t=${System.nanoTime()}")
                    .header("User-Agent", "V2Camel/0.2.0")
                    .header("Cache-Control", "no-cache")
                    .build()
                val startNs = System.nanoTime()
                client.newCall(req).execute().use { resp ->
                    resp.body?.close()
                }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                if (i > 0) {
                    rttSamples.add(elapsedMs)
                    onProgress(
                        SpeedTestProgress(
                            phase = SpeedTestPhase.PING,
                            serverName = serverName,
                            serverHost = serverHost,
                            pingMs = round1(rttSamples.average()),
                            jitterMs = round1(computeJitter(rttSamples)),
                            phaseProgress = i.toFloat() / (pingAttempts - 1),
                        )
                    )
                }
            }
        }

        val finalPing = rttSamples.takeIf { it.isNotEmpty() }?.let { round1(it.average()) }
        val finalJitter = if (rttSamples.size >= 2) round1(computeJitter(rttSamples)) else 0.0

        // 3. Download (4 parallel streams, 8 seconds)
        val (dlAvg, dlPeak) = runDownloadPhase(
            client, selected.downloadUrl, serverName, serverHost, finalPing, finalJitter, onProgress
        )

        // 4. Upload (2 parallel streams, 7 seconds)
        val (ulAvg, ulPeak) = if (!selected.uploadUrl.isNullOrBlank()) {
            runUploadPhase(
                client, selected.uploadUrl, serverName, serverHost, finalPing, finalJitter, dlAvg, dlPeak, onProgress
            )
        } else null to null

        val completed = SpeedTestProgress(
            phase = SpeedTestPhase.COMPLETED,
            serverName = serverName,
            serverHost = serverHost,
            pingMs = finalPing,
            jitterMs = finalJitter,
            currentMbps = 0.0,
            downloadMbps = dlAvg,
            downloadPeakMbps = dlPeak,
            uploadMbps = ulAvg,
            uploadPeakMbps = ulPeak,
            phaseProgress = 1f,
        )
        onProgress(completed)
        completed
    }

    private suspend fun runDownloadPhase(
        client: OkHttpClient,
        downloadUrl: String,
        serverName: String,
        serverHost: String,
        pingMs: Double?,
        jitterMs: Double?,
        onProgress: (SpeedTestProgress) -> Unit,
    ): Pair<Double?, Double?> = coroutineScope {
        val durationMs = 8_000L
        val streamCount = 4
        val totalBytes = AtomicLong(0L)
        val startNs = System.nanoTime()
        var peakMbps = 0.0
        var smoothedMbps = 0.0

        onProgress(SpeedTestProgress(SpeedTestPhase.DOWNLOAD, serverName, serverHost, pingMs, jitterMs))

        withTimeoutOrNull(durationMs) {
            val reporter = launch {
                var prevBytes = 0L
                var prevSec = 0.0
                while (isActive) {
                    delay(110L)
                    val nowSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                    val curBytes = totalBytes.get()
                    val dt = nowSec - prevSec
                    if (dt > 0.03) {
                        val instMbps = ((curBytes - prevBytes) * 8.0) / (dt * 1_000_000.0)
                        smoothedMbps = if (smoothedMbps <= 0.01) instMbps else (smoothedMbps * 0.65 + instMbps * 0.35)
                        if (nowSec > 0.6 && smoothedMbps > peakMbps) peakMbps = smoothedMbps
                        val overallMbps = if (nowSec > 0.25) (curBytes * 8.0) / (nowSec * 1_000_000.0) else smoothedMbps
                        onProgress(
                            SpeedTestProgress(
                                phase = SpeedTestPhase.DOWNLOAD,
                                serverName = serverName,
                                serverHost = serverHost,
                                pingMs = pingMs,
                                jitterMs = jitterMs,
                                currentMbps = round2(smoothedMbps),
                                downloadMbps = round2(overallMbps),
                                downloadPeakMbps = round2(max(peakMbps, overallMbps)),
                                phaseProgress = (nowSec / (durationMs / 1000.0)).toFloat().coerceIn(0f, 1f),
                            )
                        )
                        prevBytes = curBytes
                        prevSec = nowSec
                    }
                }
            }

            val workers = List(streamCount) {
                async(Dispatchers.IO) {
                    val buf = ByteArray(65536)
                    while (isActive) {
                        try {
                            val sep = if (downloadUrl.contains('?')) "&" else "?"
                            val req = Request.Builder()
                                .url("$downloadUrl${sep}_r=${Random.nextLong()}")
                                .header("User-Agent", "V2Camel/0.2.0")
                                .header("Cache-Control", "no-cache")
                                .build()
                            client.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) return@async
                                val stream = resp.body?.byteStream() ?: return@async
                                while (isActive) {
                                    val n = stream.read(buf)
                                    if (n <= 0) break
                                    totalBytes.addAndGet(n.toLong())
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            delay(150L)
                        }
                    }
                }
            }
            workers.awaitAll()
            reporter.cancel()
        }

        val finalBytes = totalBytes.get()
        val elapsedSec = max(0.1, (System.nanoTime() - startNs) / 1_000_000_000.0)
        if (finalBytes <= 0L) return@coroutineScope null to null
        val avg = round2((finalBytes * 8.0) / (elapsedSec * 1_000_000.0))
        avg to round2(max(peakMbps, avg))
    }

    private suspend fun runUploadPhase(
        client: OkHttpClient,
        uploadUrl: String,
        serverName: String,
        serverHost: String,
        pingMs: Double?,
        jitterMs: Double?,
        dlAvg: Double?,
        dlPeak: Double?,
        onProgress: (SpeedTestProgress) -> Unit,
    ): Pair<Double?, Double?> = coroutineScope {
        val durationMs = 7_000L
        val streamCount = 2
        val payload = ByteArray(2 * 1024 * 1024).also { Random.nextBytes(it) }
        val totalBytes = AtomicLong(0L)
        val startNs = System.nanoTime()
        var peakMbps = 0.0
        var smoothedMbps = 0.0

        onProgress(
            SpeedTestProgress(
                phase = SpeedTestPhase.UPLOAD,
                serverName = serverName,
                serverHost = serverHost,
                pingMs = pingMs,
                jitterMs = jitterMs,
                downloadMbps = dlAvg,
                downloadPeakMbps = dlPeak,
            )
        )

        withTimeoutOrNull(durationMs) {
            val reporter = launch {
                var prevBytes = 0L
                var prevSec = 0.0
                while (isActive) {
                    delay(110L)
                    val nowSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                    val curBytes = totalBytes.get()
                    val dt = nowSec - prevSec
                    if (dt > 0.03) {
                        val instMbps = ((curBytes - prevBytes) * 8.0) / (dt * 1_000_000.0)
                        smoothedMbps = if (smoothedMbps <= 0.01) instMbps else (smoothedMbps * 0.65 + instMbps * 0.35)
                        if (nowSec > 0.6 && smoothedMbps > peakMbps) peakMbps = smoothedMbps
                        val overallMbps = if (nowSec > 0.25) (curBytes * 8.0) / (nowSec * 1_000_000.0) else smoothedMbps
                        onProgress(
                            SpeedTestProgress(
                                phase = SpeedTestPhase.UPLOAD,
                                serverName = serverName,
                                serverHost = serverHost,
                                pingMs = pingMs,
                                jitterMs = jitterMs,
                                currentMbps = round2(smoothedMbps),
                                downloadMbps = dlAvg,
                                downloadPeakMbps = dlPeak,
                                uploadMbps = round2(overallMbps),
                                uploadPeakMbps = round2(max(peakMbps, overallMbps)),
                                phaseProgress = (nowSec / (durationMs / 1000.0)).toFloat().coerceIn(0f, 1f),
                            )
                        )
                        prevBytes = curBytes
                        prevSec = nowSec
                    }
                }
            }

            val workers = List(streamCount) {
                async(Dispatchers.IO) {
                    while (isActive) {
                        try {
                            val sep = if (uploadUrl.contains('?')) "&" else "?"
                            val body = ProgressRequestBody(payload, { n -> totalBytes.addAndGet(n.toLong()) }) { isActive }
                            val req = Request.Builder()
                                .url("$uploadUrl${sep}_u=${Random.nextLong()}")
                                .post(body)
                                .header("User-Agent", "V2Camel/0.2.0")
                                .build()
                            client.newCall(req).execute().use { resp ->
                                if (resp.code == 405 || resp.code == 413) return@async
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            delay(150L)
                        }
                    }
                }
            }
            workers.awaitAll()
            reporter.cancel()
        }

        val finalBytes = totalBytes.get()
        val elapsedSec = max(0.1, (System.nanoTime() - startNs) / 1_000_000_000.0)
        if (finalBytes <= 0L) return@coroutineScope null to null
        val avg = round2((finalBytes * 8.0) / (elapsedSec * 1_000_000.0))
        avg to round2(max(peakMbps, avg))
    }

    private class ProgressRequestBody(
        private val data: ByteArray,
        private val onWritten: (Int) -> Unit,
        private val activeCheck: () -> Boolean,
    ) : RequestBody() {
        override fun contentType(): MediaType = "application/octet-stream".toMediaType()
        override fun contentLength(): Long = data.size.toLong()
        override fun writeTo(sink: BufferedSink) {
            val chunkSize = 32768
            var offset = 0
            while (offset < data.size && activeCheck()) {
                val count = min(chunkSize, data.size - offset)
                sink.write(data, offset, count)
                sink.flush()
                onWritten(count)
                offset += count
            }
        }
    }

    private fun computeJitter(samples: List<Double>): Double {
        if (samples.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until samples.size) {
            sum += abs(samples[i] - samples[i - 1])
        }
        return sum / (samples.size - 1)
    }

    private fun round1(v: Double): Double = round(v * 10.0) / 10.0
    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
