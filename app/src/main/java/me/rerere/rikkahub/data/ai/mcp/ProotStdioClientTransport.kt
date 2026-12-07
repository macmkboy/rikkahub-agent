package me.rerere.rikkahub.data.ai.mcp

import android.util.Log
import io.modelcontextprotocol.kotlin.sdk.shared.AbstractTransport
import io.modelcontextprotocol.kotlin.sdk.shared.ReadBuffer
import io.modelcontextprotocol.kotlin.sdk.shared.TransportSendOptions
import io.modelcontextprotocol.kotlin.sdk.shared.serializeMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "ProotStdioTransport"
private const val READ_BUFFER_SIZE = 8192
private const val MAX_STDERR_TAIL_LINES = 32

/**
 * MCP [AbstractTransport] backed by a PRoot-contained Linux rootfs subprocess via stdin/stdout,
 * enabling stdio MCP servers (e.g. `repomix --mcp`, `uvx`, `npx`) inside RikkaHub without needing
 * localhost TCP port forwarding, Termux, or Shizuku.
 */
internal class ProotStdioClientTransport(
    private val label: String,
    private val startProcess: suspend () -> Process,
) : AbstractTransport() {

    private val started = AtomicBoolean(false)
    private val closing = AtomicBoolean(false)
    private val sendMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val readBuffer = ReadBuffer()
    private val stderrTail = ArrayDeque<String>(MAX_STDERR_TAIL_LINES)

    @Volatile
    private var process: Process? = null

    private var stdoutJob: Job? = null
    private var stderrJob: Job? = null

    override suspend fun start() {
        check(started.compareAndSet(false, true)) {
            "ProotStdioClientTransport '$label' already started"
        }
        val launched = withContext(Dispatchers.IO) { startProcess() }
        process = launched

        stderrJob = scope.launch {
            try {
                launched.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isNotBlank()) {
                            synchronized(stderrTail) {
                                if (stderrTail.size >= MAX_STDERR_TAIL_LINES) {
                                    stderrTail.removeFirst()
                                }
                                stderrTail.addLast(line)
                            }
                            Log.d(TAG, "[$label stderr] $line")
                        }
                    }
                }
            } catch (_: IOException) {
                // Stream closed during shutdown
            }
        }

        stdoutJob = scope.launch {
            val buf = ByteArray(READ_BUFFER_SIZE)
            try {
                launched.inputStream.use { stream ->
                    while (isActive) {
                        val read = stream.read(buf)
                        if (read == -1) break
                        if (read > 0) {
                            readBuffer.append(buf.copyOf(read))
                            drainMessages()
                        }
                    }
                }
                if (!closing.get()) {
                    stderrJob?.let { job ->
                        withTimeoutOrNull(300L) { job.join() }
                    }
                    val exitCode = runCatching {
                        launched.waitFor(300, TimeUnit.MILLISECONDS)
                        launched.exitValue()
                    }.getOrNull()
                    val stderrSummary = synchronized(stderrTail) {
                        stderrTail.takeLast(6).joinToString(" | ")
                    }
                    val detail = buildString {
                        append("Stdio MCP process '$label' exited")
                        if (exitCode != null) append(" (code=$exitCode)")
                        if (stderrSummary.isNotBlank()) append(": $stderrSummary")
                    }
                    invokeOnErrorCallback(IOException(detail))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!closing.get()) {
                    Log.w(TAG, "Stdio stdout loop error for $label", e)
                    invokeOnErrorCallback(e)
                }
            } finally {
                invokeOnCloseCallback()
            }
        }
    }

    private suspend fun drainMessages() {
        while (true) {
            val message = try {
                readBuffer.readMessage() ?: break
            } catch (e: Throwable) {
                invokeOnErrorCallback(e)
                break
            }
            try {
                _onMessage.invoke(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                invokeOnErrorCallback(e)
            }
        }
    }

    override suspend fun send(message: JSONRPCMessage, options: TransportSendOptions?) {
        val activeProcess = process ?: throw IOException("Stdio process '$label' is not running")
        if (closing.get()) throw IOException("Stdio transport '$label' is closed")
        val payload = serializeMessage(message).toByteArray(Charsets.UTF_8)
        withContext(Dispatchers.IO) {
            sendMutex.withLock {
                if (closing.get()) throw IOException("Stdio transport '$label' is closed")
                try {
                    val out = activeProcess.outputStream
                    out.write(payload)
                    out.flush()
                } catch (e: IOException) {
                    invokeOnErrorCallback(e)
                    throw e
                }
            }
        }
    }

    override suspend fun close() {
        if (!closing.compareAndSet(false, true)) return
        withContext(NonCancellable + Dispatchers.IO) {
            val proc = process
            process = null
            stdoutJob?.cancel()
            stderrJob?.cancel()
            readBuffer.clear()
            if (proc != null) {
                runCatching { proc.outputStream.close() }
                runCatching { proc.inputStream.close() }
                runCatching { proc.errorStream.close() }
                runCatching {
                    proc.destroy()
                    if (proc.isAlive) {
                        delay(200L)
                        if (proc.isAlive) proc.destroyForcibly()
                    }
                }
            }
            scope.cancel()
            invokeOnCloseCallback()
        }
    }
}
