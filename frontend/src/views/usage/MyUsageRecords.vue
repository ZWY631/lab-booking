<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-button type="primary" @click="() => { query.page = 1; load() }">查询</el-button>
    </div>
    <p class="muted">只显示本人预约对应的使用记录，由实验室管理员登记。</p>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="reservationNo" label="预约编号" width="150" />
      <el-table-column label="设备" min-width="150"><template #default="{ row }">{{ row.equipmentCode }} {{ row.equipmentName }}</template></el-table-column>
      <el-table-column label="预约时段" width="320"><template #default="{ row }">{{ row.reservationStartTime }} ～ {{ row.reservationEndTime }}</template></el-table-column>
      <el-table-column prop="actualUserName" label="实际使用人" width="110" />
      <el-table-column prop="actualStartTime" label="实际开始" width="170" />
      <el-table-column prop="actualEndTime" label="实际结束" width="170"><template #default="{ row }">{{ row.actualEndTime || '—' }}</template></el-table-column>
      <el-table-column label="使用前状况" width="100"><template #default="{ row }"><StatusTag :dict="CONDITION_BEFORE" :value="row.conditionBefore" /></template></el-table-column>
      <el-table-column label="归还时状况" width="100"><template #default="{ row }"><StatusTag v-if="row.conditionAfter" :dict="CONDITION_AFTER" :value="row.conditionAfter" /><span v-else>—</span></template></el-table-column>
      <el-table-column prop="conditionNote" label="状况说明" min-width="120" show-overflow-tooltip />
      <el-table-column label="预约状态" width="100"><template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.reservationStatus" /></template></el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { RESERVATION_STATUS, CONDITION_BEFORE, CONDITION_AFTER } from '../../constants/status'
import { listMyUsageRecords } from '../../api/usage'
import { showError, messageOf } from '../../utils/feedback'

const query = reactive({ page: 1, size: 10 })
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
    const data = await listMyUsageRecords({ ...query, startDate: range.value?.[0], endDate: range.value?.[1] })
    rows.value = data?.list || []
    total.value = data?.total || 0
    loadError.value = ''
  } catch (err) {
    rows.value = []; total.value = 0
    loadError.value = messageOf(err); loadErrorKind.value = err?.kind || ''
    showError(err)
  } finally { loading.value = false; loaded.value = true }
}
onMounted(load)
</script>
