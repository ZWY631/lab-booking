<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-select v-model="query.equipmentId" placeholder="设备" clearable filterable style="width: 220px">
        <el-option v-for="e in equipments" :key="e.id" :label="`${e.equipmentCode} ${e.equipmentName}`" :value="e.id" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px">
        <el-option v-for="o in optionsOf(RESERVATION_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-input v-model="query.applicantKeyword" placeholder="申请人账号或姓名" clearable style="width: 180px" @keyup.enter="search" />
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="reservationNo" label="预约编号" width="150" />
      <el-table-column label="设备" min-width="150"><template #default="{ row }">{{ row.equipmentCode }} {{ row.equipmentName }}</template></el-table-column>
      <el-table-column label="申请人" width="140"><template #default="{ row }">{{ row.applicantName }}（{{ roleLabel(row.applicantRoleCode) }}）</template></el-table-column>
      <el-table-column prop="startTime" label="开始时间" width="170" />
      <el-table-column prop="endTime" label="结束时间" width="170" />
      <el-table-column prop="purpose" label="用途" min-width="110" show-overflow-tooltip />
      <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="row.status === 'PENDING' || row.status === 'APPROVED'" link type="danger" @click="onCancel(row)">取消</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <p class="muted">管理员可取消他人处于“待审核”或“已通过”、尚未登记开始使用的预约，必须填写取消原因。</p>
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
import { RESERVATION_STATUS, optionsOf } from '../../constants/status'
import { roleLabel } from '../../constants/roles'
import { listAllReservations, cancelReservationByAdmin } from '../../api/reservation'
import { fetchAllPages } from '../../api/paging'
import { listEquipment } from '../../api/equipment'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const query = reactive({ equipmentId: '', status: '', applicantKeyword: '', page: 1, size: 10 })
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
    const data = await listAllReservations({ ...query, startDate: range.value?.[0], endDate: range.value?.[1] })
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
function reset() { Object.assign(query, { equipmentId: '', status: '', applicantKeyword: '', page: 1 }); range.value = null; load() }

const detailVisible = ref(false)
const detailId = ref(null)
function openDetail(row) { detailId.value = row.id; detailVisible.value = true }

async function onCancel(row) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt(`取消预约 ${row.reservationNo}（${row.applicantName}）。请填写取消原因（必填）。`, '管理员取消预约', {
      inputType: 'textarea', confirmButtonText: '确认取消', cancelButtonText: '返回',
      inputValidator: (v) => (v && v.trim() ? true : '管理员取消预约必须填写取消原因'),
    })
    reason = r.value.trim()
  } catch { return }
  try {
    await cancelReservationByAdmin(row.id, reason)
    showSuccess('取消成功')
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
