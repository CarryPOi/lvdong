package com.lvdong.fit.data

import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Session
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * CSV 导出。一次训练导出为单文件，row_type 区分组记录与心率采样：
 *   row_type,started_at,exercise,set_index,reps,weight_kg,duration_s,avg_hr,max_hr,hr_bpm
 */
object CsvExporter {

    private val beijing = ZoneId.of("Asia/Shanghai")
    private val fmt: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(beijing)
    private val dayFmt: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(beijing)

    private fun iso(ms: Long): String = fmt.format(Instant.ofEpochMilli(ms))

    private fun day(ms: Long): String = dayFmt.format(Instant.ofEpochMilli(ms))

    private fun esc(s: String): String {
        if (s.contains(',') || s.contains('"') || s.contains('\n')) {
            return "\"" + s.replace("\"", "\"\"") + "\""
        }
        return s
    }

    private fun kg(v: Double): String =
        if (v <= 0.0) "" else String.format("%.1f", v)

    fun sessionCsv(session: Session): String {
        val sb = StringBuilder()
        sb.append("row_type,started_at,exercise,set_index,reps,weight_kg,duration_s,avg_hr,max_hr,hr_bpm\n")
        for (set in session.sets) {
            sb.append("set,")
            sb.append(esc(iso(set.startMs))).append(',')
            sb.append(esc(set.exerciseName)).append(',')
            sb.append(set.index).append(',')
            sb.append(set.reps).append(',')
            sb.append(kg(session.effectiveWeightKg(set))).append(',')
            sb.append(String.format("%.1f", set.durationMs / 1000.0)).append(',')
            sb.append(set.avgHr).append(',')
            sb.append(set.maxHr).append(',')
            sb.append('\n')
        }
        for (s in session.hr) {
            sb.append(
                listOf("hr", iso(s.tMs), "", "", "", "", "", "", "", s.bpm.toString())
                    .joinToString(",")
            )
            sb.append('\n')
        }
        return sb.toString()
    }

    fun summaryCsv(sessions: List<Session>): String {
        val sb = StringBuilder()
        sb.append("session_id,started_at,ended_at,duration_s,avg_hr,max_hr,min_hr,sets,exercises,volume_kg\n")
        for (s in sessions) {
            sb.append(esc(s.id)).append(',')
            sb.append(esc(iso(s.startedAtMs))).append(',')
            sb.append(esc(s.endedAtMs?.let { iso(it) } ?: "")).append(',')
            sb.append(String.format("%.1f", s.elapsedMs / 1000.0)).append(',')
            sb.append(s.avgHr).append(',')
            sb.append(s.peakHr).append(',')
            sb.append(s.minHr).append(',')
            sb.append(s.sets.size).append(',')
            sb.append(s.exerciseCount).append(',')
            sb.append(kg(s.totalVolumeKg)).append('\n')
        }
        return sb.toString()
    }

    fun bodyCsv(profile: BodyProfile, records: List<BodyRecord>): String {
        val sb = StringBuilder()
        sb.append("# height_cm=").append(if (profile.heightCm > 0) String.format("%.1f", profile.heightCm) else "")
        sb.append("; birth_year=").append(if (profile.birthYear > 0) profile.birthYear.toString() else "")
        sb.append("; sex=").append(profile.sex)
        sb.append("; goal_weight_kg=").append(kg(profile.goalWeightKg))
        sb.append("; weekly_goal=").append(profile.weeklyGoal)
        sb.append('\n')
        sb.append("date,weight_kg,body_fat_pct,waist_cm,chest_cm,arm_cm,thigh_cm,hip_cm,note\n")
        records.sortedBy { it.dateMs }.forEach { r ->
            sb.append(day(r.dateMs)).append(',')
            sb.append(kg(r.weightKg)).append(',')
            sb.append(kg(r.bodyFatPct)).append(',')
            sb.append(kg(r.waistCm)).append(',')
            sb.append(kg(r.chestCm)).append(',')
            sb.append(kg(r.armCm)).append(',')
            sb.append(kg(r.thighCm)).append(',')
            sb.append(kg(r.hipCm)).append(',')
            sb.append(esc(r.note)).append('\n')
        }
        return sb.toString()
    }
}
