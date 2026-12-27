<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="耗材编号 / 名称 / 规格" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="query.categoryId" placeholder="分类" clearable style="width: 180px">
        <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>
    <p class="muted">耗材目录与当前库存（只读）。领用耗材请线下向实验室管理员提出。</p>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="consumableCode" label="耗材编号" width="130" />
      <el-table-column prop="consumableName" label="名称" min-width="140" />
      <el-table-column prop="specification" label="规格" min-width="120" />
      <el-table-column prop="categoryName" label="分类" width="130" />
      <el-table-column prop="unit" label="计量单位" width="90" />
      <el-table-column prop="stockQty" label="当前库存" width="100" />
      <el-table-column prop="location" label="存放位置" min-width="120" />
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { listConsumables, listConsumableCategories } from '../../api/consumable'
import { showError, messageOf } from '../../utils/feedback'

const query = reactive({ keyword: '', categoryId: '', page: 1, size: 10 })
const rows = ref([])
const total = ref(0)
const categories = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')
async function load() {
  loading.value = true
  try {
    const data = await listConsumables({ ...query })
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
function reset() { Object.assign(query, { keyword: '', categoryId: '', page: 1 }); load() }
onMounted(async () => {
  try { categories.value = (await listConsumableCategories()) || [] } catch (err) { showError(err) }
  load()
})
</script>
