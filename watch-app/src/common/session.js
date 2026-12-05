import { formatDuration, formatRest } from './format'
import { normalizePlan, planStats, targetText } from './plan'

let seq = 0

function uid(prefix) {
  seq++
  return prefix + '-' + Date.now() + '-' + seq
}

function findExercise(s, id) {
  for (let i = 0; i < s.exercises.length; i++) {
    if (s.exercises[i].id === id) return s.exercises[i]
  }
  return null
}

function ensureExercise(s, id, name, now, planned) {
  let ex = findExercise(s, id)
  if (!ex) {
    ex = {
      id: id,
      name: name,
      planIndex: planned ? s.exIndex : -1,
      firstStart: now,
      lastEnd: now,
      setIds: []
    }
    s.exercises.push(ex)
  } else if (!ex.firstStart) {
    ex.firstStart = now
  }
  return ex
}

function plannedRestMs(s) {
  if (!s.plan) return 90 * 1000
  const ex = s.plan.exercises[s.exIndex]
  const sec = ex && ex.restSeconds ? ex.restSeconds : s.plan.defaultRestSeconds
  return (sec || 90) * 1000
}

function inRange(list, start, end) {
  const out = []
  for (let i = 0; i < list.length; i++) {
    if (list[i].t >= start && list[i].t <= end) out.push(list[i].bpm)
  }
  return out
}

function statsOf(arr) {
  if (!arr.length) return { avg: 0, max: 0 }
  let sum = 0
  let max = 0
  for (let i = 0; i < arr.length; i++) {
    sum += arr[i]
    if (arr[i] > max) max = arr[i]
  }
  return { avg: Math.round(sum / arr.length), max: max }
}

export function createSession(opts) {
  const now = opts.now || Date.now()
  const plan = opts.plan ? normalizePlan(opts.plan) : null
  const exercises = opts.exercises || []
  const s = {
    id: uid('s'),
    mode: plan ? 'plan' : 'free',
    planId: plan ? plan.id : '',
    planName: plan ? plan.name : '',
    plan: plan,
    startedAt: now,
    endedAt: 0,
    state: 'ready',
    prevState: '',
    pausedAt: 0,
    pausedTotal: 0,
    exIndex: 0,
    setIndex: 0,
    freeSetIndex: 0,
    freeExId: exercises.length ? exercises[0].id : 'squat',
    freeExName: exercises.length ? exercises[0].name : '深蹲',
    cur: null,
    curRest: null,
    exercises: [],
    sets: [],
    rests: [],
    hr: [],
    skipped: 0,
    maxHr: opts.maxHr || 190,
    synced: false
  }
  ensureExercise(s, s.freeExId, s.freeExName, now, false)
  return s
}

export function currentPlanEntry(s) {
  if (!s.plan || !s.plan.exercises.length) return null
  const ex = s.plan.exercises[s.exIndex]
  if (!ex) return null
  const set = ex.sets[s.setIndex]
  if (!set) return null
  return { ex: ex, set: set }
}

export function beginSet(s, now) {
  if (!s || s.state !== 'ready') return false
  let exId = s.freeExId
  let exName = s.freeExName
  let planSetIndex = -1
  let target = null
  if (s.plan) {
    const entry = currentPlanEntry(s)
    if (!entry) return false
    exId = entry.ex.exerciseId
    exName = entry.ex.name
    planSetIndex = s.setIndex
    target = entry.set
  }
  ensureExercise(s, exId, exName, now, !!s.plan)
  s.cur = {
    start: now,
    exId: exId,
    exName: exName,
    planSetIndex: planSetIndex,
    target: target
  }
  s.state = 'set'
  return true
}

export function endSet(s, now) {
  if (!s || s.state !== 'set' || !s.cur) return null
  const c = s.cur
  const duration = Math.max(0, now - c.start)
  const last = s.sets.length ? s.sets[s.sets.length - 1] : null
  const restBefore = last ? Math.max(0, c.start - last.end) : 0
  const hrStats = statsOf(inRange(s.hr, c.start, now))
  const set = {
    id: uid('set'),
    exerciseId: c.exId,
    exerciseName: c.exName,
    index: countSetsForExercise(s, c.exId) + 1,
    planSetIndex: c.planSetIndex,
    planned: !!s.plan && c.planSetIndex >= 0,
    start: c.start,
    end: now,
    durationMs: duration,
    restBeforeMs: restBefore,
    targetReps: c.target ? c.target.reps : 0,
    targetWeightKg: c.target ? c.target.weightKg : 0,
    targetDurationSec: c.target ? c.target.durationSec : 0,
    avgHr: hrStats.avg,
    maxHr: hrStats.max
  }
  s.sets.push(set)
  const ex = ensureExercise(s, c.exId, c.exName, c.start, !!s.plan)
  ex.setIds.push(set.id)
  ex.lastEnd = now
  s.curRest = { start: now, plannedMs: plannedRestMs(s), afterSetId: set.id }
  s.state = 'rest'
  s.cur = null
  return set
}

