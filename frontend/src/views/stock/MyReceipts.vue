<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-button type="primary" @click="() => { query.page = 1; load() }">查询</el-button>
    </div>
    <p class="muted">只显示领用人为本人的出库记录。</p>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="txnNo" label="流水编号" width="160" />
      <el-table-column label="耗材" min-width="150"><template #default="{ row }">{{ row.consumableCode }} {{ row.consumableName }}</template></el-table-column>
      <el-table-column label="类型" width="100"><template #default="{ row }"><StatusTag :dict="TXN_TYPE" :value="row.txnType" /></template></el-table-column>
      <el-table-column label="数量" width="110"><template #default="{ row }">{{ row.quantity }} {{ row.unit }}</template></el-table-column>
      <el-table-column prop="purpose" label="用途" min-width="120" show-overflow-tooltip />
      <el-table-column prop="reservationNo" label="关联预约" width="150"><template #default="{ row }">{{ row.reservationNo || '—' }}</template></el-table-column>
      <el-table-column label="冲销信息" min-width="150"><template #default="{ row }"><span v-if="row.reversedTxnNo">冲销原流水 {{ row.reversedTxnNo }}</span><el-tag v-else-if="row.reversed" type="info" size="small">已被冲销</el-tag><span v-else>—</span></template></el-table-column>
      <el-table-column prop="createdAt" label="时间" width="170" />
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
import { TXN_TYPE } from '../../constants/status'
import { listMyReceipts } from '../../api/stock'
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
    const data = await listMyReceipts({ ...query, startDate: range.value?.[0], endDate: range.value?.[1] })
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
