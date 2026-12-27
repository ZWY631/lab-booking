<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="设备编号 / 名称 / 型号" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="query.labId" placeholder="所属实验室" clearable style="width: 200px">
        <el-option v-for="l in labs" :key="l.id" :label="l.labName" :value="l.id" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 150px">
        <el-option v-for="o in optionsOf(EQUIPMENT_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <span class="spacer" />
      <el-button type="success" @click="openForm()">新增设备</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="equipmentCode" label="设备编号" width="130" />
      <el-table-column prop="equipmentName" label="设备名称" min-width="140" />
      <el-table-column prop="model" label="型号" min-width="110" />
      <el-table-column prop="labName" label="所属实验室" min-width="140" />
      <el-table-column prop="location" label="存放位置" min-width="110" />
      <el-table-column prop="dailyOpenHours" label="每日可开放时长(小时)" width="160" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }"><StatusTag :dict="EQUIPMENT_STATUS" :value="row.status" /></template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row)">修改</el-button>
          <el-button link type="warning" @click="openStatus(row)">变更状态</el-button>
          <el-button link type="info" @click="router.push('/equipment/' + row.id)">占用时段</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <p class="muted">有预约或使用历史的设备不能删除，只能改为停用或报废。</p>
  </el-card>

  <el-dialog v-model="formVisible" :title="form.id ? '修改设备' : '新增设备'" width="560px" destroy-on-close>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="130px">
      <el-form-item label="设备编号" prop="equipmentCode"><el-input v-model="form.equipmentCode" maxlength="50" /></el-form-item>
      <el-form-item label="设备名称" prop="equipmentName"><el-input v-model="form.equipmentName" maxlength="100" /></el-form-item>
      <el-form-item label="型号" prop="model"><el-input v-model="form.model" maxlength="100" /></el-form-item>
      <el-form-item label="所属实验室" prop="labId">
        <el-select v-model="form.labId" placeholder="请选择" style="width: 100%">
          <el-option v-for="l in labs" :key="l.id" :label="l.labName" :value="l.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="存放位置" prop="location"><el-input v-model="form.location" maxlength="200" /></el-form-item>
      <el-form-item v-if="!form.id" label="设备状态" prop="status">
        <el-select v-model="form.status" style="width: 100%">
          <el-option v-for="o in optionsOf(EQUIPMENT_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="每日可开放时长" prop="dailyOpenHours">
        <el-input-number v-model="form.dailyOpenHours" :min="0.5" :max="24" :step="0.5" :precision="2" />
        <span class="muted" style="margin-left: 8px">小时，用于设备利用率统计的分母，默认 14</span>
      </el-form-item>
      <el-form-item label="说明" prop="description"><el-input v-model="form.description" type="textarea" maxlength="500" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="formVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="statusVisible" title="变更设备状态" width="460px">
    <p>设备：{{ statusRow?.equipmentCode }} {{ statusRow?.equipmentName }}</p>
    <el-radio-group v-model="newStatus">
      <el-radio v-for="o in optionsOf(EQUIPMENT_STATUS)" :key="o.value" :value="o.value">{{ o.label }}</el-radio>
    </el-radio-group>
    <p class="muted">只有“可用”的设备能被新预约。改为维修中、停用或报废时，系统不会自动取消已有预约。</p>
    <template #footer>
      <el-button @click="statusVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveStatus">确定</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="affectedVisible" title="状态已变更，以下预约需要处理" width="720px">
    <el-alert type="warning" :closable="false" show-icon title="该设备存在尚未开始的待审核或已通过预约。系统不会自动取消，请逐条取消并填写原因。" style="margin-bottom: 12px" />
    <el-table :data="affected" border size="small">
      <el-table-column prop="reservationNo" label="预约编号" />
      <el-table-column prop="applicantName" label="申请人" />
      <el-table-column prop="startTime" label="开始时间" />
      <el-table-column prop="endTime" label="结束时间" />
      <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="100"><template #default="{ row }"><el-button link type="danger" @click="cancelAffected(row)">取消预约</el-button></template></el-table-column>
    </el-table>
  </el-dialog>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { EQUIPMENT_STATUS, RESERVATION_STATUS, optionsOf } from '../../constants/status'