function countSetsForExercise(s, exId) {
  let n = 0
  for (let i = 0; i < s.sets.length; i++) if (s.sets[i].exerciseId === exId) n++
  return n
}

export function endRest(s, now, skipped) {
  if (!s || s.state !== 'rest' || !s.curRest) return null
  const r = s.curRest
  const rest = {
    afterSetId: r.afterSetId,
    start: r.start,
    end: now,
    durationMs: Math.max(0, now - r.start),
    plannedMs: r.plannedMs,
    skipped: !!skipped
  }
  s.rests.push(rest)
  s.curRest = null
  advance(s)
  s.state = s.state === 'summary' ? 'summary' : 'ready'
  return rest
}

function advance(s) {
  if (s.plan) {
    const ex = s.plan.exercises[s.exIndex]
    if (ex && s.setIndex + 1 < ex.sets.length) {
      s.setIndex++
    } else if (s.exIndex + 1 < s.plan.exercises.length) {
      s.exIndex++
      s.setIndex = 0
    } else {
      s.state = 'summary'
    }
  } else {
    s.freeSetIndex++
  }
}

export function skipSet(s, now) {
  if (!s) return
  if (s.state === 'rest') {
    endRest(s, now, true)
    return
  }
  if (s.cur) s.cur = null
  s.skipped++
  advance(s)
  s.state = s.state === 'summary' ? 'summary' : 'ready'
}

export function pauseSession(s, now) {
  if (!s || s.state === 'paused' || s.state === 'summary') return
  s.prevState = s.state
  s.pausedAt = now
  s.state = 'paused'
}

export function resumeSession(s, now) {
  if (!s || s.state !== 'paused') return
  s.pausedTotal += Math.max(0, now - s.pausedAt)
  s.pausedAt = 0
  s.state = s.prevState || 'ready'
  s.prevState = ''
}

export function switchExercise(s, id, name, now) {
  if (!s || s.state === 'set') return
  s.plan = null
  s.mode = 'free'
  s.planId = ''
  s.planName = ''
  s.freeExId = id
  s.freeExName = name
  s.freeSetIndex = 0
  ensureExercise(s, id, name, now, false)
  if (s.state !== 'paused') s.state = 'ready'
}

export function endSession(s, now) {
  if (!s) return null
  if (s.state === 'set') endSet(s, now)
  if (s.state === 'rest') endRest(s, now, false)
  s.endedAt = now
  s.state = 'summary'
  s.cur = null
  s.curRest = null
  return summaryData(s, now)
}

function pausedNow(s, now) {
  return s.state === 'paused' ? Math.max(0, now - s.pausedAt) : 0
}

export function sessionMs(s, now) {
  return Math.max(0, (s.endedAt || now) - s.startedAt - s.pausedTotal - pausedNow(s, now))
}

export function setMs(s, now) {
  if (!s || !s.cur) return 0
  return Math.max(0, now - s.cur.start - pausedNow(s, now))
}

export function restElapsedMs(s, now) {
  if (!s || !s.curRest) return 0
  return Math.max(0, now - s.curRest.start - pausedNow(s, now))
}

export function restLeftMs(s, now) {
  if (!s || !s.curRest) return 0
  return s.curRest.plannedMs - restElapsedMs(s, now)
}

function sumSets(s, exId) {
  let ms = 0
  for (let i = 0; i < s.sets.length; i++) {
    if (!exId || s.sets[i].exerciseId === exId) ms += s.sets[i].durationMs
  }
  return ms
}

function sumRests(s) {
  let ms = 0
  for (let i = 0; i < s.rests.length; i++) ms += s.rests[i].durationMs
  return ms
}

function hrStats(s) {
  const vals = []
  for (let i = 0; i < s.hr.length; i++) vals.push(s.hr[i].bpm)
  return statsOf(vals)
}

export function summaryData(s, now) {
  const wall = sessionMs(s, now || s.endedAt || Date.now())
  const active = sumSets(s, null)
  const rest = sumRests(s)
  const stats = hrStats(s)
  const plannedSets = s.plan ? planStats(s.plan).sets : s.sets.length
  const completedPlanned = s.sets.filter(function (x) { return x.planned }).length
  const exList = []
  for (let i = 0; i < s.exercises.length; i++) {
    const ex = s.exercises[i]
    const wallEx = ex.lastEnd > ex.firstStart ? ex.lastEnd - ex.firstStart : 0
    exList.push({
      id: ex.id,
      name: ex.name,
      wallMs: wallEx,
      activeMs: sumSets(s, ex.id),
      sets: ex.setIds.length,
      planIndex: ex.planIndex
    })
  }
  return {
    sid: s.id,
    planId: s.planId,
    planName: s.planName,
    mode: s.mode,
    wallMs: wall,
    activeMs: active,
    restMs: rest,
    sets: s.sets.length,
    plannedSets: plannedSets,
    skipped: s.skipped,
    avgHr: stats.avg,
    maxHr: stats.max,
    exercises: exList,
    startedAt: s.startedAt,
    endedAt: s.endedAt || now || Date.now()
  }
}

