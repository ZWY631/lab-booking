<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="耗材编号 / 名称 / 规格" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="query.categoryId" placeholder="分类" clearable style="width: 180px">
        <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 130px">
        <el-option v-for="o in optionsOf(CONSUMABLE_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-checkbox v-model="query.warningOnly">只看预警</el-checkbox>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <span class="spacer" />
      <el-button type="success" @click="openForm()">新增耗材</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe :row-class-name="({ row }) => (row.warning ? 'warning-row' : '')">
      <el-table-column prop="consumableCode" label="耗材编号" width="130" />
      <el-table-column prop="consumableName" label="名称" min-width="130" />
      <el-table-column prop="specification" label="规格" min-width="110" />
      <el-table-column prop="categoryName" label="分类" width="120" />
      <el-table-column prop="unit" label="单位" width="70" />
      <el-table-column prop="stockQty" label="当前库存" width="90" />
      <el-table-column prop="warningThreshold" label="预警阈值" width="90" />
      <el-table-column label="预警" width="90">
        <template #default="{ row }"><el-tag v-if="row.warning" type="danger" size="small">预警</el-tag><span v-else class="muted">正常</span></template>
      </el-table-column>
      <el-table-column prop="location" label="存放位置" min-width="110" />
      <el-table-column label="状态" width="80"><template #default="{ row }"><StatusTag :dict="CONSUMABLE_STATUS" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row)">修改</el-button>
          <el-button link type="warning" @click="openThreshold(row)">设置阈值</el-button>
          <el-button link :type="row.status === 'ACTIVE' ? 'info' : 'success'" @click="toggleStatus(row)">{{ row.status === 'ACTIVE' ? '停用' : '启用' }}</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <p class="muted">预警条件：启用的耗材当前库存 ≤ 预警阈值。新增耗材初始库存为 0，库存只能通过入库、出库和冲销变化。有出入库流水的耗材不能删除，只能停用。</p>
  </el-card>

  <el-dialog v-model="formVisible" :title="form.id ? '修改耗材' : '新增耗材'" width="560px" destroy-on-close>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
      <el-form-item label="耗材编号" prop="consumableCode"><el-input v-model="form.consumableCode" maxlength="50" /></el-form-item>
      <el-form-item label="名称" prop="consumableName"><el-input v-model="form.consumableName" maxlength="100" /></el-form-item>
      <el-form-item label="规格"><el-input v-model="form.specification" maxlength="100" /></el-form-item>
      <el-form-item label="计量单位" prop="unit"><el-input v-model="form.unit" maxlength="16" /></el-form-item>
      <el-form-item label="分类">
        <el-select v-model="form.categoryId" clearable placeholder="请选择" style="width: 100%">
          <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="存放位置"><el-input v-model="form.location" maxlength="200" /></el-form-item>
      <el-form-item label="预警阈值" prop="warningThreshold">
        <el-input-number v-model="form.warningThreshold" :min="0" :precision="2" :step="1" />
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" maxlength="500" /></el-form-item>
      <p v-if="!form.id" class="muted">初始库存为 0，请通过“耗材入库”增加库存。</p>
    </el-form>
    <template #footer>
      <el-button @click="formVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="thresholdVisible" title="设置预警阈值" width="420px">
    <p>{{ thresholdRow?.consumableCode }} {{ thresholdRow?.consumableName }}　当前库存：{{ thresholdRow?.stockQty }} {{ thresholdRow?.unit }}</p>
    <el-input-number v-model="threshold" :min="0" :precision="2" />
    <p class="muted">当前库存 ≤ 预警阈值时预警。</p>
    <template #footer>
      <el-button @click="thresholdVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveThreshold">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { CONSUMABLE_STATUS, optionsOf } from '../../constants/status'
