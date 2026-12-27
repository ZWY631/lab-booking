<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-select v-model="query.consumableId" placeholder="耗材" clearable filterable style="width: 220px">
        <el-option v-for="c in consumables" :key="c.id" :label="`${c.consumableCode} ${c.consumableName}`" :value="c.id" />
      </el-select>
      <el-select v-model="query.txnType" placeholder="类型" clearable style="width: 140px">
        <el-option v-for="o in optionsOf(TXN_TYPE)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-select v-model="query.receiverId" placeholder="领用人" clearable filterable remote :remote-method="searchReceivers" style="width: 200px">
        <el-option v-for="u in receivers" :key="u.id" :label="`${u.realName}（${u.username}）`" :value="u.id" />
      </el-select>
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="txnNo" label="流水编号" width="160" />
      <el-table-column label="耗材" min-width="140"><template #default="{ row }">{{ row.consumableCode }} {{ row.consumableName }}</template></el-table-column>
      <el-table-column label="类型" width="100"><template #default="{ row }"><StatusTag :dict="TXN_TYPE" :value="row.txnType" /></template></el-table-column>
      <el-table-column label="数量" width="100"><template #default="{ row }">{{ row.quantity }} {{ row.unit }}</template></el-table-column>
      <el-table-column prop="beforeQty" label="变动前" width="80" />
      <el-table-column prop="afterQty" label="变动后" width="80" />
      <el-table-column label="领用人 / 来源" min-width="130"><template #default="{ row }">{{ row.receiverName || row.source || '—' }}</template></el-table-column>
      <el-table-column prop="purpose" label="用途" min-width="100" show-overflow-tooltip />
      <el-table-column prop="reservationNo" label="关联预约" width="140"><template #default="{ row }">{{ row.reservationNo || '—' }}</template></el-table-column>
      <el-table-column label="冲销信息" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.reversedTxnNo">冲销原流水 {{ row.reversedTxnNo }}：{{ row.reverseReason }}</span>
          <el-tag v-else-if="row.reversed" type="info" size="small">已被冲销</el-tag>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column prop="operatorName" label="操作人" width="100" />
      <el-table-column prop="createdAt" label="操作时间" width="170" />
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button v-if="canReverse(row)" link type="danger" @click="openReverse(row)">冲销</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <p class="muted">流水不可修改、删除。录错时做冲销：生成一条反向流水并关联原流水，原流水保留。冲销流水不能再被冲销；冲销入库后库存为负时会被拒绝。</p>
  </el-card>

  <el-dialog v-model="reverseVisible" title="冲销流水" width="500px">
    <el-descriptions :column="1" border size="small" style="margin-bottom: 12px">
      <el-descriptions-item label="流水编号">{{ current?.txnNo }}</el-descriptions-item>
      <el-descriptions-item label="类型"><StatusTag :dict="TXN_TYPE" :value="current?.txnType" /></el-descriptions-item>
      <el-descriptions-item label="耗材">{{ current?.consumableName }}</el-descriptions-item>
      <el-descriptions-item label="数量">{{ current?.quantity }} {{ current?.unit }}</el-descriptions-item>
    </el-descriptions>
    <el-input v-model="reason" type="textarea" maxlength="500" show-word-limit placeholder="冲销原因（必填）" />
    <template #footer>
      <el-button @click="reverseVisible = false">取消</el-button>
      <el-button type="danger" :loading="saving" @click="submitReverse">确认冲销</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { TXN_TYPE, optionsOf } from '../../constants/status'
import { listConsumables } from '../../api/consumable'
import { fetchAllPages } from '../../api/paging'
import { listStockTransactions, reverseTransaction, listReceivers } from '../../api/stock'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const query = reactive({ consumableId: '', txnType: '', receiverId: '', page: 1, size: 10 })
const range = ref(null)
const rows = ref([])
const total = ref(0)
const consumables = ref([])
const receivers = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')

async function load() {
  loading.value = true
  try {
    const data = await listStockTransactions({ ...query, startDate: range.value?.[0], endDate: range.value?.[1] })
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
function reset() { Object.assign(query, { consumableId: '', txnType: '', receiverId: '', page: 1 }); range.value = null; load() }
async function searchReceivers(keyword) {
  try { receivers.value = (await listReceivers(keyword)) || [] } catch (err) { showError(err) }
}

function canReverse(row) {
  return (row.txnType === 'IN' || row.txnType === 'OUT') && !row.reversed
}

const reverseVisible = ref(false)
const current = ref(null)
const reason = ref('')
const saving = ref(false)
function openReverse(row) { current.value = row; reason.value = ''; reverseVisible.value = true }
async function submitReverse() {
  if (!reason.value.trim()) { showError('冲销必须填写原因'); return }
  saving.value = true
  try {
    await reverseTransaction(current.value.id, reason.value.trim())
    showSuccess('冲销成功')
    reverseVisible.value = false
    load()
  } catch (err) {
    showError(err)
  } finally { saving.value = false }
}

onMounted(async () => {
  try { consumables.value = await fetchAllPages(listConsumables) } catch (err) { showError(err) }
  searchReceivers('')
  load()
})
</script>
