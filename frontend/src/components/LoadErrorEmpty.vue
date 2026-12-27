<template>
  <el-empty :description="description" :image-size="80" />
</template>

<script setup>
import { computed } from 'vue'
const props = defineProps({
  loaded: Boolean,
  error: { type: String, default: '' },
  kind: { type: String, default: '' },
  emptyText: { type: String, default: '暂无数据' },
})
const description = computed(() => {
  if (props.error) return props.error
  return props.loaded ? props.emptyText : '加载中…'
})
</script>
