<template>
  <el-drawer :model-value="modelValue" title="预约详情" size="560px" @update:model-value="$emit('update:modelValue', $event)" @open="load">
    <div v-loading="loading">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="预约编号">{{ detail.reservationNo }}</el-descriptions-item>
        <el-descriptions-item label="设备">{{ detail.equipmentCode }} {{ detail.equipmentName }}</el-descriptions-item>
        <el-descriptions-item label="实验室">{{ detail.labName }}</el-descriptions-item>
        <el-descriptions-item label="申请人">{{ detail.applicantName }}（{{ roleLabel(detail.applicantRoleCode) }}）</el-descriptions-item>
        <el-descriptions-item label="预约时段">{{ detail.startTime }} ～ {{ detail.endTime }}</el-descriptions-item>
        <el-descriptions-item label="用途">{{ detail.purpose || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态"><StatusTag :dict="RESERVATION_STATUS" :value="detail.status" /></el-descriptions-item>
        <el-descriptions-item label="审核人">{{ detail.reviewerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ detail.reviewedAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核意见 / 驳回原因">{{ detail.reviewComment || '—' }}</el-descriptions-item>
        <el-descriptions-item label="取消人">{{ detail.cancelledByName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="取消时间">{{ detail.cancelledAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="取消原因">{{ detail.cancelReason || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.status === 'NO_SHOW'" label="爽约登记">{{ detail.noShowByName || '—' }} {{ detail.noShowAt || '' }} {{ detail.noShowNote || '' }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ detail.createdAt }}</el-descriptions-item>
      </el-descriptions>
      <el-empty v-else-if="!loading" :description="error || '暂无数据'" :image-size="70" />

      <h4>状态变更记录</h4>
      <el-timeline v-if="logs.length">
        <el-timeline-item v-for="l in logs" :key="l.id" :timestamp="l.changedAt">
          <span v-if="l.fromStatus"><StatusTag :dict="RESERVATION_STATUS" :value="l.fromStatus" /> → </span>
          <StatusTag :dict="RESERVATION_STATUS" :value="l.toStatus" />
          <span class="muted"> {{ l.operatorName || '系统' }}</span>
          <div v-if="l.reason">原因：{{ l.reason }}</div>
        </el-timeline-item>
      </el-timeline>
      <p v-else class="muted">暂无状态变更记录</p>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, watch } from 'vue'
import StatusTag from './StatusTag.vue'
import { RESERVATION_STATUS } from '../constants/status'
import { roleLabel } from '../constants/roles'
import { getReservation, getReservationStatusLogs } from '../api/reservation'
import { showError, messageOf } from '../utils/feedback'

const props = defineProps({ modelValue: Boolean, reservationId: { type: [Number, String], default: null } })
defineEmits(['update:modelValue'])
const detail = ref(null)
const logs = ref([])
const loading = ref(false)
const error = ref('')

async function load() {
  if (!props.reservationId) return
  loading.value = true
  detail.value = null
  logs.value = []
  error.value = ''
  try {
    detail.value = await getReservation(props.reservationId)
    logs.value = (await getReservationStatusLogs(props.reservationId)) || []
  } catch (err) {
    error.value = messageOf(err)
    showError(err)
  } finally {
    loading.value = false
  }
}
watch(() => props.reservationId, () => { if (props.modelValue) load() })
</script>
