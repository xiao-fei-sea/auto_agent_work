<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.username"
          placeholder="用户名"
          clearable
          style="width: 160px"
          @keyup.enter="search"
        />
        <el-input
          v-model="query.realName"
          placeholder="姓名"
          clearable
          style="width: 160px"
          @keyup.enter="search"
        />
        <el-tree-select
          v-model="query.deptId"
          :data="deptOptions"
          placeholder="所属部门"
          clearable
          check-strictly
          style="width: 200px"
        />
        <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px">
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button type="success" @click="openCreate">新增用户</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="username" label="用户名" width="140" />
        <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column prop="deptName" label="所属部门" width="140">
          <template #default="{ row }">{{ row.deptName || '-' }}</template>
        </el-table-column>
        <el-table-column label="角色" min-width="180">
          <template #default="{ row }">
            <el-tag v-for="name in row.roleNames" :key="name" size="small" class="role-tag">{{ name }}</el-tag>
            <span v-if="!row.roleNames || !row.roleNames.length">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="140">
          <template #default="{ row }">{{ row.phone || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status"
              :active-value="1"
              :inactive-value="0"
              @change="(val) => onStatusChange(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pagination"
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadPage"
        @size-change="search"
      />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑用户' : '新增用户'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" maxlength="20" placeholder="4-20 位字母、数字或下划线" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="form.id ? '留空表示不修改密码' : '6-32 位'"
          />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" maxlength="50" placeholder="缺省与用户名相同" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" maxlength="100" />
        </el-form-item>
        <el-form-item label="所属部门" prop="deptId">
          <el-tree-select v-model="form.deptId" :data="deptOptions" check-strictly clearable style="width: 100%" />
        </el-form-item>
        <el-form-item label="角色" prop="roleIds">
          <el-select v-model="form.roleIds" multiple placeholder="请选择角色" style="width: 100%">
            <el-option v-for="role in roleOptions" :key="role.id" :label="role.roleName" :value="role.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { getDeptTree } from '../../../api/dept'
import { pageRoles } from '../../../api/role'
import { createUser, deleteUser, pageUsers, updateUser } from '../../../api/user'

const loading = ref(false)
const saving = ref(false)
const rows = ref([])
const total = ref(0)
const deptOptions = ref([])
const roleOptions = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, username: '', realName: '', deptId: null, status: null })

const dialogVisible = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  username: '',
  password: '',
  realName: '',
  phone: '',
  email: '',
  deptId: null,
  roleIds: [],
  status: 1
})

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '需为 4-20 位字母、数字或下划线', trigger: 'blur' }
  ],
  password: [
    {
      validator: (rule, value, callback) => {
        if (!form.id && !value) {
          callback(new Error('请输入密码'))
        } else if (value && (value.length < 6 || value.length > 32)) {
          callback(new Error('密码长度需为 6-32 位'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

function toOptions(nodes) {
  return nodes.map((node) => ({
    value: node.id,
    label: node.deptName,
    children: node.children && node.children.length ? toOptions(node.children) : undefined
  }))
}

async function loadPage() {
  loading.value = true
  try {
    const res = await pageUsers({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      username: query.username || undefined,
      realName: query.realName || undefined,
      deptId: query.deptId ?? undefined,
      status: query.status ?? undefined
    })
    rows.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  loadPage()
}

async function loadOptions() {
  const [deptRes, roleRes] = await Promise.all([getDeptTree(), pageRoles({ pageNum: 1, pageSize: 100 })])
  deptOptions.value = toOptions(deptRes.data)
  roleOptions.value = roleRes.data.list
}

function openCreate() {
  Object.assign(form, {
    id: null,
    username: '',
    password: '',
    realName: '',
    phone: '',
    email: '',
    deptId: null,
    roleIds: [],
    status: 1
  })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    username: row.username,
    password: '',
    realName: row.realName || '',
    phone: row.phone || '',
    email: row.email || '',
    deptId: row.deptId ?? null,
    roleIds: [...(row.roleIds || [])],
    status: row.status
  })
  dialogVisible.value = true
}

async function onSubmit() {
  await formRef.value.validate().catch(() => Promise.reject())
  saving.value = true
  try {
    const payload = {
      id: form.id,
      username: form.username,
      password: form.password || undefined,
      realName: form.realName || undefined,
      phone: form.phone || undefined,
      email: form.email || undefined,
      deptId: form.deptId ?? undefined,
      roleIds: form.roleIds,
      status: form.status
    }
    if (form.id) {
      await updateUser(payload)
    } else {
      await createUser(payload)
    }
    ElMessage.success(form.id ? '修改成功' : '新增成功')
    dialogVisible.value = false
    loadPage()
  } finally {
    saving.value = false
  }
}

async function onStatusChange(row, status) {
  try {
    await updateUser({ id: row.id, username: row.username, status })
    row.status = status
    ElMessage.success('状态已更新')
  } catch (e) {
    // 失败提示由拦截器统一处理
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除用户「${row.username}」吗？`, '提示', { type: 'warning' }).catch(() =>
    Promise.reject()
  )
  await deleteUser(row.id)
  ElMessage.success('删除成功')
  loadPage()
}

onMounted(() => {
  loadPage()
  loadOptions()
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 16px;
}

.role-tag {
  margin-right: 4px;
}

.pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
