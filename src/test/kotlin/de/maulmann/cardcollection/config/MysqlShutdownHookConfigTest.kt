package de.maulmann.cardcollection.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.boot.SpringApplicationShutdownHandlers
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.core.env.MapPropertySource
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MysqlShutdownHookConfigTest {

    private class RecordingShutdownHandlers : SpringApplicationShutdownHandlers {
        val handlers = mutableListOf<Runnable>()

        override fun add(action: Runnable) {
            handlers.add(action)
        }

        override fun remove(action: Runnable) {
            handlers.remove(action)
        }
    }

    @Test
    fun `registerShutdownHandler registers callback that executes shutdown script successfully`(@TempDir tempDir: Path) {
        val marker = tempDir.resolve("stopped.marker").toFile()
        val script = tempDir.resolve("stop-mysql.sh").toFile().apply {
            writeText(
                """
                #!/usr/bin/env bash
                set -euo pipefail
                touch "${marker.absolutePath}"
                echo "✔ Mock MySQL stopped gracefully"
                """.trimIndent()
            )
            setExecutable(true)
        }

        val handlers = RecordingShutdownHandlers()
        val stdoutMessages = mutableListOf<String>()
        val stderrMessages = mutableListOf<String>()

        val config = MysqlShutdownHookConfig(
            scriptPath = script.absolutePath,
            timeoutSeconds = 10,
            shutdownHandlers = handlers,
            outputConsumer = { stdoutMessages.add(it) },
            errorConsumer = { stderrMessages.add(it) }
        )

        config.registerShutdownHandler()
        assertEquals(1, handlers.handlers.size)

        handlers.handlers.single().run()

        assertTrue(marker.exists(), "Expected shutdown script to create marker file")
        assertThat(stdoutMessages).containsExactly("✔ Mock MySQL stopped gracefully")
        assertThat(stderrMessages).isEmpty()

        config.unregisterShutdownHandler()
        assertThat(handlers.handlers).isEmpty()
    }

    @Test
    fun `executeShutdownScript returns -1 and logs error when script does not exist`(@TempDir tempDir: Path) {
        val missingScript = tempDir.resolve("missing-stop-mysql.sh").toFile()
        val stderrMessages = mutableListOf<String>()

        val config = MysqlShutdownHookConfig(
            scriptPath = missingScript.absolutePath,
            timeoutSeconds = 5,
            shutdownHandlers = RecordingShutdownHandlers(),
            outputConsumer = {},
            errorConsumer = { stderrMessages.add(it) }
        )

        val exitCode = config.executeShutdownScript()

        assertEquals(-1, exitCode)
        assertThat(stderrMessages).singleElement().asString().contains("not found at path")
    }

    @Test
    fun `executeShutdownScript returns non-zero exit code without throwing when script fails`(@TempDir tempDir: Path) {
        val failingScript = tempDir.resolve("fail-stop.sh").toFile().apply {
            writeText(
                """
                #!/usr/bin/env bash
                echo "simulated failure"
                exit 2
                """.trimIndent()
            )
            setExecutable(true)
        }
        val stdoutMessages = mutableListOf<String>()
        val stderrMessages = mutableListOf<String>()

        val config = MysqlShutdownHookConfig(
            scriptPath = failingScript.absolutePath,
            timeoutSeconds = 5,
            shutdownHandlers = RecordingShutdownHandlers(),
            outputConsumer = { stdoutMessages.add(it) },
            errorConsumer = { stderrMessages.add(it) }
        )

        val exitCode = config.executeShutdownScript()

        assertEquals(2, exitCode)
        assertThat(stdoutMessages).isEmpty()
        assertThat(stderrMessages).singleElement().asString().contains("failed with exit code 2", "simulated failure")
    }

    @Test
    fun `executeShutdownScript forcibly stops script and returns -1 on timeout`(@TempDir tempDir: Path) {
        val slowScript = tempDir.resolve("slow-stop.sh").toFile().apply {
            writeText(
                """
                #!/usr/bin/env bash
                sleep 10
                """.trimIndent()
            )
            setExecutable(true)
        }
        val stderrMessages = mutableListOf<String>()

        val config = MysqlShutdownHookConfig(
            scriptPath = slowScript.absolutePath,
            timeoutSeconds = 1,
            shutdownHandlers = RecordingShutdownHandlers(),
            outputConsumer = {},
            errorConsumer = { stderrMessages.add(it) }
        )

        val exitCode = config.executeShutdownScript()

        assertEquals(-1, exitCode)
        assertThat(stderrMessages).singleElement().asString().contains("timed out after 1s")
    }

    @Test
    fun `configuration bean is opt-in and inactive by default`(@TempDir tempDir: Path) {
        val contextRunner = ApplicationContextRunner()
            .withUserConfiguration(MysqlShutdownHookConfig::class.java)

        contextRunner.run { context ->
            assertThat(context).hasNotFailed()
            assertThat(context).doesNotHaveBean(MysqlShutdownHookConfig::class.java)
        }

        contextRunner
            .withPropertyValues("mysql.shutdown-on-exit.enabled=false")
            .run { context ->
                assertThat(context).hasNotFailed()
                assertThat(context).doesNotHaveBean(MysqlShutdownHookConfig::class.java)
            }

        val dummyScript = tempDir.resolve("no-op-stop.sh").toAbsolutePath().toString()
        contextRunner
            .withPropertyValues(
                "mysql.shutdown-on-exit.enabled=true",
                "mysql.shutdown-on-exit.script-path=$dummyScript"
            )
            .run { context ->
                assertThat(context).hasNotFailed()
                assertThat(context).hasSingleBean(MysqlShutdownHookConfig::class.java)
                val config = context.getBean(MysqlShutdownHookConfig::class.java)
                // Always unregister so JVM shutdown of the test suite never runs a live handler.
                config.unregisterShutdownHandler()
            }

        val fullConfigContext = AnnotationConfigApplicationContext()
        try {
            fullConfigContext.environment.propertySources.addFirst(
                MapPropertySource(
                    "testProps",
                    mapOf(
                        "mysql.shutdown-on-exit.enabled" to "true",
                        "mysql.shutdown-on-exit.script-path" to dummyScript
                    )
                )
            )
            fullConfigContext.register(MysqlShutdownHookConfig::class.java)
            fullConfigContext.refresh()

            val config = fullConfigContext.getBean(MysqlShutdownHookConfig::class.java)
            assertThat(config).isNotNull()
        } finally {
            fullConfigContext.getBeanProvider(MysqlShutdownHookConfig::class.java).ifAvailable {
                it.unregisterShutdownHandler()
            }
            fullConfigContext.close()
        }
    }
}
