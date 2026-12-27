import { BOOKING_RULES } from '../constants/bookingRules'

export function pad(n) { return String(n).padStart(2, '0') }

export function toMinutes(hhmm) {
  const [h, m] = String(hhmm).split(':').map(Number)
  return h * 60 + m
}

export function fromMinutes(total) {
  return pad(Math.floor(total / 60)) + ':' + pad(total % 60)
}

/** 当天所有 30 分钟时段，从开放开始到开放结束，例如 08:00–08:30 … 21:30–22:00 */
export function buildDaySlots() {
  const slots = []
  const start = toMinutes(BOOKING_RULES.openStart)
  const end = toMinutes(BOOKING_RULES.openEnd)
  for (let m = start; m + BOOKING_RULES.slotMinutes <= end; m += BOOKING_RULES.slotMinutes) {
    slots.push({ start: fromMinutes(m), end: fromMinutes(m + BOOKING_RULES.slotMinutes) })
  }
  return slots
}

/** 可选的开始时刻：开放开始 … 开放结束前 30 分钟 */
export function startTimeOptions() {
  return buildDaySlots().map((s) => s.start)
}

/** 可选的结束时刻：开放开始后 30 分钟 … 开放结束 */
export function endTimeOptions() {
  return buildDaySlots().map((s) => s.end)
}

export function formatDate(d) {
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
}

export function todayStr() { return formatDate(new Date()) }

export function addDays(dateStr, days) {
  const [y, m, d] = dateStr.split('-').map(Number)
  const dt = new Date(y, m - 1, d + days)
  return formatDate(dt)
}

export function nowHHmm() {
  const n = new Date()
  return pad(n.getHours()) + ':' + pad(n.getMinutes())
}

/** 当前时间，精确到分钟，格式 YYYY-MM-DD HH:mm（NFR-08） */
export function nowDateTimeMinute() {
  const n = new Date()
  return formatDate(n) + ' ' + pad(n.getHours()) + ':' + pad(n.getMinutes())
}

/** 日期是否在可预约范围内：今天 ≤ 日期 ≤ 今天 + 14 天 */
export function isBookableDate(dateStr) {
  if (!dateStr) return false
  const today = todayStr()
  return dateStr >= today && dateStr <= addDays(today, BOOKING_RULES.maxAdvanceDays)
}

/**
 * 前端即时校验预约时间，返回错误文字；通过返回空串。
 * 规则：整点或半点；结束晚于开始；30 分钟～4 小时；08:00–22:00 不跨天；开始晚于当前时刻；不超过未来 14 天。
 */
export function validateBookingTime(date, start, end) {
  const r = BOOKING_RULES
  if (!date) return '请选择预约日期'
  if (!start || !end) return '请选择开始时刻和结束时刻'
  const s = toMinutes(start)
  const e = toMinutes(end)
  if (s % r.slotMinutes !== 0 || e % r.slotMinutes !== 0) return '开始、结束时刻必须是整点或半点'
  if (e <= s) return '结束时刻必须晚于开始时刻'
  if (s < toMinutes(r.openStart) || e > toMinutes(r.openEnd)) return `预约时间须在每天 ${r.openStart}–${r.openEnd} 之间，且不能跨天`
  const dur = e - s
  if (dur < r.minDurationMinutes) return `单次预约最短 ${r.minDurationMinutes} 分钟`
  if (dur > r.maxDurationMinutes) return `单次预约最长 ${r.maxDurationMinutes / 60} 小时`
  const today = todayStr()
  if (date < today) return '不能预约过去的日期'
  if (date > addDays(today, r.maxAdvanceDays)) return `最多可预约未来 ${r.maxAdvanceDays} 天内的时段`
  if (date === today && s <= toMinutes(nowHHmm())) return '开始时刻必须晚于当前时刻'
  return ''
}

/** 两个左闭右开区间是否重叠（首尾相接不算重叠） */
export function overlaps(s1, e1, s2, e2) {
  return toMinutes(s1) < toMinutes(e2) && toMinutes(s2) < toMinutes(e1)
}
