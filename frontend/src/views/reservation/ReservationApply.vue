<template>
  <div>
    <el-card class="page-card">
      <template #header>预约申请</template>
      <el-alert type="info" :closable="false" show-icon class="rule-tip"
        title="预约规则：开始、结束时刻为整点或半点；单次 30 分钟至 4 小时；每天 08:00–22:00，不能跨天；当天尚未开始的时段可以预约（开始时刻须晚于当前时刻）；最多可预约未来 14 天内（含第 14 天）的时段。提交后状态为“待审核”，由实验室管理员审核。" />
      <el-form label-width="100px" style="max-width: 760px">
        <el-form-item label="设备" required>
          <el-select v-model="equipmentId" filterable placeholder="选择可用设备" style="width: 420px" @change="onEquipmentChange">
            <el-option v-for="e in equipments" :key="e.id" :label="`${e.equipmentCode} ${e.equipmentName}（${e.labName}）`" :value="e.id" />
          </el-select>
          <span v-if="equipError" class="muted" style="margin-left: 8px">{{ equipError }}</span>
        </el-form-item>
        <el-form-item label="预约日期" required>
          <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" :clearable="false" :disabled-date="disabledDate" @change="onDateChange" />
          <span class="muted" style="margin-left: 8px">今天至 {{ maxDate }}</span>
        </el-form-item>
        <el-form-item label="开始时刻" required>
          <el-select v-model="start" placeholder="整点或半点" style="width: 160px" @change="onTimeSelect">
            <el-option v-for="t in startOptions" :key="t" :label="t" :value="t" :disabled="isPastStart(t)" />
          </el-select>
          <span style="margin: 0 8px">至</span>
          <el-select v-model="end" placeholder="结束时刻" style="width: 160px" @change="onTimeSelect">
            <el-option v-for="t in endOptions" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
      </el-form>

      <div v-loading="loadingOcc">
        <OccupancyGrid v-model:start="start" v-model:end="end" :date="date" :occupied="occupied" selectable />
        <p v-if="occError" class="muted">占用时段未能加载：{{ occError }}</p>
      </div>

      <el-form label-width="100px" style="max-width: 760px; margin-top: 16px">
        <el-form-item label="用途">
          <el-input v-model="purpose" type="textarea" maxlength="500" show-word-limit placeholder="选填" />
        </el-form-item>
        <el-form-item>
          <el-alert v-if="timeError" :title="timeError" type="warning" :closable="false" show-icon style="margin-bottom: 8px" />
          <el-alert v-if="checkResult" :title="checkResult.text" :type="checkResult.ok ? 'success' : 'error'" :closable="false" show-icon style="margin-bottom: 8px" />
          <el-button :disabled="!canCheck" :loading="checking" @click="preCheck">检查时段</el-button>
          <el-button type="primary" :loading="submitting" @click="submit">提交预约</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import OccupancyGrid from '../../components/OccupancyGrid.vue'
import { listEquipment, getEquipmentOccupancy } from '../../api/equipment'
import { fetchAllPages } from '../../api/paging'
import { submitReservation, checkReservationConflict } from '../../api/reservation'
import { startTimeOptions, endTimeOptions, todayStr, addDays, nowHHmm, toMinutes, validateBookingTime, formatDate } from '../../utils/time'
import { BOOKING_RULES } from '../../constants/bookingRules'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const route = useRoute()
const router = useRouter()

const equipments = ref([])
const equipError = ref('')
const equipmentId = ref(route.query.equipmentId ? Number(route.query.equipmentId) : '')
const date = ref(typeof route.query.date === 'string' && route.query.date ? route.query.date : todayStr())
const start = ref('')
const end = ref('')
const purpose = ref('')
const occupied = ref([])
const loadingOcc = ref(false)
const occError = ref('')
const checking = ref(false)
const submitting = ref(false)
const checkResult = ref(null)

const maxDate = computed(() => addDays(todayStr(), BOOKING_RULES.maxAdvanceDays))
const startOptions = startTimeOptions()
const endOptions = endTimeOptions()

// 今天可选，过去的日期和 14 天之后的日期不可选
function disabledDate(d) {
  const s = formatDate(d)
  return s < todayStr() || s > maxDate.value
}
function isPastStart(t) {
  return date.value === todayStr() && toMinutes(t) <= toMinutes(nowHHmm())
}

const timeError = computed(() => (start.value || end.value ? validateBookingTime(date.value, start.value, end.value) : ''))
const canCheck = computed(() => !!equipmentId.value && !!start.value && !!end.value && !timeError.value)

function toDateTime(d, t) { return `${d} ${t}:00` }

async function loadEquipments() {
  try {
    // 学生、教师不传 status 时后端只返回可用设备
    equipments.value = await fetchAllPages(listEquipment)
    equipError.value = ''
  } catch (err) {
    equipments.value = []
    equipError.value = messageOf(err)
    showError(err)
  }
}

async function loadOccupancy() {
  occupied.value = []
  occError.value = ''
  if (!equipmentId.value || !date.value) return
  loadingOcc.value = true
  try {
    const data = await getEquipmentOccupancy(equipmentId.value, date.value)
    occupied.value = data?.occupied || []
  } catch (err) {
    occError.value = messageOf(err)
    showError(err)
  } finally {
    loadingOcc.value = false
  }
}

function onEquipmentChange() { checkResult.value = null; loadOccupancy() }
function onDateChange() { start.value = ''; end.value = ''; checkResult.value = null; loadOccupancy() }
function onTimeSelect() { checkResult.value = null }
watch([start, end], () => { checkResult.value = null })

async function preCheck() {
  checking.value = true
  try {
    const r = await checkReservationConflict({ equipmentId: equipmentId.value, startTime: toDateTime(date.value, start.value), endTime: toDateTime(date.value, end.value) })
    checkResult.value = r?.available
      ? { ok: true, text: '预检通过：该时段当前可预约（最终以提交结果为准）' }
      : { ok: false, text: '预检未通过：' + ((r?.reasons || []).join('；') || '该时段不可预约') }
  } catch (err) {
    showError(err)
  } finally {
    checking.value = false
  }
}

async function submit() {
  if (!equipmentId.value) { showError('请选择设备'); return }
  const err = validateBookingTime(date.value, start.value, end.value)
  if (err) { showError(err); return }
  submitting.value = true
  try {
    await submitReservation({
      equipmentId: equipmentId.value,
      startTime: toDateTime(date.value, start.value),
      endTime: toDateTime(date.value, end.value),
      purpose: purpose.value || null,
    })
    showSuccess('预约提交成功，等待管理员审核')
    router.push('/reservations/mine')
  } catch (e) {
    // 冲突（该时段已被占用）、时间规则不满足、设备不可预约、越权等：显示后端返回的提示
    showError(e)
    loadOccupancy()
  } finally {
    submitting.value = false
  }
}

onMounted(() => { loadEquipments(); loadOccupancy() })
</script>
