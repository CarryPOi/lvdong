export const DEFAULT_EXERCISES = [
  { id: 'squat', name: '深蹲' },
  { id: 'bench', name: '卧推' },
  { id: 'deadlift', name: '硬拉' },
  { id: 'pullup', name: '引体向上' },
  { id: 'row', name: '划船' },
  { id: 'press', name: '肩推' },
  { id: 'curl', name: '弯举' },
  { id: 'plank', name: '平板支撑' },
  { id: 'run', name: '跑步' }
]

function clamp(v, a, b) {
  const n = Number(v)
  if (!isFinite(n)) return a
  return Math.max(a, Math.min(b, n))
}

export function normalizePlan(raw) {
  const p = raw || {}
  const exercises = (p.exercises || []).map(function (ex) {
    const sets = (ex.sets || []).map(function (st) {
      return {
        reps: st.reps ? Number(st.reps) : 0,
        weightKg: st.weightKg ? Number(st.weightKg) : 0,
        durationSec: st.durationSec ? Number(st.durationSec) : 0
      }
    })
    return {
      exerciseId: ex.exerciseId || ex.id || 'squat',
      name: ex.name || '动作',
      restSeconds: ex.restSeconds ? clamp(ex.restSeconds, 10, 600) : 0,
      sets: sets
    }
  }).filter(function (ex) { return ex.sets.length > 0 })

  return {
    id: p.id || ('plan-' + Date.now()),
    name: p.name || '未命名计划',
    defaultRestSeconds: clamp(p.defaultRestSeconds || 90, 10, 600),
    exercises: exercises
  }
}

export function defaultPlan() {
  return normalizePlan({
    id: 'default',
    name: '默认训练',
    defaultRestSeconds: 90,
    exercises: [
      {
        exerciseId: 'squat', name: '深蹲',
        sets: [{ reps: 10 }, { reps: 10 }, { reps: 10 }]
      },
      {
        exerciseId: 'bench', name: '卧推',
        sets: [{ reps: 8 }, { reps: 8 }, { reps: 8 }]
      }
    ]
  })
}

export function planStats(plan) {
  let sets = 0
  let exercises = 0
  if (plan && plan.exercises) {
    exercises = plan.exercises.length
    for (let i = 0; i < plan.exercises.length; i++) {
      sets += plan.exercises[i].sets.length
    }
  }
  return { exercises: exercises, sets: sets }
}

export function targetText(set) {
  if (!set) return ''
  if (set.durationSec > 0) return '目标 ' + set.durationSec + ' 秒'
  if (set.reps > 0 && set.weightKg > 0) return '目标 ' + set.reps + ' 次 · ' + set.weightKg + 'kg'
  if (set.reps > 0) return '目标 ' + set.reps + ' 次'
  if (set.weightKg > 0) return '目标 ' + set.weightKg + 'kg'
  return '自由组'
}
