<template>
  <div class="login-page">
    <el-card class="login-card">
      <h2 class="login-title">注册账号</h2>
      <p class="login-subtitle">新用户默认获得普通员工权限</p>
      <el-form ref="formRef" :model="form" :rules="rules" size="large" @submit.prevent>
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="用户名（4-20 位字母、数字或下划线）" autocomplete="username" />
        </el-form-item>
        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="密码（6-32 位）"
            autocomplete="new-password"
            show-password
          />
        </el-form-item>
        <el-form-item prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            placeholder="确认密码"
            autocomplete="new-password"
            show-password
            @keyup.enter="onSubmit"
          />
        </el-form-item>
        <el-form-item prop="realName">
          <el-input v-model="form.realName" placeholder="真实姓名（选填，缺省与用户名相同）" />
        </el-form-item>
        <el-button type="primary" class="login-button" :loading="loading" @click="onSubmit">
          注 册
        </el-button>
      </el-form>
      <div class="login-footer">
        <span>已有账号？</span>
        <router-link to="/login" class="link">返回登录</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '', confirmPassword: '', realName: '' })

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '用户名需为 4-20 位字母、数字或下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度需为 6-32 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function onSubmit() {
  await formRef.value.validate().catch(() => Promise.reject())
  loading.value = true
  try {
    // 失败（1002 用户名已存在等）已由 request 拦截器统一弹错，这里只处理成功
    await userStore.register({
      username: form.username,
      password: form.password,
      realName: form.realName.trim() || undefined
    })
    router.replace(String(route.query.redirect || '/dashboard'))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  padding: 24px;
  background: linear-gradient(135deg, #eef2ff 0%, #f5f5f7 45%, #e8f0fe 100%);
}

.login-card {
  width: 400px;
  padding: 32px 28px 24px;
  border: 1px solid rgba(0, 0, 0, 0.06);
  border-radius: 24px;
  box-shadow: 0 20px 50px rgba(31, 41, 55, 0.12);
}

.login-card :deep(.el-card__body) {
  padding: 0;
}

.login-title {
  margin: 0 0 6px;
  text-align: center;
  font-size: 28px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: #111827;
}

.login-subtitle {
  margin: 0 0 28px;
  text-align: center;
  font-size: 14px;
  color: #6b7280;
}

.login-card :deep(.el-form-item) {
  margin-bottom: 18px;
}

.login-card :deep(.el-input__wrapper) {
  height: 48px;
  padding: 0 16px;
  border-radius: 14px;
  background: #f5f5f7;
  box-shadow: inset 0 0 0 1px rgba(0, 0, 0, 0.08);
  transition: box-shadow 0.2s ease, background 0.2s ease;
}

.login-card :deep(.el-input__wrapper.is-focus) {
  background: #fff;
  box-shadow: inset 0 0 0 2px #007aff;
}

.login-card :deep(.el-input__inner) {
  font-size: 15px;
  color: #111827;
}

.login-card :deep(.el-input__inner::placeholder) {
  color: #9ca3af;
}

.login-card :deep(.el-form-item__error) {
  padding-top: 6px;
  font-size: 12px;
  color: #ff3b30;
}

.login-button {
  width: 100%;
  height: 48px;
  margin-top: 8px;
  border: none;
  border-radius: 14px;
  background: #007aff;
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.login-button:hover,
.login-button:focus {
  background: #0a84ff;
}

.login-button:active {
  background: #0066d6;
}

.login-button.is-loading {
  background: #66aefb;
}

.login-footer {
  margin-top: 20px;
  text-align: center;
  font-size: 14px;
  color: #6b7280;
}

.link {
  color: #007aff;
  font-weight: 500;
  text-decoration: none;
}

.link:hover {
  color: #0a84ff;
  text-decoration: underline;
}
</style>
