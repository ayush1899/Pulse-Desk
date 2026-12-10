package com.pulsedesk.monitor

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.net.TrafficStats
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Live health sample of this phone, shaped like the PulseDesk PC snapshot
 * so the same dashboard can render it.
 */
class PhoneMetrics(context: Context) {
    private val appContext = context.applicationContext
    private val activityManager = appContext.getSystemService(ActivityManager::class.java)
    private val lock = Any()

    private var prevCpuTotal = 0L
    private var prevCpuIdle = 0L
    private var prevCoreTotals = LongArray(0)
    private var prevCoreIdles = LongArray(0)
    private var prevDiskRead = 0L
    private var prevDiskWrite = 0L
    private var prevDiskReadOps = 0L
    private var prevDiskWriteOps = 0L
    private var prevNetRx = TrafficStats.getTotalRxBytes()
    private var prevNetTx = TrafficStats.getTotalTxBytes()
    private var prevNetRxPackets = TrafficStats.getTotalRxPackets()
    private var prevNetTxPackets = TrafficStats.getTotalTxPackets()
    private var prevAt = SystemClock.elapsedRealtime()
    private var cpuReadable = true

    private val procTicks = HashMap<Int, Long>()
    private val pidToPackage = HashMap<Int, String>()
    private val foregroundPackages = HashSet<String>()
    private var processes = JSONArray()
    private var processCount = 0
    private var lastCpuPercent = 0.0
    private var lastPerCore = JSONArray()
    private var cpuSampleCount = 0

    private val history = ArrayDeque<JSONObject>()

    fun snapshotJson(): String = synchronized(lock) { collect().toString() }

    fun historyJson(limit: Int): String = synchronized(lock) {
        val arr = JSONArray()
        val start = max(0, history.size - limit)
        history.forEachIndexed { index, point ->
            if (index >= start) arr.put(point)
        }
        arr.toString()
    }

