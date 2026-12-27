<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="设备编号 / 名称 / 型号" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="query.labId" placeholder="所属实验室" clearable style="width: 200px">
        <el-option v-for="l in labs" :key="l.id" :label="l.labName" :value="l.id" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态（默认只看可用）" clearable style="width: 190px">
        <el-option label="全部状态" value="ALL" />
        <el-option v-for="o in optionsOf(EQUIPMENT_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="equipmentCode" label="设备编号" width="130" />
      <el-table-column prop="equipmentName" label="设备名称" min-width="140" />
      <el-table-column prop="model" label="型号" min-width="120" />
      <el-table-column prop="labName" label="所属实验室" min-width="140" />
      <el-table-column prop="location" label="存放位置" min-width="120" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }"><StatusTag :dict="EQUIPMENT_STATUS" :value="row.status" /></template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push('/equipment/' + row.id)">查看占用时段</el-button>
          <el-button v-if="auth.can('reservation:apply')" link type="success" :disabled="row.status !== 'AVAILABLE'" @click="router.push({ path: '/reservations/apply', query: { equipmentId: row.id } })">预约</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { EQUIPMENT_STATUS, optionsOf } from '../../constants/status'
import { listEquipment, listLaboratories } from '../../api/equipment'
import { useAuthStore } from '../../stores/auth'
import { showError, messageOf } from '../../utils/feedback'

const router = useRouter()
const auth = useAuthStore()
const query = reactive({ keyword: '', labId: '', status: '', page: 1, size: 10 })
const rows = ref([])
const total = ref(0)
const labs = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')

async function load() {
  loading.value = true
  try {
    const data = await listEquipment({ ...query })
    rows.value = data?.list || []
    total.value = data?.total || 0
    loadError.value = ''
  } catch (err) {
    rows.value = []
    total.value = 0
    loadError.value = messageOf(err)
    loadErrorKind.value = err?.kind || ''
    showError(err)
  } finally {
    loading.value = false
    loaded.value = true
  }
}
function search() { query.page = 1; load() }
function reset() { Object.assign(query, { keyword: '', labId: '', status: '', page: 1 }); load() }

onMounted(async () => {
  try { labs.value = (await listLaboratories()) || [] } catch (err) { showError(err) }
  load()
})
</script>