export function snapshot(s, now) {
  const out = {
    state: s.state,
    sessionText: formatDuration(sessionMs(s, now)),
    setText: formatDuration(setMs(s, now)),
    restText: '--:--',
    restRemainText: '',
    restOver: false,
    exName: s.plan ? '计划' : s.freeExName,
    exProgress: '',
    setProgress: '',
    target: '',
    setsDone: s.sets.length,
    planSets: s.plan ? planStats(s.plan).sets : 0,
    planName: s.planName || '',
    pausedText: ''
  }
  if (s.plan) {
    const entry = currentPlanEntry(s)
    if (entry) {
      out.exName = entry.ex.name
      out.exProgress = '动作 ' + (s.exIndex + 1) + '/' + s.plan.exercises.length
      out.setProgress = '第 ' + (s.setIndex + 1) + '/' + entry.ex.sets.length + ' 组'
      out.target = targetText(entry.set)
    } else {
      out.exName = '计划完成'
    }
  } else {
    out.exProgress = '自由训练'
    out.setProgress = '已完成 ' + s.freeSetIndex + ' 组'
    out.target = ''
  }
  if (s.curRest) {
    const left = restLeftMs(s, now)
    out.restOver = left <= 0
    out.restText = formatRest(Math.abs(left))
    out.restRemainText = out.restOver ? '已超时 ' + out.restText : '剩余 ' + out.restText
  }
  if (s.state === 'paused') out.pausedText = '已暂停'
  return out
}

export function syncFrames(s, now) {
  const frames = []
  const sid = s.id
  frames.push({
    v: 2, t: 'session_begin', sid: sid, cid: sid + '-begin',
    planId: s.planId, planName: s.planName, mode: s.mode,
    startedAt: s.startedAt, exercises: s.exercises.map(function (e) {
      return { id: e.id, name: e.name }
    })
  })
  for (let i = 0; i < s.sets.length; i++) {
    const x = s.sets[i]
    frames.push({
      v: 2, t: 'set', sid: sid, cid: sid + '-set-' + x.id,
      exId: x.exerciseId, exName: x.exerciseName, idx: x.index,
      planSetIndex: x.planSetIndex, planned: x.planned,
      start: x.start, end: x.end, durationMs: x.durationMs,
      restBeforeMs: x.restBeforeMs,
      targetReps: x.targetReps, targetWeightKg: x.targetWeightKg,
      avgHr: x.avgHr, maxHr: x.maxHr
    })
  }
  for (let i = 0; i < s.rests.length; i++) {
    const r = s.rests[i]
    frames.push({
      v: 2, t: 'rest', sid: sid, cid: sid + '-rest-' + i,
      afterSetId: r.afterSetId, start: r.start, end: r.end,
      durationMs: r.durationMs, plannedMs: r.plannedMs, skipped: r.skipped
    })
  }
  const chunk = 200
  const total = Math.ceil(s.hr.length / chunk) || 1
  for (let part = 0; part < total; part++) {
    const samples = s.hr.slice(part * chunk, (part + 1) * chunk).map(function (x) {
      return [x.t, x.bpm]
    })
    frames.push({
      v: 2, t: 'hr_chunk', sid: sid, cid: sid + '-hr-' + part,
      part: part, total: total, samples: samples
    })
  }
  const sum = summaryData(s, now || s.endedAt || Date.now())
  frames.push({
    v: 2, t: 'session_end', sid: sid, cid: sid + '-end',
    endedAt: sum.endedAt, wallMs: sum.wallMs, activeMs: sum.activeMs,
    restMs: sum.restMs, sets: sum.sets, plannedSets: sum.plannedSets,
    skipped: sum.skipped, avgHr: sum.avgHr, maxHr: sum.maxHr,
    exercises: sum.exercises
  })
  return frames
}

export function serialize(s) {
  return JSON.stringify(s)
}

export function deserialize(text) {
  try {
    const s = JSON.parse(text)
    if (!s || !s.id) return null
    if (s.plan) s.plan = normalizePlan(s.plan)
    if (!s.exercises) s.exercises = []
    if (!s.sets) s.sets = []
    if (!s.rests) s.rests = []
    if (!s.hr) s.hr = []
    if (!s.state) s.state = 'ready'
    return s
  } catch (e) {
    return null
  }
}

export function addHrSample(s, bpm, now) {
  if (!s || !bpm || bpm <= 0) return
  const last = s.hr.length ? s.hr[s.hr.length - 1] : null
  if (last && now - last.t < 900) return
  s.hr.push({ t: now, bpm: bpm })
  if (s.hr.length > 3600) s.hr.shift()
}
