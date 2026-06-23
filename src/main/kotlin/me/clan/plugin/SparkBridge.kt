package me.clan.plugin

/**
 * Reads live stats from spark when it is installed on the same server.
 *
 * This class is the only place that imports spark API types — keeping all
 * spark class references here prevents NoClassDefFoundError on servers
 * without spark (JVM lazy-links classes, so spark types are never loaded
 * if this class is never instantiated).
 *
 * Only construct this class after confirming spark is loaded:
 *   server.pluginManager.getPlugin("spark") != null
 */
class SparkBridge {

    data class SparkMetrics(
        val tps1m: Double?,
        val tps5m: Double?,
        val tps15m: Double?,
        val msptMean: Double?,
        val msptP95: Double?,
        val msptP99: Double?,
        val cpuSystemPercent: Double?
    )

    fun collect(): SparkMetrics? = try {
        val spark = me.lucko.spark.api.SparkProvider.get()

        // tps() is nullable — returns DoubleStatistic<TicksPerSecond>
        // poll(window) returns a primitive double; windows approximate 1m/5m/15m
        val tps = spark.tps()

        // mspt() is nullable — returns GenericStatistic<DoubleAverageInfo, MillisPerTick>
        // poll(window) returns a DoubleAverageInfo with mean(), percentile95th(), percentile(double)
        val mspt = spark.mspt()

        // cpuSystem() is non-null — returns DoubleStatistic<CpuUsage>
        val cpu = spark.cpuSystem()

        // Fetch the MSPT sample once and reuse across all three reads
        val msptSample = mspt?.poll(
            me.lucko.spark.api.statistic.StatisticWindow.MillisPerTick.SECONDS_10
        )

        SparkMetrics(
            tps1m  = tps?.poll(me.lucko.spark.api.statistic.StatisticWindow.TicksPerSecond.SECONDS_10)
                         ?.coerceAtMost(20.0)
                         ?.takeUnless { it.isNaN() || it < 0 },
            tps5m  = tps?.poll(me.lucko.spark.api.statistic.StatisticWindow.TicksPerSecond.MINUTES_1)
                         ?.coerceAtMost(20.0)
                         ?.takeUnless { it.isNaN() || it < 0 },
            tps15m = tps?.poll(me.lucko.spark.api.statistic.StatisticWindow.TicksPerSecond.MINUTES_5)
                         ?.coerceAtMost(20.0)
                         ?.takeUnless { it.isNaN() || it < 0 },
            msptMean = msptSample?.mean()?.takeUnless { it.isNaN() || it < 0 },
            msptP95  = msptSample?.percentile95th()?.takeUnless { it.isNaN() || it < 0 },
            msptP99  = msptSample?.percentile(0.99)?.takeUnless { it.isNaN() || it < 0 },
            cpuSystemPercent = cpu.poll(me.lucko.spark.api.statistic.StatisticWindow.CpuUsage.SECONDS_10)
                                   .let { v -> if (v.isNaN() || v < 0) null else (v * 100.0).coerceAtMost(100.0) }
        )
    } catch (_: Throwable) {
        // spark not available, threw during poll, or returned unexpected state
        null
    }
}
