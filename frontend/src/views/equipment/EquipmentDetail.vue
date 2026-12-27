<template>
  <div>
    <el-card class="page-card">
      <template #header>
        <div class="toolbar" style="margin: 0">
          <el-button link @click="router.back()">返回</el-button>
          <span>设备详情</span>
        </div>
      </template>
      <el-descriptions v-if="equipment" :column="3" border v-loading="loadingEq">
        <el-descriptions-item label="设备编号">{{ equipment.equipmentCode }}</el-descriptions-item>
        <el-descriptions-item label="设备名称">{{ equipment.equipmentName }}</el-descriptions-item>
        <el-descriptions-item label="型号">{{ equipment.model || '—' }}</el-descriptions-item>
        <el-descriptions-item label="所属实验室">{{ equipment.labName }}</el-descriptions-item>
        <el-descriptions-item label="存放位置">{{ equipment.location || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态"><StatusTag :dict="EQUIPMENT_STATUS" :value="equipment.status" /></el-descriptions-item>
        <el-descriptions-item label="每日可开放时长">{{ equipment.dailyOpenHours }} 小时</el-descriptions-item>
        <el-descriptions-item label="说明" :span="2">{{ equipment.description || '—' }}</el-descriptions-item>
      </el-descriptions>
      <el-empty v-else-if="!loadingEq" :description="eqError || '暂无数据'" :image-size="70" />
    </el-card>

    <el-card class="page-card">
      <template #header>某日占用时段</template>
      <div class="toolbar">
        <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" :clearable="false" @change="loadOccupancy" />
        <span class="muted">显示当天处于占用状态（待审核、已通过、使用中、已完成、爽约）的预约时段。<template v-if="!auth.isAdmin">只显示时段和占用情况，不显示他人姓名和用途。</template></span>
        <span class="spacer" />
        <el-button v-if="auth.can('reservation:apply')" type="primary" :disabled="equipment && equipment.status !== 'AVAILABLE'" @click="router.push({ path: '/reservations/apply', query: { equipmentId: route.params.id, date } })">预约该设备</el-button>
      </div>
      <div v-loading="loadingOcc">
        <OccupancyGrid :date="date" :occupied="occupied" :show-detail="auth.isAdmin" />
        <el-table v-if="occupied.length" :data="occupied" border size="small" style="margin-top: 12px">
          <el-table-column prop="startTime" label="开始时间" />
          <el-table-column prop="endTime" label="结束时间" />
          <el-table-column label="预约状态" width="120">
            <template #default="{ row }"><StatusTag :dict="RESERVATION_STATUS" :value="row.status" /></template>
          </el-table-column>
          <el-table-column v-if="auth.isAdmin" prop="applicantName" label="申请人" />
          <el-table-column v-if="auth.isAdmin" prop="purpose" label="用途" />
        </el-table>
        <p v-else class="muted" style="margin-top: 8px">{{ occError || (occLoaded ? '该日没有占用时段' : '') }}</p>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import StatusTag from '../../components/StatusTag.vue'
import OccupancyGrid from '../../components/OccupancyGrid.vue'
import { EQUIPMENT_STATUS, RESERVATION_STATUS } from '../../constants/status'
import { getEquipment, getEquipmentOccupancy } from '../../api/equipment'
import { useAuthStore } from '../../stores/auth'
import { todayStr } from '../../utils/time'
import { showError, messageOf } from '../../utils/feedback'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const equipment = ref(null)
const loadingEq = ref(false)
const eqError = ref('')
const date = ref(typeof route.query.date === 'string' ? route.query.date : todayStr())
const occupied = ref([])
const loadingOcc = ref(false)
const occLoaded = ref(false)
const occError = ref('')

async function loadEquipment() {
  loadingEq.value = true
  try {
    equipment.value = await getEquipment(route.params.id)
  } catch (err) {
    eqError.value = messageOf(err)
    showError(err)
  } finally {
    loadingEq.value = false
  }
}

async function loadOccupancy() {
  if (!date.value) return
  loadingOcc.value = true
  try {
    const data = await getEquipmentOccupancy(route.params.id, date.value)
    occupied.value = data?.occupied || []
    occError.value = ''
  } catch (err) {
    occupied.value = []
    occError.value = messageOf(err)
    showError(err)
  } finally {
    loadingOcc.value = false
    occLoaded.value = true
  }
}

onMounted(() => { loadEquipment(); loadOccupancy() })
</script>
