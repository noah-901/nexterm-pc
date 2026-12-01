package com.nexterm

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Windows side of the old Shizuku feature.
 *
 * Shizuku gave the Android app an elevated (adb / root) shell. The Windows equivalent is Administrator rights through UAC:
 *   - "admin on"   restarts NexTerm elevated (one UAC prompt), after which every command runs as Administrator
 *   - "admin off"  restarts NexTerm with normal rights
 *   - "admin run"  runs ONE command elevated (UAC prompt) and shows its output, without restarting
 * The shell itself is PowerShell by default; "shell cmd|pwsh|wsl|ps" switches it.
 */
object Sys {
    val windows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows", true)
    val osName: String get() = System.getProperty("os.name").orEmpty() + " " + System.getProperty("os.version").orEmpty()
    val arch: String get() = System.getProperty("os.arch").orEmpty()
    val user: String get() = System.getProperty("user.name").orEmpty()
    val home: String get() = System.getProperty("user.home").orEmpty()
    val host: String by lazy {
        System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() }
            ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull() ?: "pc"
    }

    @Volatile var elevated = false

    val SHELLS = listOf("ps", "pwsh", "cmd", "wsl")

    /** argument list that runs [cmd] in the chosen shell, output as UTF-8 */
    fun shellArgs(kind: String, cmd: String): List<String> {
        if (!windows) return listOf("sh", "-c", cmd)
        return when (kind) {
            "cmd" -> listOf("cmd.exe", "/d", "/c", "chcp 65001>nul & $cmd")
            "wsl" -> listOf("wsl.exe", "-e", "sh", "-c", cmd)
            "pwsh" -> listOf("pwsh.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", PS_UTF8 + cmd)
            else -> listOf("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", PS_UTF8 + cmd)
        }
    }
    private const val PS_UTF8 = "\$OutputEncoding = [Console]::OutputEncoding = [System.Text.UTF8Encoding]::new(\$false); "

    /** starts a command in the shell; stderr is merged into stdout; stdin is closed so nothing waits for input */
    fun start(kind: String, cmd: String, dir: String): Process {
        val pb = ProcessBuilder(shellArgs(kind, cmd)).redirectErrorStream(true)
        val d = File(dir); if (d.isDirectory) pb.directory(d)
        val p = pb.start()
        runCatching { p.outputStream.close() }
        return p
    }

    /** runs a short command and returns its text (used for system queries); null on failure or timeout */
    fun capture(args: List<String>, timeoutSec: Long = 10): String? = try {
        val p = ProcessBuilder(args).redirectErrorStream(true).start()
        runCatching { p.outputStream.close() }
        val out = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) { p.destroyForcibly(); null } else out
    } catch (e: Throwable) { null }

    fun powershell(script: String, timeoutSec: Long = 15): String? =
        capture(listOf("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", script), timeoutSec)

    /** true when this process is running as Administrator (high integrity level) */
    fun detectElevated(): Boolean {
        if (!windows) return System.getProperty("user.name") == "root"
        // S-1-16-12288 is the "High Mandatory Level" group, present only in an elevated token (same on every Windows language)
        return capture(listOf("whoami.exe", "/groups"), 8)?.contains("S-1-16-12288") == true
    }

    /** path of the installed NexTerm.exe, or null when started some other way (for example from Gradle) */
    fun exePath(): String? {
        System.getProperty("jpackage.app-path")?.takeIf { File(it).isFile }?.let { return it }
        return ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith("NexTerm.exe", true) }
    }

    /**
     * Starts a fresh copy of NexTerm with or without Administrator rights. Returns null when the new copy was started
     * (the caller should then exit), or an error text. The UAC prompt appears here for elevate = true.
     */
    fun relaunch(elevate: Boolean): String? {
        if (!windows) return "admin mode is for Windows"
        val exe = exePath() ?: return "restart only works from the installed NexTerm.exe (not when started from Gradle)"
        return try {
            if (elevate) {
                val q = exe.replace("'", "''")
                val p = ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command",
                    "Start-Process -FilePath '$q' -ArgumentList '--no-auto-elevate' -Verb RunAs").redirectErrorStream(true).start()
                runCatching { p.outputStream.close() }
                p.inputStream.bufferedReader().readText()   // returns once the UAC prompt is answered
                if (p.waitFor() != 0) "administrator rights were declined or the prompt was closed" else null
            } else {
                ProcessBuilder("explorer.exe", exe).start()   // explorer starts it with the normal, unelevated token
                null
            }
        } catch (e: Throwable) { e.message ?: e.javaClass.simpleName }
    }

    /** runs one PowerShell command as Administrator (UAC prompt) and returns what it printed */
    fun runElevatedOnce(cmd: String, dir: String): String {
        if (!windows) return "admin run is for Windows"
        val out = File.createTempFile("nexterm_admin_", ".txt")
        try {
            val tmp = out.path.replace("'", "''")
            val d = dir.replace("'", "''")
            val script = "Set-Location -LiteralPath '$d'; & { $cmd } *>&1 | Out-String -Width 200 | Set-Content -LiteralPath '$tmp' -Encoding UTF8"
            val b64 = java.util.Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
            val p = ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command",
                "Start-Process powershell.exe -Verb RunAs -Wait -WindowStyle Hidden -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-EncodedCommand','$b64'")
                .redirectErrorStream(true).start()
            runCatching { p.outputStream.close() }
            val msg = p.inputStream.bufferedReader().readText().trim()
            val code = p.waitFor()
            if (code != 0) return "administrator rights were declined or the prompt was closed" + (if (msg.isNotEmpty()) "\n" + msg.take(300) else "")
            return out.readText(Charsets.UTF_8).trimStart('﻿').trimEnd().ifEmpty { "(no output)" }
        } finally { runCatching { out.delete() } }
    }
}
