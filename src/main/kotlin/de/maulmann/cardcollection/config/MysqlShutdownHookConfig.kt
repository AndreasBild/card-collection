package de.maulmann.cardcollection.config

import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.SpringApplication
import org.springframework.boot.SpringApplicationShutdownHandlers
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Configuration
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Registers a Spring Boot shutdown handler that runs the local MySQL shutdown script
 * after the ApplicationContext (Tomcat, schedulers, JPA/Hibernate, HikariCP) has closed cleanly.
 *
 * Opt-in via `mysql.shutdown-on-exit.enabled=true` (enabled in IntelliJ IDEA's run config only).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "mysql.shutdown-on-exit", name = ["enabled"], havingValue = "true")
class MysqlShutdownHookConfig internal constructor(
    private val scriptPath: String,
    private val timeoutSeconds: Long,
    private val shutdownHandlers: SpringApplicationShutdownHandlers,
    private val outputConsumer: (String) -> Unit,
    private val errorConsumer: (String) -> Unit
) {

    @Autowired
    constructor(
        @Value("\${mysql.shutdown-on-exit.script-path:scripts/stop-mysql.sh}")
        scriptPath: String,
        @Value("\${mysql.shutdown-on-exit.timeout-seconds:30}")
        timeoutSeconds: Long
    ) : this(
        scriptPath = scriptPath,
        timeoutSeconds = timeoutSeconds,
        shutdownHandlers = SpringApplication.getShutdownHandlers(),
        outputConsumer = ::println,
        errorConsumer = { System.err.println(it) }
    )

    private val logger = LoggerFactory.getLogger(MysqlShutdownHookConfig::class.java)
    private var registeredHandler: Runnable? = null

    /** Registers the MySQL shutdown callback on SpringApplicationShutdownHandlers. */
    @PostConstruct
    fun registerShutdownHandler() {
        val handler = Runnable { executeShutdownScript() }
        registeredHandler = handler
        shutdownHandlers.add(handler)
        logger.info(
            "Registered post-context MySQL graceful shutdown handler (script: {}, timeout: {}s).",
            scriptPath,
            timeoutSeconds
        )
    }

    internal fun unregisterShutdownHandler() {
        registeredHandler?.let {
            shutdownHandlers.remove(it)
            registeredHandler = null
        }
    }

    internal fun executeShutdownScript(): Int {
        val script = File(scriptPath)
        if (!script.exists()) {
            errorConsumer("⚠ MySQL shutdown script not found at path: ${script.absolutePath}")
            return -1
        }

        return try {
            val process = ProcessBuilder("/bin/bash", script.absolutePath)
                .redirectErrorStream(true)
                .start()

            val outputBuffer = StringBuilder()
            val readerThread = Thread.ofVirtual().name("mysql-shutdown-io").start {
                process.inputStream.bufferedReader().use { reader ->
                    reader.forEachLine { line ->
                        outputBuffer.appendLine(line)
                    }
                }
            }

            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(1_000)
                errorConsumer("❌ MySQL shutdown script timed out after ${timeoutSeconds}s.")
                return -1
            }

            readerThread.join(2_000)
            val exitCode = process.exitValue()
            val trimmedOutput = outputBuffer.toString().trim()
            if (exitCode == 0) {
                if (trimmedOutput.isNotEmpty()) {
                    outputConsumer(trimmedOutput)
                }
            } else {
                val detail = if (trimmedOutput.isNotEmpty()) ": $trimmedOutput" else ""
                errorConsumer("❌ MySQL shutdown script failed with exit code $exitCode$detail")
            }
            exitCode
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            errorConsumer("❌ Interrupted while executing MySQL shutdown script: ${e.message}")
            -1
        } catch (e: Exception) {
            errorConsumer("❌ Exception while executing MySQL shutdown script: ${e.message}")
            -1
        }
    }
}
