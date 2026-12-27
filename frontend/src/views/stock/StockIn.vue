<template>
  <el-card class="page-card" header="耗材入库">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="120px" style="max-width: 560px">
      <el-form-item label="耗材" prop="consumableId">
        <el-select v-model="form.consumableId" filterable placeholder="选择启用的耗材" style="width: 100%" @change="onSelect">
          <el-option v-for="c in consumables" :key="c.id" :label="`${c.consumableCode} ${c.consumableName}`" :value="c.id" />
        </el-select>
        <span v-if="selected" class="muted">当前库存：{{ selected.stockQty }} {{ selected.unit }}，预警阈值：{{ selected.warningThreshold }}</span>
      </el-form-item>
      <el-form-item label="入库数量" prop="quantity">
        <el-input-number v-model="form.quantity" :min="0" :precision="2" :step="1" />
        <span v-if="selected" style="margin-left: 8px">{{ selected.unit }}</span>
      </el-form-item>
      <el-form-item label="来源 / 供应商"><el-input v-model="form.source" maxlength="255" /></el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" maxlength="500" /></el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="submit">登记入库</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-descriptions v-if="result" title="入库结果" :column="2" border style="max-width: 640px">
      <el-descriptions-item label="流水编号">{{ result.transaction?.txnNo }}</el-descriptions-item>
      <el-descriptions-item label="入库数量">{{ result.transaction?.quantity }}</el-descriptions-item>
      <el-descriptions-item label="变动前库存">{{ result.transaction?.beforeQty }}</el-descriptions-item>
      <el-descriptions-item label="变动后库存">{{ result.stockQty }}</el-descriptions-item>
      <el-descriptions-item label="预警状态"><el-tag :type="result.warning ? 'danger' : 'success'" size="small">{{ result.warning ? '预警' : '正常' }}</el-tag></el-descriptions-item>
    </el-descriptions>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { listConsumables } from '../../api/consumable'
import { fetchAllPages } from '../../api/paging'
import { stockIn } from '../../api/stock'
import { showError, showSuccess } from '../../utils/feedback'

const route = useRoute()
const consumables = ref([])
const formRef = ref()
const saving = ref(false)
const result = ref(null)
const form = reactive({ consumableId: '', quantity: null, source: '', remark: '' })
const selected = computed(() => consumables.value.find((c) => c.id === form.consumableId))
const rules = {
  consumableId: [{ required: true, message: '请选择耗材', trigger: 'change' }],
  quantity: [{ validator: (_, v, cb) => (v > 0 ? cb() : cb(new Error('入库数量必须大于 0'))), trigger: 'change' }],
}
function onSelect() { result.value = null }
function reset() { formRef.value.resetFields(); form.source = ''; form.remark = ''; result.value = null }

async function loadConsumables() {
  try { consumables.value = await fetchAllPages(listConsumables, { status: 'ACTIVE' }) } catch (err) { showError(err) }
}
async function submit() {
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    result.value = await stockIn({ consumableId: form.consumableId, quantity: form.quantity, source: form.source || null, remark: form.remark || null })
    showSuccess('入库成功')
    form.quantity = null
    loadConsumables()
  } catch (err) {
    showError(err)
  } finally { saving.value = false }
}
onMounted(() => {
  if (route.query.consumableId) form.consumableId = Number(route.query.consumableId)
  loadConsumables()
})
</script>
