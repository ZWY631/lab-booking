<template>
  <div class="pager">
    <el-pagination
      background
      layout="total, sizes, prev, pager, next"
      :total="total"
      :current-page="page"
      :page-size="size"
      :page-sizes="[10, 20, 50, 100]"
      @update:current-page="(p) => { $emit('update:page', p); $emit('change') }"
      @update:page-size="(s) => { $emit('update:size', s); $emit('update:page', 1); $emit('change') }"
    />
  </div>
</template>

<script setup>
defineProps({ total: { type: Number, default: 0 }, page: { type: Number, default: 1 }, size: { type: Number, default: 10 } })
defineEmits(['update:page', 'update:size', 'change'])
</script>

<style scoped>
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
</style>
