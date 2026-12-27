<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-select v-model="query.equipmentId" placeholder="设备" clearable filterable style="width: 220px">
        <el-option v-for="e in equipments" :key="e.id" :label="`${e.equipmentCode} ${e.equipmentName}`" :value="e.id" />
      </el-select>
      <el-input v-model="query.applicantKeyword" placeholder="申请人账号或姓名" clearable style="width: 180px" @keyup.enter="search" />
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="load">刷新</el-button>
    </div>
    <el-alert type="info" :closable="false" show-icon class="rule-tip" title="学生和教师提交的预约都需要管理员审核。待审核预约到了开始时刻仍未审核时不能再通过，只能驳回。" />
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="reservationNo" label="预约编号" width="150" />
      <el-table-column label="设备" min-width="150"><template #default="{ row }">{{ row.equipmentCode }} {{ row.equipmentName }}</template></el-table-column>
      <el-table-column label="申请人" width="140"><template #default="{ row }">{{ row.applicantName }}（{{ roleLabel(row.applicantRoleCode) }}）</template></el-table-column>
      <el-table-column prop="startTime" label="开始时间" width="170" />
      <el-table-column prop="endTime" label="结束时间" width="170" />
      <el-table-column prop="purpose" label="用途" min-width="120" show-overflow-tooltip />
      <el-table-column prop="createdAt" label="提交时间" width="170" />
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button link type="success" :disabled="started(row)" :title="started(row) ? '已到开始时刻，只能驳回' : ''" @click="approve(row)">通过</el-button>
          <el-button link type="danger" @click="reject(row)">驳回</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" empty-text="暂无待审核预约" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <ReservationDetail v-model="detailVisible" :reservation-id="detailId" />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import ReservationDetail from '../../components/ReservationDetail.vue'
import { roleLabel } from '../../constants/roles'
import { listPendingReservations, approveReservation, rejectReservation } from '../../api/reservation'
import { fetchAllPages } from '../../api/paging'
import { listEquipment } from '../../api/equipment'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const query = reactive({ equipmentId: '', applicantKeyword: '', page: 1, size: 10 })
const range = ref(null)
const rows = ref([])
const total = ref(0)
const equipments = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')

async function load() {
  loading.value = true
  try {
    const data = await listPendingReservations({ ...query, status: 'PENDING', startDate: range.value?.[0], endDate: range.value?.[1] })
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

function started(row) {
  const n = new Date()
  const p = (x) => String(x).padStart(2, '0')
  const now = `${n.getFullYear()}-${p(n.getMonth() + 1)}-${p(n.getDate())} ${p(n.getHours())}:${p(n.getMinutes())}:${p(n.getSeconds())}`
  return String(row.startTime) <= now
}

const detailVisible = ref(false)
const detailId = ref(null)
function openDetail(row) { detailId.value = row.id; detailVisible.value = true }

async function approve(row) {
  let comment = ''
  try {
    const r = await ElMessageBox.prompt(`通过预约 ${row.reservationNo}（${row.applicantName}，${row.startTime} ～ ${row.endTime}）。可填写审核意见（选填）。`, '审核通过', { inputType: 'textarea', confirmButtonText: '通过' })
    comment = (r.value || '').trim()
  } catch { return }
  try {
    await approveReservation(row.id, comment)
    showSuccess('审核通过')
  } catch (err) {
    showError(err)
  }
  load()
}

async function reject(row) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt(`驳回预约 ${row.reservationNo}（${row.applicantName}）。请填写驳回原因（必填）。`, '审核驳回', {
      inputType: 'textarea', confirmButtonText: '驳回',
      inputValidator: (v) => (v && v.trim() ? true : '驳回必须填写驳回原因'),
    })
    reason = r.value.trim()
  } catch { return }
  try {
    await rejectReservation(row.id, reason)
    showSuccess('已驳回')
  } catch (err) {
    showError(err)
  }
  load()
}

onMounted(async () => {
  try { equipments.value = await fetchAllPages(listEquipment, { status: 'ALL' }) } catch (err) { showError(err) }
  load()
})
</script>
