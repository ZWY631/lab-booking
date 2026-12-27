<template>
  <el-card class="page-card">
    <el-tabs v-model="tab">
      <el-tab-pane label="设备利用率" name="util">
        <div class="toolbar">
          <el-date-picker v-model="uRange" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" :clearable="false" />
          <el-select v-model="uQuery.labId" placeholder="实验室" clearable style="width: 190px">
            <el-option v-for="l in labs" :key="l.id" :label="l.labName" :value="l.id" />
          </el-select>
          <el-select v-model="uQuery.equipmentId" placeholder="设备" clearable filterable style="width: 220px">
            <el-option v-for="e in equipments" :key="e.id" :label="`${e.equipmentCode} ${e.equipmentName}`" :value="e.id" />
          </el-select>
          <el-select v-model="uQuery.sortBy" style="width: 150px">
            <el-option label="按设备编号" value="equipmentCode" />
            <el-option label="按利用率" value="utilization" />
          </el-select>
          <el-select v-model="uQuery.order" style="width: 100px">
            <el-option label="升序" value="asc" />
            <el-option label="降序" value="desc" />
          </el-select>
          <el-button type="primary" @click="loadUtil">统计</el-button>
        </div>
        <p class="muted">设备利用率 = 实际使用时长 ÷（统计天数 × 每日可开放时长）× 100%。只统计已登记结束使用的记录；实际使用超过预约时段时利用率可能超过 100%，照实显示。</p>
        <el-descriptions v-if="util?.summary" :column="5" border size="small" style="margin-bottom: 12px">
          <el-descriptions-item label="统计天数">{{ util.days }}</el-descriptions-item>
          <el-descriptions-item label="实际使用时长合计">{{ util.summary.usedHours }} 小时</el-descriptions-item>
          <el-descriptions-item label="可开放时长合计">{{ util.summary.availableHours }} 小时</el-descriptions-item>
          <el-descriptions-item label="汇总利用率">{{ util.summary.utilization }}%</el-descriptions-item>
          <el-descriptions-item label="爽约次数合计">{{ util.summary.noShowCount }}</el-descriptions-item>
        </el-descriptions>
        <el-table v-loading="uLoading" :data="util?.items || []" border stripe>
          <el-table-column prop="equipmentCode" label="设备编号" width="130" sortable />
          <el-table-column prop="equipmentName" label="设备名称" min-width="140" />
          <el-table-column prop="labName" label="实验室" min-width="140" />
          <el-table-column prop="dailyOpenHours" label="每日可开放(小时)" width="140" />
          <el-table-column prop="usedHours" label="实际使用(小时)" width="130" sortable />
          <el-table-column prop="availableHours" label="可开放时长(小时)" width="140" />
          <el-table-column prop="utilization" label="利用率" width="200" sortable>
            <template #default="{ row }">
              <el-progress :percentage="Math.min(Number(row.utilization) || 0, 100)" :format="() => row.utilization + '%'" />
            </template>
          </el-table-column>
          <el-table-column prop="reservedHours" label="预约时长(小时)" width="130" sortable />
          <el-table-column prop="noShowCount" label="爽约次数" width="100" sortable />
          <template #empty><LoadErrorEmpty :loaded="uLoaded" :error="uError" :kind="uErrorKind" /></template>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="耗材消耗" name="cons">
        <div class="toolbar">
          <el-date-picker v-model="cRange" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" :clearable="false" />
          <el-select v-model="cQuery.categoryId" placeholder="分类" clearable style="width: 170px">
            <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
          <el-select v-model="cQuery.consumableId" placeholder="耗材" clearable filterable style="width: 220px">
            <el-option v-for="c in consumables" :key="c.id" :label="`${c.consumableCode} ${c.consumableName}`" :value="c.id" />
          </el-select>
          <el-select v-model="cQuery.groupBy" style="width: 170px">
            <el-option label="按耗材" value="CONSUMABLE" />
            <el-option label="按领用人" value="RECEIVER" />
            <el-option label="按领用人角色" value="RECEIVER_ROLE" />
          </el-select>
          <el-select v-model="cQuery.sortBy" style="width: 150px" clearable placeholder="排序字段">
            <el-option label="按耗材编号" value="consumableCode" />
            <el-option label="按消耗量" value="consumption" />
          </el-select>
          <el-select v-model="cQuery.order" style="width: 100px">
            <el-option label="升序" value="asc" />
            <el-option label="降序" value="desc" />
          </el-select>
          <el-button type="primary" @click="loadCons">统计</el-button>
        </div>
        <p class="muted">消耗量 = 统计范围内出库数量合计 − 出库冲销数量合计。入库和入库冲销不计入消耗；不同计量单位的耗材不合并求和。</p>
        <el-table v-loading="cLoading" :data="cons?.items || []" border stripe>
          <el-table-column prop="consumableCode" label="耗材编号" width="130" sortable />
          <el-table-column prop="consumableName" label="名称" min-width="140" />
          <el-table-column prop="unit" label="单位" width="80" />
          <el-table-column v-if="consGroup === 'RECEIVER'" prop="receiverName" label="领用人" width="120" />
          <el-table-column v-if="consGroup !== 'CONSUMABLE'" label="领用人角色" width="110"><template #default="{ row }">{{ roleLabel(row.receiverRoleCode) }}</template></el-table-column>
          <el-table-column prop="outQty" label="出库数量" width="110" sortable />
          <el-table-column prop="outReverseQty" label="出库冲销数量" width="120" />
          <el-table-column prop="consumption" label="消耗量" width="110" sortable />
          <el-table-column v-if="consGroup === 'CONSUMABLE'" prop="inQty" label="入库数量" width="110" />
          <el-table-column v-if="consGroup === 'CONSUMABLE'" prop="stockQty" label="当前库存" width="110" />
          <template #empty><LoadErrorEmpty :loaded="cLoaded" :error="cError" :kind="cErrorKind" /></template>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import { roleLabel } from '../../constants/roles'