    fun systemJson(): String {
        val bootSeconds = (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 1000.0
        val uptime = SystemClock.elapsedRealtime() / 1000.0
        val processor = readCpuHardware()
        return JSONObject()
            .put("hostname", deviceName())
            .put("platform", "Android")
            .put("platform_release", Build.VERSION.RELEASE ?: "")
            .put("platform_version", Build.DISPLAY ?: "")
            .put("architecture", Build.SUPPORTED_ABIS.firstOrNull() ?: Build.CPU_ABI)
            .put("processor", processor)
            .put("boot_time", bootSeconds)
            .put("uptime_seconds", uptime)
            .put("python_version", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            .put("users", JSONArray().put("phone owner"))
            .put("publisher", "Jarvis Web Technologies")
            .put("founder", "Ayush Ranjan Srivastava")
            .put("app_version", BuildConfig.VERSION_NAME)
            .toString()
    }

    fun processesJson(limit: Int, sortBy: String): String = synchronized(lock) {
        if (processes.length() == 0) {
            refreshProcesses(memTotalBytes())
        }
        val rows = mutableListOf<JSONObject>()
        for (i in 0 until processes.length()) {
            rows.add(processes.getJSONObject(i))
        }
        rows.sortWith(
            when (sortBy) {
                "memory" -> compareByDescending { it.optDouble("memory_percent") }
                "name" -> compareBy { it.optString("name").lowercase() }
                "pid" -> compareBy { it.optInt("pid") }
                else -> compareByDescending<JSONObject> { it.optDouble("cpu_percent") }
                    .thenByDescending { it.optDouble("memory_percent") }
            },
        )
        val arr = JSONArray()
        rows.take(limit).forEach { arr.put(it) }
        arr.toString()
    }

    fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(AppOpsManager::class.java) ?: return false
        return try {
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    appContext.packageName,
                )
            } else {
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    appContext.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun killProcess(pid: Int): JSONObject {
        if (pid == android.os.Process.myPid()) {
            return action(false, "PulseDesk will not stop itself.")
        }
        val pkg = synchronized(lock) { pidToPackage[pid] }
        if (pkg.isNullOrBlank()) {
            return action(false, "That entry is a system task. Android does not let apps close it.")
        }
        if (pkg == appContext.packageName) {
            return action(false, "PulseDesk will not stop itself.")
        }
        val label = appLabel(pkg)
        return try {
            activityManager.killBackgroundProcesses(pkg)
            val onScreen = synchronized(lock) { pkg in foregroundPackages }
            if (onScreen) {
                openAppSettings(pkg)
                JSONObject()
                    .put("success", true)
                    .put(
                        "message",
                        "$label is on screen, so Android opened its system page. Tap Force stop there.",
                    )
                    .put("details", JSONObject().put("package_name", pkg).put("open_settings", true))
            } else {
                JSONObject()
                    .put("success", true)
                    .put("message", "Stopped background work for $label.")
                    .put("details", JSONObject().put("package_name", pkg).put("open_settings", false))
            }
        } catch (err: Exception) {
            openAppSettings(pkg)
            action(false, "Could not stop $label directly. Use Force stop on the system page.")
        }
    }

    private fun collect(): JSONObject {
        val nowMs = SystemClock.elapsedRealtime()
        val elapsed = max(0.2, (nowMs - prevAt) / 1000.0)
        val now = System.currentTimeMillis() / 1000.0

        val cpu = sampleCpu()
        val memory = readMemory()
        val disks = readDisks()
        val diskIo = readDiskIo(elapsed)
        val network = readNetwork(elapsed)
        val interfaces = readInterfaces()
        val battery = readBattery()
        refreshProcesses(memory.optLong("total"))
        val top = topProcesses(8)
        val insights = buildInsights(cpu, memory, disks, battery, top, network)
        val score = insights.second

        prevAt = nowMs

        val snapshot = JSONObject()
            .put("timestamp", now)
            .put("cpu", cpu)
            .put("memory", memory)
            .put("disks", disks)
            .put("disk_io", diskIo)
            .put("network", network)
            .put("interfaces", interfaces)
            .put("battery", battery)
            .put("process_count", processCount)
            .put("health_score", score)
            .put("insights", insights.first)

        val point = JSONObject()
            .put("timestamp", now)
            .put("cpu_percent", cpu.optDouble("percent"))
            .put("memory_percent", memory.optDouble("percent"))
            .put("swap_percent", memory.optDouble("swap_percent"))
            .put("disk_read_bps", diskIo.optDouble("read_bytes_per_sec"))
            .put("disk_write_bps", diskIo.optDouble("write_bytes_per_sec"))
            .put("net_sent_bps", network.optDouble("bytes_sent_per_sec"))
            .put("net_recv_bps", network.optDouble("bytes_recv_per_sec"))
        history.addLast(point)
        while (history.size > 120) history.removeFirst()
        return snapshot
    }

    private fun sampleCpu(): JSONObject {
        val logical = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val lines = readLines("/proc/stat")
        val aggregate = lines.firstOrNull { it.startsWith("cpu ") }
        if (aggregate == null) {
            cpuReadable = false
            lastCpuPercent = loadPercent(logical)
            lastPerCore = JSONArray()
        } else {
            val overall = cpuTimes(aggregate)
            val total = overall.sum()
            val idle = overall.getOrElse(3) { 0L } + overall.getOrElse(4) { 0L }
            val haveBaseline = prevCpuTotal > 0L && total > prevCpuTotal
            val measured = if (haveBaseline) percentOf(total - prevCpuTotal, idle - prevCpuIdle) else 0.0
            prevCpuTotal = total
            prevCpuIdle = idle
            cpuSampleCount += 1

            val cores = lines.filter { it.startsWith("cpu") && it.length > 3 && it[3].isDigit() }
            val perCore = JSONArray()
            if (prevCoreTotals.size != cores.size) {
                prevCoreTotals = LongArray(cores.size)
                prevCoreIdles = LongArray(cores.size)
            }
            cores.forEachIndexed { index, line ->
                val times = cpuTimes(line)
                val coreTotal = times.sum()
                val coreIdle = times.getOrElse(3) { 0L } + times.getOrElse(4) { 0L }
                val corePercent = if (prevCoreTotals[index] > 0L && coreTotal > prevCoreTotals[index]) {
                    percentOf(coreTotal - prevCoreTotals[index], coreIdle - prevCoreIdles[index])
                } else {
                    0.0
                }
                perCore.put(corePercent)
                prevCoreTotals[index] = coreTotal
                prevCoreIdles[index] = coreIdle
            }
            val statIsLive = haveBaseline
            lastCpuPercent = if (statIsLive || cpuSampleCount < 3) measured else loadPercent(logical)
            cpuReadable = statIsLive || lastCpuPercent > 0.0 || cpuSampleCount < 3
            lastPerCore = if (statIsLive) perCore else JSONArray()
        }
        val coreCount = if (lastPerCore.length() > 0) lastPerCore.length() else logical
        return JSONObject()
            .put("percent", lastCpuPercent)
            .put("per_core", lastPerCore)
            .put("frequency_mhz", readFrequencyMhz())
            .put("count_logical", coreCount)
            .put("count_physical", physicalCoreCount())
            .put("load_avg", readLoadAvg())
    }

    private fun readMemory(): JSONObject {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        val total = if (info.totalMem > 0) info.totalMem else memTotalBytes()
        val available = info.availMem
        val used = max(0L, total - available)
        val percent = if (total > 0) used * 100.0 / total else 0.0
        val meminfo = readMemInfo()
        val swapTotal = meminfo["SwapTotal"] ?: 0L
        val swapFree = meminfo["SwapFree"] ?: 0L
        val swapUsed = max(0L, swapTotal - swapFree)
        val swapPercent = if (swapTotal > 0) swapUsed * 100.0 / swapTotal else 0.0
        return JSONObject()
            .put("total", total)
            .put("available", available)
            .put("used", used)
            .put("percent", round1(percent))
            .put("swap_total", swapTotal)
            .put("swap_used", swapUsed)
            .put("swap_percent", round1(swapPercent))
    }

    private fun readDisks(): JSONArray {
        val arr = JSONArray()
        val seen = HashSet<Long>()
        fun add(path: File, name: String) {
            if (!path.exists()) return
            try {
                val stat = StatFs(path.absolutePath)
                val total = stat.blockCountLong * stat.blockSizeLong
                if (total <= 0L || !seen.add(total)) return
                val free = stat.availableBlocksLong * stat.blockSizeLong
                val used = max(0L, total - free)
                arr.put(
                    JSONObject()
                        .put("device", name)
                        .put("mountpoint", path.absolutePath)
                        .put("fstype", "android")
                        .put("total", total)
                        .put("used", used)
                        .put("free", free)
                        .put("percent", round1(if (total > 0) used * 100.0 / total else 0.0)),
                )
            } catch (_: Exception) {
            }
        }
        add(Environment.getDataDirectory(), "Internal storage")
        add(Environment.getExternalStorageDirectory(), "Shared storage")
        return arr
    }

    private fun readDiskIo(elapsed: Double): JSONObject {
        var readSectors = 0L
        var writeSectors = 0L
        var readOps = 0L
        var writeOps = 0L
        readLines("/proc/diskstats").forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 10) return@forEach
            val name = parts[2]
            if (!isWholeDisk(name)) return@forEach
            readOps += parts[3].toLongOrNull() ?: 0L
            readSectors += parts[5].toLongOrNull() ?: 0L
            writeOps += parts[7].toLongOrNull() ?: 0L
            writeSectors += parts[9].toLongOrNull() ?: 0L
        }
        val readBytes = readSectors * 512
        val writeBytes = writeSectors * 512
        val readBps = if (prevDiskRead > 0) max(0.0, (readBytes - prevDiskRead) / elapsed) else 0.0
        val writeBps = if (prevDiskWrite > 0) max(0.0, (writeBytes - prevDiskWrite) / elapsed) else 0.0
        prevDiskRead = readBytes
        prevDiskWrite = writeBytes
        val result = JSONObject()
            .put("read_bytes", readBytes)
            .put("write_bytes", writeBytes)
            .put("read_count", readOps)
            .put("write_count", writeOps)
            .put("read_bytes_per_sec", round1(readBps))
            .put("write_bytes_per_sec", round1(writeBps))
        prevDiskReadOps = readOps
        prevDiskWriteOps = writeOps
        return result
    }

