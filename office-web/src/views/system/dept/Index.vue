<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.deptName"
          placeholder="部门名称"
          clearable
          style="width: 200px"
          @clear="loadTree"
          @keyup.enter="loadTree"
        />
        <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px" @change="loadTree">
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
        <el-button type="primary" @click="loadTree">查询</el-button>
        <el-button type="success" @click="openCreate(null)">新增部门</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="treeData"
        row-key="id"
        default-expand-all
        :tree-props="{ children: 'children' }"
        border
      >
        <el-table-column prop="deptName" label="部门名称" min-width="220" />
        <el-table-column prop="leaderName" label="负责人" width="140">
          <template #default="{ row }">{{ row.leaderName || '-' }}</template>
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
        <el-table-column label="操作" width="240">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCreate(row)">新增子部门</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑部门' : '新增部门'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="上级部门" prop="parentId">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            check-strictly
            default-expand-all
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="部门名称" prop="deptName">
          <el-input v-model="form.deptName" maxlength="100" placeholder="请输入部门名称" />
        </el-form-item>
        <el-form-item label="负责人" prop="leaderId">
          <el-select v-model="form.leaderId" clearable filterable placeholder="请选择负责人" style="width: 100%">
            <el-option
              v-for="user in userOptions"
              :key="user.id"
              :label="user.realName || user.username"
              :value="user.id"
            />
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

import { createDept, deleteDept, getDeptTree, updateDept } from '../../../api/dept'
import { pageUsers } from '../../../api/user'

const loading = ref(false)
const saving = ref(false)
const treeData = ref([])
const userOptions = ref([])

const query = reactive({ deptName: '', status: null })

const dialogVisible = ref(false)
const formRef = ref()
const form = reactive({ id: null, parentId: 0, deptName: '', leaderId: null, status: 1 })

const rules = {
  deptName: [{ required: true, message: '请输入部门名称', trigger: 'blur' }]
}

/** 上级部门下拉：根节点 + 部门树 */
const parentOptions = ref([])

function toOptions(nodes) {
  return nodes.map((node) => ({
    value: node.id,
    label: node.deptName,
    children: node.children && node.children.length ? toOptions(node.children) : undefined
  }))
}

async function loadTree() {
  loading.value = true
  try {
    const res = await getDeptTree({
      deptName: query.deptName || undefined,
      status: query.status === null ? undefined : query.status
    })
    treeData.value = res.data
  } finally {
    loading.value = false
  }
}

/** 上级部门候选：全量部门树（不带过滤条件），并排除当前编辑的部门自身 */
async function loadParentOptions(excludeId) {
  const res = await getDeptTree()
  const prune = (nodes) =>
    nodes
      .filter((node) => node.id !== excludeId)
      .map((node) => ({
        value: node.id,
        label: node.deptName,
        children: node.children && node.children.length ? prune(node.children) : undefined
      }))
  parentOptions.value = [{ value: 0, label: '顶层部门', children: prune(res.data) }]
}

async function loadUsers() {
  try {
    const res = await pageUsers({ pageNum: 1, pageSize: 100 })
    userOptions.value = res.data.list
  } catch (e) {
    userOptions.value = []
  }
}

function openCreate(parentRow) {
  form.id = null
  form.parentId = parentRow ? parentRow.id : 0
  form.deptName = ''
  form.leaderId = null
  form.status = 1
  loadParentOptions(null)
  dialogVisible.value = true
}

function openEdit(row) {
  form.id = row.id
  form.parentId = row.parentId ?? 0
  form.deptName = row.deptName
  form.leaderId = row.leaderId ?? null
  form.status = row.status
  loadParentOptions(row.id)
  dialogVisible.value = true
}

async function onSubmit() {
  await formRef.value.validate().catch(() => Promise.reject())
  saving.value = true
  try {
    const payload = {
      id: form.id,
      parentId: form.parentId ?? 0,
      deptName: form.deptName,
      leaderId: form.leaderId,
      status: form.status
    }
    if (form.id) {
      await updateDept(payload)
    } else {
      await createDept(payload)
    }
    ElMessage.success(form.id ? '修改成功' : '新增成功')
    dialogVisible.value = false
    loadTree()
  } finally {
    saving.value = false
  }
}

async function onStatusChange(row, status) {
  try {
    await updateDept({
      id: row.id,
      parentId: row.parentId ?? 0,
      deptName: row.deptName,
      leaderId: row.leaderId,
      status
    })
    row.status = status
    ElMessage.success('状态已更新')
  } catch (e) {
    // 失败提示由拦截器统一处理，保持开关原状态
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除部门「${row.deptName}」吗？`, '提示', { type: 'warning' }).catch(() =>
    Promise.reject()
  )
  await deleteDept(row.id)
  ElMessage.success('删除成功')
  loadTree()
}

onMounted(() => {
  loadTree()
  loadUsers()
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}
</style>
