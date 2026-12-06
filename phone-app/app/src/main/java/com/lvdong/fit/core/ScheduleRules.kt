package com.lvdong.fit.core

/** 周计划的统一规则：净化、排序、重叠判断、时间换算。 */
object ScheduleRules {

    val DAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** 过滤非法值并按星期 + 开始时间排序（无开始时间的排当天最后）。 */
    fun normalize(entries: List<ScheduleEntry>): List<ScheduleEntry> = entries
        .filter { e ->
            e.dayOfWeek in 1..7 &&
                (e.startMinute == null || e.startMinute in 0..1439) &&
                (e.endMinute == null || e.endMinute in 1..1440) &&
                !(e.startMinute != null && e.endMinute != null && e.endMinute <= e.startMinute)
        }
        .sortedWith(compareBy({ it.dayOfWeek }, { it.sortKey }))

    /** 同一天且两端都有时间时判断重叠；不限时间的时段不参与冲突判断。 */
    fun overlaps(a: ScheduleEntry, b: ScheduleEntry): Boolean {
        if (a.dayOfWeek != b.dayOfWeek) return false
        val aS = a.startMinute ?: return false
        val aE = a.endMinute ?: return false
        val bS = b.startMinute ?: return false
        val bE = b.endMinute ?: return false
        return aS < bE && bS < aE
    }

    fun hasConflict(draft: ScheduleDraft, existing: List<ScheduleEntry>): Boolean {
        val s = draft.startMinute ?: return false
        val e = draft.endMinute ?: return false
        return existing.any { e2 ->
            e2.dayOfWeek == draft.dayOfWeek &&
                e2.startMinute != null && e2.endMinute != null &&
                s < e2.endMinute && e2.startMinute < e
        }
    }

    /** "HH:mm" / "H:mm" → 分钟；非法返回 null。 */
    fun parseClock(text: String?): Int? {
        if (text == null) return null
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    fun clock(minute: Int): String =
        "%02d:%02d".format((minute / 60).coerceIn(0, 23), (minute % 60).coerceIn(0, 59))

    fun dayLabel(dayOfWeek: Int): String =
        DAY_LABELS.getOrElse((dayOfWeek - 1).coerceIn(0, 6)) { "周一" }
}
