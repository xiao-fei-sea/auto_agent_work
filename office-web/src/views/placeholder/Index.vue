<template>
  <div class="placeholder">
    <el-empty :description="`${title} · 页面开发中`">
      <p class="placeholder-tip">该页面对应开发计划任务，将在后续迭代实现</p>
    </el-empty>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const title = computed(() => route.meta.title || '页面')
</script>

<style scoped>
.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 60vh;
}

.placeholder-tip {
  margin-top: 8px;
  font-size: 12px;
  color: #9ca3af;
}
</style>
