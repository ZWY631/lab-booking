<template>
  <div class="occ">
    <div class="legend">
      <span><i class="box free" />空闲</span>
      <span><i class="box busy" />已占用</span>
      <span><i class="box past" />已过时间 / 不可选</span>
      <span v-if="selectable"><i class="box picked" />已选</span>
      <span class="muted">每格 30 分钟，时段按 [开始, 结束) 计算，首尾相接不算冲突</span>
    </div>
    <div class="grid">
      <div
        v-for="s in cells"
        :key="s.start"
        class="cell"
        :class="s.cls"
        :title="s.title"
        @click="onClick(s)"
      >
        <div class="t">{{ s.start }}</div>
        <div class="s">{{ s.label }}</div>
      </div>
    </div>
    <div v-if="selectable" class="picked-text">
      已选时段：<b v-if="start && end">{{ start }} – {{ end }}</b><span v-else class="muted">请依次点击开始时段和结束时段</span>
      <el-button v-if="start" link type="primary" @click="clear">重新选择</el-button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { buildDaySlots, toMinutes, overlaps, todayStr, nowHHmm } from '../utils/time'
import { BOOKING_RULES } from '../constants/bookingRules'
import { RESERVATION_STATUS, statusMeta } from '../constants/status'

const props = defineProps({
  date: { type: String, default: '' },
  occupied: { type: Array, default: () => [] }, // [{ startTime, endTime, status, applicantName?, purpose? }]
  selectable: { type: Boolean, default: false },
  start: { type: String, default: '' },
  end: { type: String, default: '' },
  showDetail: { type: Boolean, default: false }, // 管理员可见申请人与用途
})
const emit = defineEmits(['update:start', 'update:end'])

function hhmm(dt) { return String(dt || '').slice(11, 16) }

const cells = computed(() => {
  const today = todayStr()
  const now = toMinutes(nowHHmm())
  return buildDaySlots().map((s) => {
    const hit = props.occupied.find((o) => overlaps(s.start, s.end, hhmm(o.startTime), hhmm(o.endTime)))
    const past = props.date && (props.date < today || (props.date === today && toMinutes(s.start) <= now))
    const picked = props.start && props.end && toMinutes(s.start) >= toMinutes(props.start) && toMinutes(s.end) <= toMinutes(props.end)
    const pickedStartOnly = props.start && !props.end && s.start === props.start
    let cls = 'free', label = '空闲'
    if (hit) {
      cls = 'busy'
      label = '已占用'
      if (props.showDetail) label += '：' + (hit.applicantName || '') + ' ' + statusMeta(RESERVATION_STATUS, hit.status).label
    } else if (past) {
      cls = 'past'; label = '不可选'
    }
    if ((picked || pickedStartOnly) && props.selectable) { cls = 'picked'; }
    const title = hit && props.showDetail ? `${hit.applicantName || ''} ${hit.purpose || ''}` : `${s.start}–${s.end} ${label}`
    return { ...s, hit, past, cls, label, title, disabled: !!hit || !!past }
  })
})

function onClick(s) {
  if (!props.selectable) return
  if (!props.start || props.end) {
    if (s.disabled) return
    emit('update:start', s.start)
    emit('update:end', '')
    return
  }
  // 第二次点击：选择结束时段（含该格），结束时刻为该格的结束
  if (toMinutes(s.end) <= toMinutes(props.start)) {
    if (s.disabled) return
    emit('update:start', s.start)
    return
  }
  const range = cells.value.filter((c) => toMinutes(c.start) >= toMinutes(props.start) && toMinutes(c.end) <= toMinutes(s.end))
  if (range.some((c) => c.hit)) return
  if (toMinutes(s.end) - toMinutes(props.start) > BOOKING_RULES.maxDurationMinutes) return
  emit('update:end', s.end)
}

function clear() {
  emit('update:start', '')
  emit('update:end', '')
}
</script>

<style scoped>
.legend { display: flex; gap: 16px; align-items: center; margin-bottom: 8px; font-size: 13px; flex-wrap: wrap; }
.box { display: inline-block; width: 12px; height: 12px; border-radius: 2px; margin-right: 4px; vertical-align: -1px; border: 1px solid #dcdfe6; }
.free { background: #f0f9eb; }
.busy { background: #fde2e2; }
.past { background: #f4f4f5; }
.picked { background: #409eff; }
.grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 6px; }
.cell { border: 1px solid #dcdfe6; border-radius: 4px; padding: 6px 4px; text-align: center; cursor: pointer; user-select: none; }
.cell .t { font-weight: 600; }
.cell .s { font-size: 12px; color: #606266; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.cell.free { background: #f0f9eb; }
.cell.busy { background: #fde2e2; cursor: not-allowed; }
.cell.past { background: #f4f4f5; color: #a8abb2; cursor: not-allowed; }
.cell.picked { background: #409eff; color: #fff; }
.cell.picked .s { color: #fff; }
.picked-text { margin-top: 10px; }
</style>
