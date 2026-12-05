package com.lvdong.fit.data

import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Session
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * CSV 导出。一次训练导出为单文件，row_type 区分组记录与心率采样：
 *   row_type,started_at,exercise,set_index,reps,duration_s,avg_hr,max_hr,hr_bpm
 */
object CsvExporter {

    private val beijing = ZoneId.of("Asia/Shanghai")
    private val fmt: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(beijing)

    private fun iso(ms: Long): String = fmt.format(Instant.ofEpochMilli(ms))

    private fun esc(s: String): String {
        if (s.contains(',') || s.contains('"') || s.contains('\n')) {
            return "\"" + s.replace("\"", "\"\"") + "\""
        }
        return s
    }

    fun sessionCsv(session: Session): String {
        val sb = StringBuilder()
        sb.append("row_type,started_at,exercise,set_index,reps,duration_s,avg_hr,max_hr,hr_bpm\n")
        for (set in session.sets) {
            sb.append("set,")
            sb.append(esc(iso(set.startMs))).append(',')
            sb.append(esc(set.exerciseName)).append(',')
            sb.append(set.index).append(',')
            sb.append(set.reps).append(',')
            sb.append(String.format("%.1f", set.durationMs / 1000.0)).append(',')
            sb.append(set.avgHr).append(',')
            sb.append(set.maxHr).append(',')
            sb.append('\n')
        }
        for (s in session.hr) {
            sb.append("hr,")
            sb.append(esc(iso(s.tMs))).append(',')
            sb.append(',').append(',').append(',').append(',')
            sb.append(',').append(',').append(s.bpm).append('\n')
        }
        return sb.toString()
    }

    fun summaryCsv(sessions: List<Session>): String {
        val sb = StringBuilder()
        sb.append("session_id,started_at,ended_at,duration_s,avg_hr,max_hr,min_hr,sets,exercises\n")
        for (s in sessions) {
            sb.append(esc(s.id)).append(',')
            sb.append(esc(iso(s.startedAtMs))).append(',')
            sb.append(esc(s.endedAtMs?.let { iso(it) } ?: "")).append(',')
            sb.append(String.format("%.1f", s.elapsedMs / 1000.0)).append(',')
            sb.append(s.avgHr).append(',')
            sb.append(s.peakHr).append(',')
            sb.append(s.minHr).append(',')
            sb.append(s.sets.size).append(',')
            sb.append(s.exerciseCount).append('\n')
        }
        return sb.toString()
    }
}
