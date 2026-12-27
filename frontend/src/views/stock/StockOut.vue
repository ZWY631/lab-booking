<template>
  <el-card class="page-card" header="耗材出库">
    <el-alert type="info" :closable="false" show-icon class="rule-tip" title="出库不设线上领用申请和审批：领用人线下提出领用，管理员核对发放后在此登记。出库数量不能超过当前库存。" />
    <el-form ref="formRef" :model="form" :rules="rules" label-width="120px" style="max-width: 560px">
      <el-form-item label="耗材" prop="consumableId">
        <el-select v-model="form.consumableId" filterable placeholder="选择启用的耗材" style="width: 100%" @change="result = null">
          <el-option v-for="c in consumables" :key="c.id" :label="`${c.consumableCode} ${c.consumableName}`" :value="c.id" />
        </el-select>
        <span v-if="selected" class="muted">当前库存：{{ selected.stockQty }} {{ selected.unit }}，预警阈值：{{ selected.warningThreshold }}</span>
      </el-form-item>
      <el-form-item label="出库数量" prop="quantity">
        <el-input-number v-model="form.quantity" :min="0" :precision="2" :step="1" />
        <span v-if="selected" style="margin-left: 8px">{{ selected.unit }}</span>
      </el-form-item>
      <el-form-item label="领用人" prop="receiverId">
        <el-select v-model="form.receiverId" filterable remote :remote-method="searchReceivers" placeholder="按账号、姓名、学号/工号搜索学生或教师" style="width: 100%">
          <el-option v-for="u in receivers" :key="u.id" :label="`${u.realName}（${u.username}，${roleLabel(u.roleCode)}）`" :value="u.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="用途"><el-input v-model="form.purpose" maxlength="255" /></el-form-item>
      <el-form-item label="关联预约">
        <el-select v-model="form.reservationId" filterable remote clearable :remote-method="searchReservations" placeholder="可选，按预约编号或申请人搜索" style="width: 100%">
          <el-option v-for="r in reservations" :key="r.id" :label="`${r.reservationNo} ${r.equipmentName} ${r.applicantName} ${r.startTime}`" :value="r.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" maxlength="500" /></el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="submit">登记出库</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-alert v-if="result?.warning" type="warning" show-icon :closable="false" title="出库后该耗材库存已达到或低于预警阈值，请及时补充。" style="max-width: 640px; margin-bottom: 12px" />
    <el-descriptions v-if="result" title="出库结果" :column="2" border style="max-width: 640px">
      <el-descriptions-item label="流水编号">{{ result.transaction?.txnNo }}</el-descriptions-item>
      <el-descriptions-item label="出库数量">{{ result.transaction?.quantity }}</el-descriptions-item>
      <el-descriptions-item label="变动前库存">{{ result.transaction?.beforeQty }}</el-descriptions-item>
      <el-descriptions-item label="变动后库存">{{ result.stockQty }}</el-descriptions-item>
      <el-descriptions-item label="预警状态"><el-tag :type="result.warning ? 'danger' : 'success'" size="small">{{ result.warning ? '预警' : '正常' }}</el-tag></el-descriptions-item>
    </el-descriptions>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listConsumables } from '../../api/consumable'
import { fetchAllPages } from '../../api/paging'
import { stockOut, listReceivers } from '../../api/stock'
import { listAllReservations } from '../../api/reservation'
import { roleLabel } from '../../constants/roles'
import { showError, showSuccess } from '../../utils/feedback'

const consumables = ref([])
const receivers = ref([])
const reservations = ref([])
const formRef = ref()
const saving = ref(false)
const result = ref(null)
const form = reactive({ consumableId: '', quantity: null, receiverId: '', purpose: '', reservationId: '', remark: '' })
const selected = computed(() => consumables.value.find((c) => c.id === form.consumableId))
const rules = {
  consumableId: [{ required: true, message: '请选择耗材', trigger: 'change' }],
  quantity: [{ validator: (_, v, cb) => (v > 0 ? cb() : cb(new Error('出库数量必须大于 0'))), trigger: 'change' }],
  receiverId: [{ required: true, message: '请选择领用人', trigger: 'change' }],
}
function reset() { formRef.value.resetFields(); form.purpose = ''; form.remark = ''; result.value = null }

async function loadConsumables() {
  try { consumables.value = await fetchAllPages(listConsumables, { status: 'ACTIVE' }) } catch (err) { showError(err) }
}
async function searchReceivers(keyword) {
  try { receivers.value = (await listReceivers(keyword)) || [] } catch (err) { showError(err) }
}
async function searchReservations(keyword) {
  try { reservations.value = await fetchAllPages(listAllReservations, { applicantKeyword: keyword || undefined }) } catch (err) { showError(err) }
}

async function submit() {
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    const body = { consumableId: form.consumableId, quantity: form.quantity, receiverId: form.receiverId, purpose: form.purpose || null, remark: form.remark || null }
    if (form.reservationId) body.reservationId = form.reservationId
    result.value = await stockOut(body)
    showSuccess('出库成功')
    form.quantity = null
    loadConsumables()
  } catch (err) {
    // 库存不足等失败：显示后端返回的提示
    showError(err)
  } finally { saving.value = false }
}
onMounted(() => { loadConsumables(); searchReceivers(''); searchReservations('') })
</script>