    private fun readNetwork(elapsed: Double): JSONObject {
        val rx = TrafficStats.getTotalRxBytes().let { if (it < 0) 0L else it }
        val tx = TrafficStats.getTotalTxBytes().let { if (it < 0) 0L else it }
        val rxPackets = TrafficStats.getTotalRxPackets().let { if (it < 0) 0L else it }
        val txPackets = TrafficStats.getTotalTxPackets().let { if (it < 0) 0L else it }
        val errs = readNetErrors()
        val sentBps = if (prevNetTx >= 0) max(0.0, (tx - prevNetTx) / elapsed) else 0.0
        val recvBps = if (prevNetRx >= 0) max(0.0, (rx - prevNetRx) / elapsed) else 0.0
        prevNetRx = rx
        prevNetTx = tx
        prevNetRxPackets = rxPackets
        prevNetTxPackets = txPackets
        return JSONObject()
            .put("bytes_sent", tx)
            .put("bytes_recv", rx)
            .put("packets_sent", txPackets)
            .put("packets_recv", rxPackets)
            .put("errin", errs[0])
            .put("errout", errs[1])
            .put("dropin", errs[2])
            .put("dropout", errs[3])
            .put("bytes_sent_per_sec", round1(sentBps))
            .put("bytes_recv_per_sec", round1(recvBps))
    }

