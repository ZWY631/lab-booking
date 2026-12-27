<template>
  <el-tag :type="meta.type" size="small">{{ meta.label }}</el-tag>
</template>

<script setup>
import { computed } from 'vue'
import { statusMeta } from '../constants/status'
const props = defineProps({ dict: { type: Object, required: true }, value: { type: [String, Number], default: '' } })
const meta = computed(() => statusMeta(props.dict, props.value))
</script>
