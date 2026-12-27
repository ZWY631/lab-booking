<template>
  <el-card class="page-card">
    <el-tabs v-model="tab" @tab-change="onTab">
      <el-tab-pane label="使用登记" name="register">
        <div class="toolbar">
          <el-radio-group v-model="regStatus" @change="() => { regQuery.page = 1; loadReg() }">
            <el-radio-button value="APPROVED">已通过（待开始）</el-radio-button>
            <el-radio-button value="IN_USE">使用中（待结束）</el-radio-button>
          </el-radio-group>
          <el-date-picker v-model="regDate" type="date" value-format="YYYY-MM-DD" placeholder="预约日期" @change="() => { regQuery.page = 1; loadReg() }" />
          <el-button @click="loadReg">刷新</el-button>
        </div>
        <el-alert type="info" :closable="false" show-icon class="rule-tip" title="开始使用登记时间：预约开始时刻前 15 分钟起，至开始时刻后 30 分钟止。超过开始时刻 30 分钟仍未登记开始使用的，可登记爽约。" />
        <el-table v-loading="regLoading" :data="regRows" border stripe>
          <el-table-column prop="reservationNo" label="预约编号" width="150" />
          <el-table-column label="设备" min-width="150"><template #default="{ row }">{{ row.equipmentCode }} {{ row.equipmentName }}</template></el-table-column>
          <el-table-column prop="applicantName" label="预约人" width="110" />
          <el-table-column prop="startTime" label="预约开始" width="170" />
          <el-table-column prop="endTime" label="预约结束" width="170" />
          <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.status" /></template></el-table-column>
          <el-table-column label="操作" width="220" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-button v-if="row.status === 'APPROVED'" link type="success" @click="openStart(row)">开始使用</el-button>
              <el-button v-if="row.status === 'APPROVED'" link type="warning" @click="openNoShow(row)">登记爽约</el-button>
              <el-button v-if="row.status === 'IN_USE'" link type="success" @click="openFinish(row)">结束使用</el-button>
            </template>
          </el-table-column>
          <template #empty><LoadErrorEmpty :loaded="regLoaded" :error="regError" :kind="regErrorKind" /></template>
        </el-table>
        <Pager v-model:page="regQuery.page" v-model:size="regQuery.size" :total="regTotal" @change="loadReg" />
      </el-tab-pane>

      <el-tab-pane label="使用记录" name="records">
        <div class="toolbar">
          <el-select v-model="recQuery.equipmentId" placeholder="设备" clearable filterable style="width: 220px">
            <el-option v-for="e in equipments" :key="e.id" :label="`${e.equipmentCode} ${e.equipmentName}`" :value="e.id" />
          </el-select>
          <el-select v-model="recQuery.actualUserId" placeholder="实际使用人" clearable filterable remote :remote-method="searchUsers" style="width: 200px">
            <el-option v-for="u in users" :key="u.id" :label="`${u.realName}（${u.username}）`" :value="u.id" />
          </el-select>
          <el-date-picker v-model="recRange" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" />
          <el-checkbox v-model="recQuery.finished">只看已登记结束</el-checkbox>
          <el-button type="primary" @click="() => { recQuery.page = 1; loadRec() }">查询</el-button>
        </div>
        <el-table v-loading="recLoading" :data="recRows" border stripe>
          <el-table-column prop="reservationNo" label="预约编号" width="150" />
          <el-table-column label="设备" min-width="140"><template #default="{ row }">{{ row.equipmentCode }} {{ row.equipmentName }}</template></el-table-column>
          <el-table-column prop="applicantName" label="预约人" width="100" />
          <el-table-column prop="actualUserName" label="实际使用人" width="110" />
          <el-table-column prop="actualStartTime" label="实际开始" width="170" />
          <el-table-column prop="actualEndTime" label="实际结束" width="170"><template #default="{ row }">{{ row.actualEndTime || '—' }}</template></el-table-column>
          <el-table-column label="使用前状况" width="100"><template #default="{ row }"><StatusTag :dict="CONDITION_BEFORE" :value="row.conditionBefore" /></template></el-table-column>
          <el-table-column label="归还时状况" width="100"><template #default="{ row }"><StatusTag v-if="row.conditionAfter" :dict="CONDITION_AFTER" :value="row.conditionAfter" /><span v-else>—</span></template></el-table-column>
          <el-table-column prop="conditionNote" label="状况说明" min-width="120" show-overflow-tooltip />
          <el-table-column prop="startRegisteredByName" label="开始登记人" width="100" />
          <el-table-column prop="endRegisteredByName" label="结束登记人" width="100"><template #default="{ row }">{{ row.endRegisteredByName || '—' }}</template></el-table-column>
          <el-table-column label="预约状态" width="100"><template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.reservationStatus" /></template></el-table-column>
          <template #empty><LoadErrorEmpty :loaded="recLoaded" :error="recError" :kind="recErrorKind" /></template>
        </el-table>
        <Pager v-model:page="recQuery.page" v-model:size="recQuery.size" :total="recTotal" @change="loadRec" />
      </el-tab-pane>
    </el-tabs>
    <ReservationDetail v-model="detailVisible" :reservation-id="detailId" />
  </el-card>

  <el-dialog v-model="startVisible" title="登记开始使用" width="560px" destroy-on-close>
    <p>预约：{{ current?.reservationNo }}　{{ current?.equipmentName }}　{{ current?.startTime }} ～ {{ current?.endTime }}</p>
    <el-form :model="startForm" label-width="120px">
      <el-form-item label="实际使用人">
        <el-select v-model="startForm.actualUserId" filterable remote clearable :remote-method="searchUsers" placeholder="默认为预约人" style="width: 100%">
          <el-option v-for="u in users" :key="u.id" :label="`${u.realName}（${u.username}）`" :value="u.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="实际开始时间">
        <el-date-picker v-model="startForm.actualStartTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="默认当前时间" style="width: 100%" />
      </el-form-item>
      <el-form-item label="使用前设备状况">
        <el-radio-group v-model="startForm.conditionBefore">
          <el-radio v-for="o in optionsOf(CONDITION_BEFORE)" :key="o.value" :value="o.value">{{ o.label }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="状况说明" :required="startForm.conditionBefore === 'ABNORMAL'">
        <el-input v-model="startForm.conditionNote" type="textarea" maxlength="500" placeholder="设备状况异常时填写" />
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="startForm.remark" type="textarea" maxlength="500" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="startVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveStart">确认登记</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="finishVisible" title="登记结束使用" width="560px" destroy-on-close>
    <p>预约：{{ current?.reservationNo }}　{{ current?.equipmentName }}　{{ current?.startTime }} ～ {{ current?.endTime }}</p>
    <el-form :model="finishForm" label-width="120px">
      <el-form-item label="实际结束时间">
        <el-date-picker v-model="finishForm.actualEndTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="默认当前时间" style="width: 100%" />
      </el-form-item>
      <el-form-item label="归还时设备状况">
        <el-radio-group v-model="finishForm.conditionAfter">
          <el-radio v-for="o in optionsOf(CONDITION_AFTER)" :key="o.value" :value="o.value">{{ o.label }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="状况说明" :required="finishForm.conditionAfter !== 'NORMAL'">
        <el-input v-model="finishForm.conditionNote" type="textarea" maxlength="500" placeholder="异常或损坏时填写" />
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="finishForm.remark" type="textarea" maxlength="500" /></el-form-item>
    </el-form>
    <p class="muted">实际结束时间不得早于实际开始时间，不得晚于当前时刻。提前结束不释放剩余预约时段。</p>
    <template #footer>
      <el-button @click="finishVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveFinish">确认登记</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="noShowVisible" title="登记爽约" width="480px">
    <p>预约：{{ current?.reservationNo }}　{{ current?.applicantName }}　{{ current?.startTime }} ～ {{ current?.endTime }}</p>
    <el-input v-model="noShowNote" type="textarea" maxlength="500" placeholder="爽约说明（选填）" />
    <template #footer>
      <el-button @click="noShowVisible = false">取消</el-button>
      <el-button type="warning" :loading="saving" @click="saveNoShow">确认登记爽约</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import ReservationDetail from '../../components/ReservationDetail.vue'
import { RESERVATION_STATUS, CONDITION_BEFORE, CONDITION_AFTER, optionsOf } from '../../constants/status'
import { listAllReservations } from '../../api/reservation'
import { fetchAllPages } from '../../api/paging'
import { registerUsageStart, registerUsageEnd, registerNoShow, listAllUsageRecords } from '../../api/usage'
import { listEquipment } from '../../api/equipment'
import { listReceivers } from '../../api/stock'
import { showError, showSuccess, messageOf } from '../../utils/feedback'
import { USAGE_RULES } from '../../constants/bookingRules'

const tab = ref('register')
const saving = ref(false)
const equipments = ref([])
const users = ref([])

async function searchUsers(keyword) {
  try { users.value = (await listReceivers(keyword)) || [] } catch (err) { showError(err) }
}

// 登记列表：管理员全部预约接口按状态筛选
const regStatus = ref('APPROVED')
const regDate = ref('')
const regQuery = reactive({ page: 1, size: 10 })
const regRows = ref([])
const regTotal = ref(0)
const regLoading = ref(false)
const regLoaded = ref(false)
const regError = ref('')
const regErrorKind = ref('')

async function loadReg() {
  regLoading.value = true
  try {
    const data = await listAllReservations({ status: regStatus.value, startDate: regDate.value || undefined, endDate: regDate.value || undefined, ...regQuery })
    regRows.value = data?.list || []
    regTotal.value = data?.total || 0
    regError.value = ''
  } catch (err) {
    regRows.value = []; regTotal.value = 0
    regError.value = messageOf(err); regErrorKind.value = err?.kind || ''
    showError(err)
  } finally { regLoading.value = false; regLoaded.value = true }
}

const recQuery = reactive({ equipmentId: '', actualUserId: '', finished: false, page: 1, size: 10 })
const recRange = ref(null)
const recRows = ref([])
const recTotal = ref(0)
const recLoading = ref(false)
const recLoaded = ref(false)
const recError = ref('')
const recErrorKind = ref('')
async function loadRec() {
  recLoading.value = true
  try {
    const q = { ...recQuery, startDate: recRange.value?.[0], endDate: recRange.value?.[1] }
    if (!q.finished) delete q.finished
    const data = await listAllUsageRecords(q)
    recRows.value = data?.list || []
    recTotal.value = data?.total || 0
    recError.value = ''
  } catch (err) {
    recRows.value = []; recTotal.value = 0
    recError.value = messageOf(err); recErrorKind.value = err?.kind || ''
    showError(err)
  } finally { recLoading.value = false; recLoaded.value = true }
}
function onTab(name) { if (name === 'records' && !recLoaded.value) loadRec() }

const detailVisible = ref(false)
const detailId = ref(null)
function openDetail(row) { detailId.value = row.id; detailVisible.value = true }

const current = ref(null)
const startVisible = ref(false)
const startForm = reactive({ actualUserId: '', actualStartTime: '', conditionBefore: 'NORMAL', conditionNote: '', remark: '' })
function openStart(row) {
  current.value = row
  Object.assign(startForm, { actualUserId: '', actualStartTime: '', conditionBefore: 'NORMAL', conditionNote: '', remark: '' })
  searchUsers('')
  startVisible.value = true
}
async function saveStart() {
  if (startForm.conditionBefore === 'ABNORMAL' && !startForm.conditionNote.trim()) { showError('使用前设备状况异常时请填写状况说明'); return }
  if (startForm.actualStartTime) {
    // 接口说明 9.2 / 第 13 节第 4 项：修正后的实际开始时间不晚于当前时刻，且在登记窗口（开始前 15 分钟至开始后 30 分钟）内
    const parse = (v) => new Date(String(v).replace(' ', 'T')).getTime()
    const actual = parse(startForm.actualStartTime)
    const booked = parse(current.value.startTime)
    if (actual > Date.now()) { showError('实际开始时间不能晚于当前时刻'); return }
    if (actual < booked - USAGE_RULES.startWindowBeforeMinutes * 60000 || actual > booked + USAGE_RULES.startWindowAfterMinutes * 60000) {
      showError(`实际开始时间须在预约开始前 ${USAGE_RULES.startWindowBeforeMinutes} 分钟至开始后 ${USAGE_RULES.startWindowAfterMinutes} 分钟之间`)
      return
    }
  }
  saving.value = true
  try {
    const body = { conditionBefore: startForm.conditionBefore }
    if (startForm.actualUserId) body.actualUserId = startForm.actualUserId
    if (startForm.actualStartTime) body.actualStartTime = startForm.actualStartTime
    if (startForm.conditionNote) body.conditionNote = startForm.conditionNote
    if (startForm.remark) body.remark = startForm.remark
    await registerUsageStart(current.value.id, body)
    showSuccess('已登记开始使用')
    startVisible.value = false
    loadReg()
  } catch (err) { showError(err) } finally { saving.value = false }
}

const finishVisible = ref(false)
const finishForm = reactive({ actualEndTime: '', conditionAfter: 'NORMAL', conditionNote: '', remark: '' })
function openFinish(row) {
  current.value = row
  Object.assign(finishForm, { actualEndTime: '', conditionAfter: 'NORMAL', conditionNote: '', remark: '' })
  finishVisible.value = true
}
async function saveFinish() {
  if (finishForm.conditionAfter !== 'NORMAL' && !finishForm.conditionNote.trim()) { showError('归还时设备状况异常或损坏时请填写状况说明'); return }
  saving.value = true
  try {
    const body = { conditionAfter: finishForm.conditionAfter }
    if (finishForm.actualEndTime) body.actualEndTime = finishForm.actualEndTime
    if (finishForm.conditionNote) body.conditionNote = finishForm.conditionNote
    if (finishForm.remark) body.remark = finishForm.remark
    await registerUsageEnd(current.value.id, body)
    showSuccess('已登记结束使用')
    finishVisible.value = false
    loadReg()
  } catch (err) { showError(err) } finally { saving.value = false }
}

const noShowVisible = ref(false)
const noShowNote = ref('')
function openNoShow(row) { current.value = row; noShowNote.value = ''; noShowVisible.value = true }
async function saveNoShow() {
  saving.value = true
  try {
    await registerNoShow(current.value.id, noShowNote.value.trim())
    showSuccess('已登记爽约')
    noShowVisible.value = false
    loadReg()
  } catch (err) { showError(err) } finally { saving.value = false }
}

onMounted(async () => {
  try { equipments.value = await fetchAllPages(listEquipment, { status: 'ALL' }) } catch (err) { showError(err) }
  loadReg()
})
</script>
