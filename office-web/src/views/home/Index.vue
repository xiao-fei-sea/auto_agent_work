<template>
  <div class="home">
    <h1>办公工作台</h1>
    <p>欢迎回来，{{ userStore.displayName || '用户' }}。工作台统计将在 W2.5.1 接入。</p>
    <el-button type="primary" @click="fetchHello">冒烟测试 /api/hello</el-button>
    <p v-if="result" class="result">{{ result }}</p>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import request from '../../api/request'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
const result = ref('')

async function fetchHello() {
  try {
    const res = await request.get('/hello')
    result.value = JSON.stringify(res)
  } catch (e) {
    result.value = '后端未启动或请求失败：' + e.message
  }
}
</script>

<style scoped>
.home {
  padding: 24px;
  font-family: sans-serif;
}
.result {
  margin-top: 16px;
  color: #666;
}
</style>