    private fun readInterfaces(): JSONArray {
        val arr = JSONArray()
        val seen = HashSet<String>()
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
        cm.allNetworks.forEach { network ->
            val link = cm.getLinkProperties(network) ?: return@forEach
            val caps = cm.getNetworkCapabilities(network)
            val name = link.interfaceName ?: return@forEach
            if (!seen.add(name)) return@forEach
            val addresses = JSONArray()
            link.linkAddresses.forEach { address ->
                val host = address.address
                if (host is Inet4Address && !host.isLoopbackAddress) {
                    addresses.put(host.hostAddress)
                }
            }
            val speed = if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                wifiLinkMbps()
            } else {
                null
            }
            arr.put(
                JSONObject()
                    .put("name", name)
                    .put("is_up", caps != null)
                    .put("speed_mbps", speed ?: JSONObject.NULL)
                    .put("addresses", addresses),
            )
        }
        if (arr.length() == 0) {
            arr.put(
                JSONObject()
                    .put("name", "phone")
                    .put("is_up", false)
                    .put("speed_mbps", JSONObject.NULL)
                    .put("addresses", JSONArray()),
            )
        }
        return arr
    }

    private fun readBattery(): JSONObject {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = if (Build.VERSION.SDK_INT >= 33) {
            appContext.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(null, filter)
        }
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100.0 / scale else null
        val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val secs = if (Build.VERSION.SDK_INT >= 28) {
            val manager = appContext.getSystemService(BatteryManager::class.java)
            val remaining = manager.computeChargeTimeRemaining()
            if (remaining > 0) (remaining / 1000).toInt() else null
        } else {
            null
        }
        return JSONObject()
            .put("percent", percent?.let { round1(it) } ?: JSONObject.NULL)
            .put("plugged_in", plugged)
            .put("power_plugged", plugged)
            .put("secs_left", secs ?: JSONObject.NULL)
            .put("temperature_c", batteryTempC(sticky))
    }

    private fun refreshProcesses(totalMem: Long) {
        val now = System.currentTimeMillis()
        val windowMs = 90_000L
        val foregroundMs = HashMap<String, Long>()
        val onScreen = HashSet<String>()
        if (hasUsageAccess()) {
            readForeground(now - windowMs, now, foregroundMs, onScreen)
        }
        val recent = recentUsage(now)
        val pids = pidsByPackage()
        val rows = JSONArray()
        val nextMap = HashMap<Int, String>()
        val seen = HashSet<String>()

        fun add(pkg: String, lastUsed: Long) {
            if (!seen.add(pkg) || pkg == "android" || pkg.startsWith("com.android.systemui")) return
            val realPid = pids[pkg] ?: 0
            val id = if (realPid > 0) realPid else syntheticPid(pkg, nextMap)
            nextMap[id] = pkg
            val procCpu = processCpuPercent(realPid)
            val screenShare = round1(min(100.0, (foregroundMs[pkg] ?: 0L) * 100.0 / windowMs))
            val cpu = if (procCpu > 0.0) procCpu else screenShare
            val rss = processRss(realPid)
            val memPercent = if (totalMem > 0 && rss > 0) rss * 100.0 / totalMem else 0.0
            val status = when {
                pkg in onScreen -> "on screen"
                lastUsed > now - 10 * 60_000 -> "recent"
                else -> "background"
            }
            rows.put(
                JSONObject()
                    .put("pid", id)
                    .put("name", appLabel(pkg))
                    .put("username", if (pkg == appContext.packageName) "this app" else "app")
                    .put("status", status)
                    .put("cpu_percent", cpu)
                    .put("memory_percent", round1(memPercent))
                    .put("memory_rss", rss)
                    .put("create_time", if (lastUsed > 0) lastUsed / 1000.0 else JSONObject.NULL)
                    .put("num_threads", if (realPid > 0) threadCount(realPid) else JSONObject.NULL)
                    .put("cmdline", pkg),
            )
        }

        foregroundMs.keys.forEach { add(it, recent[it] ?: now) }
        recent.entries.sortedByDescending { it.value }.take(80).forEach { (pkg, used) ->
            if (used >= now - 12 * 60 * 60_000) add(pkg, used)
        }
        pids.keys.forEach { add(it, recent[it] ?: 0L) }

        foregroundPackages.clear()
        foregroundPackages.addAll(onScreen)
        pidToPackage.clear()
        pidToPackage.putAll(nextMap)
        storedCpuTotal = prevCpuTotal
        processCount = rows.length()
        processes = rows
    }

    private fun readForeground(
        start: Long,
        end: Long,
        foregroundMs: HashMap<String, Long>,
        onScreen: HashSet<String>,
    ) {
        val usage = appContext.getSystemService(UsageStatsManager::class.java) ?: return
        val events = usage.queryEvents(start, end)
        val event = UsageEvents.Event()
        val openedAt = HashMap<String, Long>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val type = event.eventType
            val toForeground = type == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                (Build.VERSION.SDK_INT >= 29 && type == UsageEvents.Event.ACTIVITY_RESUMED)
            val toBackground = type == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                (Build.VERSION.SDK_INT >= 29 && type == UsageEvents.Event.ACTIVITY_PAUSED)
            if (toForeground) {
                openedAt[pkg] = event.timeStamp
            } else if (toBackground) {
                val began = openedAt.remove(pkg) ?: start
                foregroundMs[pkg] = (foregroundMs[pkg] ?: 0L) + (event.timeStamp - began).coerceAtLeast(0L)
            }
        }
        openedAt.forEach { (pkg, began) ->
            foregroundMs[pkg] = (foregroundMs[pkg] ?: 0L) + (end - began).coerceAtLeast(0L)
            onScreen.add(pkg)
        }
    }

    private fun recentUsage(now: Long): Map<String, Long> {
        if (!hasUsageAccess()) return emptyMap()
        val usage = appContext.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val stats = usage.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24 * 60 * 60_000, now)
        val latest = HashMap<String, Long>()
        stats.forEach { item ->
            val pkg = item.packageName ?: return@forEach
            val used = item.lastTimeUsed
            if (used > (latest[pkg] ?: 0L)) latest[pkg] = used
        }
        return latest
    }

    private fun pidsByPackage(): Map<String, Int> {
        val map = HashMap<String, Int>()
        val running = activityManager.runningAppProcesses ?: emptyList()
        running.forEach { info ->
            val names = mutableListOf(info.processName.substringBefore(':'))
            info.pkgList?.forEach { names.add(it) }
            names.forEach { name ->
                if (name.isNotBlank()) map[name] = info.pid
            }
        }
        readPsPackages().forEach { (pkg, pid) -> map.putIfAbsent(pkg, pid) }
        return map
    }

    private fun readPsPackages(): List<Pair<String, Int>> {
        return try {
            val process = ProcessBuilder("ps", "-A").redirectErrorStream(true).start()
            val finished = process.waitFor(1500, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroy()
                return emptyList()
            }
            process.inputStream.bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size < 2) return@mapNotNull null
                    val pid = parts.firstOrNull { it.toIntOrNull() != null }?.toIntOrNull() ?: return@mapNotNull null
                    val name = parts.last()
                    val pkg = name.substringBefore(':')
                    if (!pkg.contains('.')) return@mapNotNull null
                    pkg to pid
                }.toList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun processCpuPercent(pid: Int): Double {
        if (pid <= 0) return 0.0
        val parsed = readText("/proc/$pid/stat")?.let { parseStat(it) } ?: return 0.0
        val ticks = parsed.utime + parsed.stime
        val prev = procTicks[pid]
        procTicks[pid] = ticks
        if (prev == null || storedCpuTotal <= 0L || prevCpuTotal <= storedCpuTotal) return 0.0
        val deltaProc = max(0.0, (ticks - prev).toDouble())
        val deltaAll = (prevCpuTotal - storedCpuTotal).toDouble().coerceAtLeast(1.0)
        return round1(min(100.0, deltaProc / deltaAll * 100.0))
    }

    private fun processRss(pid: Int): Long {
        if (pid <= 0) return 0L
        return try {
            val pssKb = activityManager.getProcessMemoryInfo(intArrayOf(pid)).firstOrNull()?.totalPss ?: 0
            if (pssKb > 0) pssKb * 1024L else (parseStat(readText("/proc/$pid/stat") ?: "")?.rssPages ?: 0L) * 4096
        } catch (_: Exception) {
            0L
        }
    }

    private fun appLabel(pkg: String): String {
        return try {
            val info = appContext.packageManager.getApplicationInfo(pkg, 0)
            appContext.packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg.substringAfterLast('.')
        }
    }

    private fun syntheticPid(pkg: String, claimed: Map<Int, String>): Int {
        var id = 1_500_000_000 + (pkg.hashCode() and 0xFFFF)
        while (claimed[id] != null && claimed[id] != pkg) id += 1
        return id
    }

    private fun openAppSettings(pkg: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$pkg")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        Handler(Looper.getMainLooper()).post {
            try {
                appContext.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    private fun loadPercent(logical: Int): Double {
        val text = readText("/proc/loadavg") ?: return lastCpuPercent
        val load = text.trim().split(Regex("\\s+")).firstOrNull()?.toDoubleOrNull() ?: return lastCpuPercent
        return round1(min(100.0, load / logical.coerceAtLeast(1) * 100.0))
    }

    private var storedCpuTotal = 0L

    private fun topProcesses(limit: Int): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        for (i in 0 until processes.length()) rows.add(processes.getJSONObject(i))
        rows.sortWith(compareByDescending<JSONObject> { it.optDouble("cpu_percent") }.thenByDescending { it.optDouble("memory_percent") })
        return rows.take(limit)
    }

    private fun buildInsights(
        cpu: JSONObject,
        memory: JSONObject,
        disks: JSONArray,
        battery: JSONObject,
        top: List<JSONObject>,
        network: JSONObject,
    ): Pair<JSONArray, Int> {
        val insights = JSONArray()
        var deductions = 0
        val cpuPercent = cpu.optDouble("percent")
        val cores = cpu.optInt("count_logical")
        if (!hasUsageAccess()) {
            insights.put(
                insight(
                    "usage-access",
                    "warning",
                    "Processes",
                    "App list needs usage access",
                    "Android hides other apps until PulseDesk is allowed to read usage access.",
                    "Tap Allow usage access at the top of the app, then come back.",
                    null,
                    null,
                ),
            )
        }
        if (!cpuReadable) {
            insights.put(
                insight(
                    "cpu-hidden",
                    "info",
                    "CPU",
                    "CPU counters are limited",
                    "This Android version is hiding /proc/stat, so overall CPU may stay at zero.",
                    "Memory, storage, battery, and network are still live.",
                    null,
                    null,
                ),
            )
        } else if (cpuPercent >= 95) {
            deductions += 25
            insights.put(insight("cpu-critical", "critical", "CPU", "CPU is critically saturated", "Overall CPU usage is at ${cpuPercent.toInt()}%. The phone may feel hot or sluggish.", "Close apps you are not using and let the phone cool down.", cpuPercent, "CPU %"))
        } else if (cpuPercent >= 80) {
            deductions += 12
            insights.put(insight("cpu-high", "warning", "CPU", "High CPU usage", "CPU is running at ${cpuPercent.toInt()}%, which drains the battery and warms the phone.", "Close background apps, especially browsers, cameras, and games.", cpuPercent, "CPU %"))
        } else {
            insights.put(insight("cpu-ok", "good", "CPU", "CPU load is healthy", "Current CPU usage is ${cpuPercent.toInt()}% across $cores cores.", "No action needed.", cpuPercent, "CPU %"))
        }

        val memPercent = memory.optDouble("percent")
        if (memPercent >= 92) {
            deductions += 25
            insights.put(insight("ram-critical", "critical", "Memory", "Memory almost exhausted", "RAM is at ${memPercent.toInt()}%. Apps may reload or close on their own.", "Close recent apps. Browsers and social apps are the usual cause.", memPercent, "RAM %"))
        } else if (memPercent >= 80) {
            deductions += 12
            insights.put(insight("ram-high", "warning", "Memory", "Elevated memory pressure", "RAM usage is ${memPercent.toInt()}%. Switching apps may get slower.", "Close apps you are finished with from the recent-apps screen.", memPercent, "RAM %"))
        } else {
            insights.put(insight("ram-ok", "good", "Memory", "Memory usage looks good", "${memPercent.toInt()}% of RAM is in use.", "No action needed.", memPercent, "RAM %"))
        }

        val swapPercent = memory.optDouble("swap_percent")
        if (memory.optLong("swap_total") > 0 && swapPercent >= 60) {
            deductions += 10
            insights.put(insight("swap-high", "warning", "Memory", "Heavy swap usage", "Swap is ${swapPercent.toInt()}% used, which makes the phone feel slow.", "Free RAM by closing apps so Android can stop paging.", swapPercent, "Swap %"))
        }

        var storageWarned = false
        for (i in 0 until disks.length()) {
            val disk = disks.getJSONObject(i)
            val pct = disk.optDouble("percent")
            val name = disk.optString("device")
            val free = formatBytes(disk.optLong("free"))
            if (pct >= 95) {
                storageWarned = true
                deductions += 20
                insights.put(insight("disk-critical-$i", "critical", "Storage", "Storage almost full: $name", "$name is ${pct.toInt()}% full — only $free free.", "Delete downloads, clear app caches, and move photos or videos off the phone.", pct, "Disk %"))
            } else if (pct >= 85) {
                storageWarned = true
                deductions += 8
                insights.put(insight("disk-high-$i", "warning", "Storage", "Low free space on $name", "${pct.toInt()}% used with $free remaining.", "Keep at least 15% free so photos, updates, and apps have room.", pct, "Disk %"))
            }
        }
        if (!storageWarned && disks.length() > 0) {
            val fullest = (0 until disks.length()).maxByOrNull { disks.getJSONObject(it).optDouble("percent") } ?: 0
            val disk = disks.getJSONObject(fullest)
            insights.put(insight("disk-ok", "good", "Storage", "Storage capacity is healthy", "${disk.optString("device")} is ${disk.optDouble("percent").toInt()}% full.", "No action needed.", disk.optDouble("percent"), "Disk %"))
        }

        if (!battery.isNull("percent")) {
            val pct = battery.optDouble("percent")
            val plugged = battery.optBoolean("power_plugged")
            if (pct <= 15 && !plugged) {
                deductions += 10
                insights.put(insight("battery-low", "critical", "Power", "Battery critically low", "Battery is at ${pct.toInt()}% and unplugged.", "Charge now so the phone does not shut off.", pct, "Battery %"))
            } else if (pct <= 30 && !plugged) {
                deductions += 5
                insights.put(insight("battery-warn", "warning", "Power", "Battery running low", "Battery is at ${pct.toInt()}% on battery power.", "Charge soon, or turn on Battery saver.", pct, "Battery %"))
            }
            val temp = battery.optDouble("temperature_c", Double.NaN)
            if (!temp.isNaN() && temp >= 42) {
                deductions += 8
                insights.put(insight("battery-hot", "warning", "Power", "Phone is hot", "Battery temperature is ${temp.toInt()}°C.", "Stop charging in the sun, close heavy apps, and let the phone cool.", temp, "°C"))
            }
        }

        if (top.isNotEmpty() && top[0].optDouble("cpu_percent") >= 25) {
            val hog = top[0]
            deductions += 5
            insights.put(insight("proc-cpu-hog", "info", "Processes", "Top CPU consumer: ${hog.optString("name")}", "PID ${hog.optInt("pid")} is using about ${hog.optDouble("cpu_percent").toInt()}% of the processor.", "If that app should be idle, close it. Android may block stopping system processes.", hog.optDouble("cpu_percent"), "CPU %"))
        }

        val errIn = network.optLong("errin")
        val errOut = network.optLong("errout")
        if (errIn + errOut > 100) {
            insights.put(insight("net-errors", "warning", "Network", "Network errors detected", "In errors: $errIn, out errors: $errOut.", "Toggle Wi-Fi or mobile data, or move closer to the router.", null, null))
        }

        val ordered = JSONArray()
        val items = (0 until insights.length()).map { insights.getJSONObject(it) }
        val rank = mapOf("critical" to 0, "warning" to 1, "info" to 2, "good" to 3)
        items.sortedBy { rank[it.optString("severity")] ?: 9 }.forEach { ordered.put(it) }
        return ordered to max(0, min(100, 100 - deductions))
    }

    private fun insight(
        id: String,
        severity: String,
        category: String,
        title: String,
        description: String,
        recommendation: String,
        value: Double?,
        label: String?,
    ): JSONObject {
        return JSONObject()
            .put("id", id)
            .put("severity", severity)
            .put("category", category)
            .put("title", title)
            .put("description", description)
            .put("recommendation", recommendation)
            .put("metric_value", value ?: JSONObject.NULL)
            .put("metric_label", label ?: JSONObject.NULL)
    }

    private fun deviceName(): String {
        val model = Build.MODEL ?: "Android phone"
        val brand = Build.MANUFACTURER ?: ""
        return if (brand.isNotBlank() && !model.startsWith(brand, ignoreCase = true)) {
            "$brand $model"
        } else {
            model
        }
    }

    private fun readCpuHardware(): String {
        readLines("/proc/cpuinfo").forEach { line ->
            if (line.startsWith("Hardware") || line.startsWith("model name")) {
                return line.substringAfter(':').trim().ifBlank { Build.HARDWARE }
            }
        }
        return Build.HARDWARE ?: "Unknown"
    }

    private fun readFrequencyMhz(): Any {
        val raw = readText("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
            ?: readText("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_cur_freq")
        val khz = raw?.trim()?.toLongOrNull() ?: return JSONObject.NULL
        return round1(khz / 1000.0)
    }

    private fun physicalCoreCount(): Any {
        val ids = File("/sys/devices/system/cpu").listFiles()?.mapNotNull { cpu ->
            if (!cpu.name.startsWith("cpu") || cpu.name.getOrNull(3)?.isDigit() != true) return@mapNotNull null
            readText("${cpu.absolutePath}/topology/core_id")?.trim()
        }?.toSet().orEmpty()
        return if (ids.isEmpty()) JSONObject.NULL else ids.size
    }

    private fun readLoadAvg(): Any {
        val parts = readText("/proc/loadavg")?.trim()?.split(Regex("\\s+")).orEmpty()
        if (parts.size < 3) return JSONObject.NULL
        val arr = JSONArray()
        parts.take(3).forEach { part ->
            part.toDoubleOrNull()?.let { arr.put(round1(it)) }
        }
        return if (arr.length() == 3) arr else JSONObject.NULL
    }

    private fun memTotalBytes(): Long {
        val kb = readMemInfo()["MemTotal"] ?: return 0L
        return kb
    }

    private fun readMemInfo(): Map<String, Long> {
        val map = HashMap<String, Long>()
        readLines("/proc/meminfo").forEach { line ->
            val name = line.substringBefore(':')
            val kb = line.substringAfter(':').trim().substringBefore(' ').toLongOrNull() ?: return@forEach
            map[name] = kb * 1024
        }
        return map
    }

    private fun readNetErrors(): LongArray {
        val totals = LongArray(4)
        readLines("/proc/net/dev").drop(2).forEach { line ->
            val body = line.substringAfter(':').trim().split(Regex("\\s+"))
            if (body.size < 16) return@forEach
            if (line.trim().startsWith("lo:")) return@forEach
            totals[0] += body[2].toLongOrNull() ?: 0L
            totals[1] += body[10].toLongOrNull() ?: 0L
            totals[2] += body[3].toLongOrNull() ?: 0L
            totals[3] += body[11].toLongOrNull() ?: 0L
        }
        return totals
    }

    private fun wifiLinkMbps(): Int? {
        return try {
            val wifi = appContext.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            val speed = wifi.connectionInfo?.linkSpeed ?: -1
            if (speed > 0) speed else null
        } catch (_: Exception) {
            null
        }
    }

    private fun batteryTempC(sticky: Intent?): Any {
        val tenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        if (tenths == Int.MIN_VALUE) return JSONObject.NULL
        return round1(tenths / 10.0)
    }

    private fun uidName(pid: Int): String {
        val status = readLines("/proc/$pid/status")
        val uid = status.firstOrNull { it.startsWith("Uid:") }
            ?.split(Regex("\\s+"))
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: return "unknown"
        return when {
            uid == 0 -> "root"
            uid < 10000 -> "system"
            else -> "app"
        }
    }

    private fun threadCount(pid: Int): Any {
        val line = readLines("/proc/$pid/status").firstOrNull { it.startsWith("Threads:") } ?: return JSONObject.NULL
        return line.substringAfter(':').trim().toIntOrNull() ?: JSONObject.NULL
    }

    private fun parseStat(stat: String): ProcStat? {
        val open = stat.indexOf('(')
        val close = stat.lastIndexOf(')')
        if (open < 0 || close <= open) return null
        val name = stat.substring(open + 1, close)
        val rest = stat.substring(close + 2).split(' ')
        if (rest.size < 22) return null
        return ProcStat(
            name = name,
            state = rest[0],
            utime = rest[11].toLongOrNull() ?: 0L,
            stime = rest[12].toLongOrNull() ?: 0L,
            rssPages = rest[21].toLongOrNull() ?: 0L,
        )
    }

    private fun cpuTimes(line: String): LongArray {
        return line.trim().split(Regex("\\s+")).drop(1).map { it.toLongOrNull() ?: 0L }.take(8).toLongArray()
    }

    private fun percentOf(totalDelta: Long, idleDelta: Long): Double {
        if (totalDelta <= 0) return 0.0
        val busy = totalDelta - idleDelta
        return round1(max(0.0, min(100.0, busy * 100.0 / totalDelta)))
    }

    private fun isWholeDisk(name: String): Boolean {
        if (name.startsWith("ram") || name.startsWith("loop") || name.startsWith("zram")) return false
        if (name.contains("p") && name.any { it.isDigit() } && !name.startsWith("dm-")) {
            return false
        }
        return name.startsWith("mmcblk") || name.startsWith("sd") || name.startsWith("nvme") || name.startsWith("dm-")
    }

    private fun readLines(path: String): List<String> {
        return try {
            File(path).readLines()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun readText(path: String): String? {
        return try {
            File(path).readText()
        } catch (_: Exception) {
            null
        }
    }

    private fun formatBytes(n: Long): String {
        var value = n.toDouble()
        for (unit in listOf("B", "KB", "MB", "GB", "TB")) {
            if (value < 1024) return String.format("%.1f %s", value, unit)
            value /= 1024.0
        }
        return String.format("%.1f PB", value)
    }

    private fun round1(value: Double): Double = round(value * 10.0) / 10.0

    private fun action(success: Boolean, message: String): JSONObject {
        return JSONObject().put("success", success).put("message", message)
    }

    private data class ProcStat(
        val name: String,
        val state: String,
        val utime: Long,
        val stime: Long,
        val rssPages: Long,
    )
}
