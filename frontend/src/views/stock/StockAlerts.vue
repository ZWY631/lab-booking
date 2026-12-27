<template>
  <el-card class="page-card">
    <el-tabs v-model="tab" @tab-change="onTab">
      <el-tab-pane name="current">
        <template #label>
          <el-badge :value="total" :hidden="!total" :max="99">当前预警</el-badge>
        </template>
        <div class="toolbar">
          <el-input v-model="keyword" placeholder="耗材编号 / 名称" clearable style="width: 220px" @keyup.enter="() => { page = 1; load() }" />
          <el-button type="primary" @click="() => { page = 1; load() }">查询</el-button>
          <el-button @click="load">刷新</el-button>
        </div>
        <el-alert v-if="loaded && !loadError && total > 0" type="warning" show-icon :closable="false" class="rule-tip" :title="`有 ${total} 种耗材当前库存已达到或低于预警阈值，请安排入库。`" />
        <el-table v-loading="loading" :data="rows" border stripe>
          <el-table-column prop="consumableCode" label="耗材编号" width="140" />
          <el-table-column prop="consumableName" label="名称" min-width="150" />
          <el-table-column label="当前库存" width="120"><template #default="{ row }"><span class="warn">{{ row.stockQty }}</span> {{ row.unit }}</template></el-table-column>
          <el-table-column label="预警阈值" width="120"><template #default="{ row }">{{ row.warningThreshold }} {{ row.unit }}</template></el-table-column>
          <el-table-column label="缺口（阈值 − 库存）" width="160"><template #default="{ row }">{{ row.shortage }} {{ row.unit }}</template></el-table-column>
          <el-table-column prop="alertSince" label="预警开始时间" width="180"><template #default="{ row }">{{ row.alertSince || '—' }}</template></el-table-column>
          <el-table-column label="操作" width="100">
            <template #default="{ row }"><el-button link type="primary" @click="router.push({ path: '/admin/stock-in', query: { consumableId: row.consumableId } })">去入库</el-button></template>
          </el-table-column>
          <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" empty-text="当前没有库存预警" /></template>
        </el-table>
        <Pager v-model:page="page" v-model:size="size" :total="total" @change="load" />
        <p class="muted">预警条件：启用的耗材当前库存 ≤ 预警阈值（等于阈值时也预警）。入库或冲销使库存大于阈值后，预警自动解除。</p>
      </el-tab-pane>

      <el-tab-pane label="预警历史" name="history">
        <div class="toolbar">
          <el-select v-model="hQuery.status" placeholder="状态" clearable style="width: 140px">
            <el-option label="预警中" value="OPEN" />
            <el-option label="已解除" value="RESOLVED" />
          </el-select>
          <el-button type="primary" @click="() => { hQuery.page = 1; loadHistory() }">查询</el-button>
        </div>
        <el-table v-loading="hLoading" :data="hRows" border stripe>
          <el-table-column label="耗材" min-width="160"><template #default="{ row }">{{ row.consumableCode }} {{ row.consumableName }}</template></el-table-column>
          <el-table-column prop="stockQty" label="发生时库存" width="110" />
          <el-table-column prop="thresholdQty" label="发生时阈值" width="110" />
          <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 'OPEN' ? 'danger' : 'success'" size="small">{{ row.status === 'OPEN' ? '预警中' : '已解除' }}</el-tag></template></el-table-column>
          <el-table-column prop="createdAt" label="发生时间" width="180" />
          <el-table-column prop="resolvedAt" label="解除时间" width="180"><template #default="{ row }">{{ row.resolvedAt || '—' }}</template></el-table-column>
          <template #empty><LoadErrorEmpty :loaded="hLoaded" :error="hError" :kind="hErrorKind" /></template>
        </el-table>
        <Pager v-model:page="hQuery.page" v-model:size="hQuery.size" :total="hTotal" @change="loadHistory" />
      </el-tab-pane>
    </el-tabs>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { listStockAlerts, listStockAlertHistory } from '../../api/stock'
import { showError, messageOf } from '../../utils/feedback'

const router = useRouter()
const tab = ref('current')
const keyword = ref('')
const page = ref(1)
const size = ref(10)
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')
async function load() {
  loading.value = true
  try {
    const data = await listStockAlerts({ keyword: keyword.value, page: page.value, size: size.value })
    rows.value = data?.list || []
    total.value = data?.total || 0
    loadError.value = ''
  } catch (err) {
    rows.value = []; total.value = 0
    loadError.value = messageOf(err); loadErrorKind.value = err?.kind || ''
    showError(err)
  } finally { loading.value = false; loaded.value = true }
}

const hQuery = reactive({ status: '', page: 1, size: 10 })
const hRows = ref([])
const hTotal = ref(0)
const hLoading = ref(false)
const hLoaded = ref(false)
const hError = ref('')
const hErrorKind = ref('')
async function loadHistory() {
  hLoading.value = true
  try {
    const data = await listStockAlertHistory({ ...hQuery })
    hRows.value = data?.list || []
    hTotal.value = data?.total || 0
    hError.value = ''
  } catch (err) {
    hRows.value = []; hTotal.value = 0
    hError.value = messageOf(err); hErrorKind.value = err?.kind || ''
    showError(err)
  } finally { hLoading.value = false; hLoaded.value = true }
}
function onTab(name) { if (name === 'history' && !hLoaded.value) loadHistory() }
onMounted(load)
</script>

<style scoped>
.warn { color: #f56c6c; font-weight: 600; }
:deep(.el-badge__content.is-fixed) { top: 8px; right: 0; }
</style>