import { getEquipmentUtilization, getConsumableConsumption } from '../../api/stats'
import { fetchAllPages } from '../../api/paging'
import { listEquipment, listLaboratories } from '../../api/equipment'
import { listConsumables, listConsumableCategories } from '../../api/consumable'
import { showError, messageOf } from '../../utils/feedback'
import { todayStr, addDays } from '../../utils/time'

const tab = ref('util')
const defaultRange = () => [addDays(todayStr(), -29), todayStr()]

const uRange = ref(defaultRange())
const uQuery = reactive({ labId: '', equipmentId: '', sortBy: 'equipmentCode', order: 'asc' })
const util = ref(null)
const uLoading = ref(false)
const uLoaded = ref(false)
const uError = ref('')
const uErrorKind = ref('')
const labs = ref([])
const equipments = ref([])

function checkRange(r) {
  if (!r || !r[0] || !r[1]) { showError('请选择统计时间范围'); return false }
  if (r[0] > r[1]) { showError('统计开始日期不能晚于结束日期'); return false }
  return true
}

async function loadUtil() {
  if (!checkRange(uRange.value)) return
  uLoading.value = true
  try {
    util.value = await getEquipmentUtilization({ startDate: uRange.value[0], endDate: uRange.value[1], ...uQuery })
    uError.value = ''
  } catch (err) {
    util.value = null
    uError.value = messageOf(err); uErrorKind.value = err?.kind || ''
    showError(err)
  } finally { uLoading.value = false; uLoaded.value = true }
}

const cRange = ref(defaultRange())
const cQuery = reactive({ categoryId: '', consumableId: '', groupBy: 'CONSUMABLE', sortBy: '', order: 'asc' })
const cons = ref(null)
const consGroup = ref('CONSUMABLE')
const cLoading = ref(false)
const cLoaded = ref(false)
const cError = ref('')
const cErrorKind = ref('')
const categories = ref([])
const consumables = ref([])

async function loadCons() {
  if (!checkRange(cRange.value)) return
  cLoading.value = true
  try {
    cons.value = await getConsumableConsumption({ startDate: cRange.value[0], endDate: cRange.value[1], ...cQuery })
    consGroup.value = cons.value?.groupBy || cQuery.groupBy
    cError.value = ''
  } catch (err) {
    cons.value = null
    cError.value = messageOf(err); cErrorKind.value = err?.kind || ''
    showError(err)
  } finally { cLoading.value = false; cLoaded.value = true }
}

onMounted(async () => {
  const results = await Promise.allSettled([
    listLaboratories(),
    fetchAllPages(listEquipment, { status: 'ALL' }),
    listConsumableCategories(),
    fetchAllPages(listConsumables),
  ])
  if (results[0].status === 'fulfilled') labs.value = results[0].value || []
  if (results[1].status === 'fulfilled') equipments.value = results[1].value || []
  if (results[2].status === 'fulfilled') categories.value = results[2].value || []
  if (results[3].status === 'fulfilled') consumables.value = results[3].value || []
  const failed = results.find((r) => r.status === 'rejected')
  if (failed) showError(failed.reason)
  loadUtil()
  loadCons()
})
</script>
