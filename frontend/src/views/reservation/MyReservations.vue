<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px">
        <el-option v-for="o in optionsOf(RESERVATION_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <span class="spacer" />
      <el-button type="success" @click="router.push('/reservations/apply')">新建预约</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="reservationNo" label="预约编号" width="150" />
      <el-table-column label="设备" min-width="160"><template #default="{ row }">{{ row.equipmentCode }} {{ row.equipmentName }}</template></el-table-column>
      <el-table-column prop="labName" label="实验室" min-width="130" />
      <el-table-column prop="startTime" label="开始时间" width="170" />
      <el-table-column prop="endTime" label="结束时间" width="170" />
      <el-table-column prop="purpose" label="用途" min-width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.status" /></template></el-table-column>
      <el-table-column label="审核意见 / 取消原因" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.status === 'CANCELLED' ? (row.cancelReason || '—') : (row.reviewComment || '—') }}</template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="canCancel(row)" link type="danger" @click="onCancel(row)">取消</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <p class="muted">可取消本人处于“待审核”的预约，或“已通过”且尚未到开始时刻的预约。已通过的预约到开始时刻后不能自行取消，请联系管理员。</p>
    <ReservationDetail v-model="detailVisible" :reservation-id="detailId" />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import ReservationDetail from '../../components/ReservationDetail.vue'
import { RESERVATION_STATUS, optionsOf } from '../../constants/status'
import { listMyReservations, cancelMyReservation } from '../../api/reservation'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const router = useRouter()
const query = reactive({ status: '', page: 1, size: 10 })
const range = ref(null)
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')

async function load() {
  loading.value = true
  try {
    const data = await listMyReservations({ ...query, startDate: range.value?.[0], endDate: range.value?.[1] })
    rows.value = data?.list || []
    total.value = data?.total || 0
    loadError.value = ''
  } catch (err) {
    rows.value = []; total.value = 0
    loadError.value = messageOf(err); loadErrorKind.value = err?.kind || ''
    showError(err)
  } finally { loading.value = false; loaded.value = true }
}
function search() { query.page = 1; load() }
function reset() { query.status = ''; range.value = null; query.page = 1; load() }

function nowStr() {
  const n = new Date()
  const p = (x) => String(x).padStart(2, '0')
  return `${n.getFullYear()}-${p(n.getMonth() + 1)}-${p(n.getDate())} ${p(n.getHours())}:${p(n.getMinutes())}:${p(n.getSeconds())}`
}
// 按钮显示条件只是体验优化，最终由后端校验
function canCancel(row) {
  if (row.status === 'PENDING') return true
  if (row.status === 'APPROVED') return String(row.startTime) > nowStr()
  return false
}

const detailVisible = ref(false)
const detailId = ref(null)
function openDetail(row) { detailId.value = row.id; detailVisible.value = true }

async function onCancel(row) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt('取消后该时段将释放。可填写取消原因（选填）。', '取消预约', { inputType: 'textarea', confirmButtonText: '确认取消', cancelButtonText: '返回' })
    reason = (r.value || '').trim()
  } catch { return }
  try {
    await cancelMyReservation(row.id, reason)
    showSuccess('取消成功')
    load()
  } catch (err) {
    showError(err)
    load()
  }
}

onMounted(load)
</script>