import { listEquipment, listLaboratories, createEquipment, updateEquipment, changeEquipmentStatus, deleteEquipment } from '../../api/equipment'
import { cancelReservationByAdmin } from '../../api/reservation'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const router = useRouter()
const query = reactive({ keyword: '', labId: '', status: 'ALL', page: 1, size: 10 })
const rows = ref([])
const total = ref(0)
const labs = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')
const saving = ref(false)

async function load() {
  loading.value = true
  try {
    const data = await listEquipment({ ...query })
    rows.value = data?.list || []
    total.value = data?.total || 0
    loadError.value = ''
  } catch (err) {
    rows.value = []; total.value = 0
    loadError.value = messageOf(err); loadErrorKind.value = err?.kind || ''
    showError(err)
  } finally {
    loading.value = false; loaded.value = true
  }
}
function search() { query.page = 1; load() }
function reset() { Object.assign(query, { keyword: '', labId: '', status: 'ALL', page: 1 }); load() }

const formVisible = ref(false)
const formRef = ref()
const emptyForm = () => ({ id: null, equipmentCode: '', equipmentName: '', model: '', labId: '', location: '', status: 'AVAILABLE', dailyOpenHours: 14, description: '' })
const form = reactive(emptyForm())
const rules = {
  equipmentCode: [{ required: true, message: '请输入设备编号', trigger: 'blur' }],
  equipmentName: [{ required: true, message: '请输入设备名称', trigger: 'blur' }],
  labId: [{ required: true, message: '请选择所属实验室', trigger: 'change' }],
}

function openForm(row) {
  Object.assign(form, emptyForm())
  if (row) Object.assign(form, { id: row.id, equipmentCode: row.equipmentCode, equipmentName: row.equipmentName, model: row.model, labId: row.labId, location: row.location, status: row.status, dailyOpenHours: Number(row.dailyOpenHours), description: row.description })
  formVisible.value = true
}

async function save() {
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    const body = { equipmentCode: form.equipmentCode, equipmentName: form.equipmentName, model: form.model || null, labId: form.labId, location: form.location || null, dailyOpenHours: form.dailyOpenHours, description: form.description || null }
    if (form.id) await updateEquipment(form.id, body)
    else await createEquipment({ ...body, status: form.status })
    showSuccess('保存成功')
    formVisible.value = false
    load()
  } catch (err) {
    showError(err)
  } finally {
    saving.value = false
  }
}

const statusVisible = ref(false)
const statusRow = ref(null)
const newStatus = ref('AVAILABLE')
function openStatus(row) { statusRow.value = row; newStatus.value = row.status; statusVisible.value = true }

const affectedVisible = ref(false)
const affected = ref([])
async function saveStatus() {
  saving.value = true
  try {
    const data = await changeEquipmentStatus(statusRow.value.id, newStatus.value)
    statusVisible.value = false
    showSuccess('状态已变更')
    if (data?.affectedReservations?.length) {
      affected.value = data.affectedReservations
      affectedVisible.value = true
    }
    load()
  } catch (err) {
    showError(err)
  } finally {
    saving.value = false
  }
}

async function cancelAffected(row) {
  try {
    const { value } = await ElMessageBox.prompt('请填写取消原因（必填）', '管理员取消预约', { inputValidator: (v) => (v && v.trim() ? true : '必须填写取消原因'), inputType: 'textarea' })
    await cancelReservationByAdmin(row.id, value.trim())
    showSuccess('取消成功')
    affected.value = affected.value.filter((r) => r.id !== row.id)
  } catch (err) {
    if (err === 'cancel' || err === 'close') return
    showError(err)
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除设备 ${row.equipmentCode} ${row.equipmentName} 吗？`, '删除设备', { type: 'warning' })
  } catch { return }
  try {
    await deleteEquipment(row.id)
    showSuccess('删除成功')
    load()
  } catch (err) {
    showError(err)
  }
}

onMounted(async () => {
  try { labs.value = (await listLaboratories()) || [] } catch (err) { showError(err) }
  load()
})
</script>
