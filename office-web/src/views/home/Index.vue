<template>
  <div class="home">
    <h1>智能办公协同平台</h1>
    <p>前端骨架已就绪（W1.1.2）</p>
    <el-button type="primary" @click="fetchHello">冒烟测试 /api/hello</el-button>
    <p v-if="result" class="result">{{ result }}</p>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import request from '../../api/request'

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
  padding: 40px;
  font-family: sans-serif;
}
.result {
  margin-top: 16px;
  color: #666;
}
</style>