import { listConsumables, listConsumableCategories, createConsumable, updateConsumable, changeConsumableStatus, deleteConsumable } from '../../api/consumable'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const query = reactive({ keyword: '', categoryId: '', status: '', warningOnly: false, page: 1, size: 10 })
const rows = ref([])
const total = ref(0)
const categories = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')
const saving = ref(false)

async function load() {
  loading.value = true
  try {
    const q = { ...query }
    if (!q.warningOnly) delete q.warningOnly
    const data = await listConsumables(q)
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
function reset() { Object.assign(query, { keyword: '', categoryId: '', status: '', warningOnly: false, page: 1 }); load() }

const formVisible = ref(false)
const formRef = ref()
const emptyForm = () => ({ id: null, consumableCode: '', consumableName: '', specification: '', unit: '', categoryId: '', location: '', warningThreshold: 0, remark: '' })
const form = reactive(emptyForm())
const rules = {
  consumableCode: [{ required: true, message: '请输入耗材编号', trigger: 'blur' }],
  consumableName: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  unit: [{ required: true, message: '请输入计量单位', trigger: 'blur' }],
  warningThreshold: [{ validator: (_, v, cb) => (v === null || v === undefined || v < 0 ? cb(new Error('预警阈值须大于或等于 0')) : cb()), trigger: 'change' }],
}
function openForm(row) {
  Object.assign(form, emptyForm())
  if (row) Object.assign(form, { id: row.id, consumableCode: row.consumableCode, consumableName: row.consumableName, specification: row.specification, unit: row.unit, categoryId: row.categoryId ?? '', location: row.location, warningThreshold: Number(row.warningThreshold), remark: row.remark })
  formVisible.value = true
}
function bodyOf(f) {
  return { consumableCode: f.consumableCode, consumableName: f.consumableName, unit: f.unit, specification: f.specification || null, categoryId: f.categoryId || null, location: f.location || null, warningThreshold: f.warningThreshold, remark: f.remark || null }
}
async function save() {
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    if (form.id) await updateConsumable(form.id, bodyOf(form))
    else await createConsumable(bodyOf(form))
    showSuccess('保存成功')
    formVisible.value = false
    load()
  } catch (err) { showError(err) } finally { saving.value = false }
}

const thresholdVisible = ref(false)
const thresholdRow = ref(null)
const threshold = ref(0)
function openThreshold(row) { thresholdRow.value = row; threshold.value = Number(row.warningThreshold); thresholdVisible.value = true }
async function saveThreshold() {
  if (threshold.value === null || threshold.value < 0) { showError('预警阈值须大于或等于 0'); return }
  saving.value = true
  try {
    // 接口说明 10.6：阈值随耗材信息整体提交
    const r = thresholdRow.value
    await updateConsumable(r.id, bodyOf({ ...r, categoryId: r.categoryId ?? '', warningThreshold: threshold.value }))
    showSuccess('预警阈值已保存')
    thresholdVisible.value = false
    load()
  } catch (err) { showError(err) } finally { saving.value = false }
}

async function toggleStatus(row) {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  try { await ElMessageBox.confirm(`确定${next === 'DISABLED' ? '停用' : '启用'}耗材 ${row.consumableName} 吗？`, '提示', { type: 'warning' }) } catch { return }
  try {
    await changeConsumableStatus(row.id, next)
    showSuccess('操作成功')
    load()
  } catch (err) { showError(err) }
}

async function onDelete(row) {
  try { await ElMessageBox.confirm(`确定删除耗材 ${row.consumableCode} ${row.consumableName} 吗？`, '删除耗材', { type: 'warning' }) } catch { return }
  try {
    await deleteConsumable(row.id)
    showSuccess('删除成功')
    load()
  } catch (err) { showError(err) }
}

onMounted(async () => {
  try { categories.value = (await listConsumableCategories()) || [] } catch (err) { showError(err) }
  load()
})
</script>

<style>
.el-table .warning-row { --el-table-tr-bg-color: #fef0f0; }
</style>
