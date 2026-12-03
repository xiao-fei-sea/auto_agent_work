<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.roleName"
          placeholder="角色名称"
          clearable
          style="width: 180px"
          @keyup.enter="search"
        />
        <el-input
          v-model="query.roleCode"
          placeholder="角色编码"
          clearable
          style="width: 180px"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <el-button type="success" @click="openCreate">新增角色</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="roleName" label="角色名称" width="180" />
        <el-table-column prop="roleCode" label="角色编码" width="200" />
        <el-table-column prop="description" label="描述" min-width="200">
          <template #default="{ row }">{{ row.description || '-' }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              link
              type="primary"
              :disabled="row.roleCode === 'SUPER_ADMIN'"
              @click="openAssign(row)"
            >
              分配权限
            </el-button>
            <el-button link type="danger" :disabled="row.roleCode === 'SUPER_ADMIN'" @click="onDelete(row)">
              删除
            </el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑角色' : '新增角色'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="form.roleName" maxlength="50" />
        </el-form-item>
        <el-form-item label="角色编码" prop="roleCode">
          <el-input
            v-model="form.roleCode"
            maxlength="50"
            placeholder="如 DEPT_MANAGER"
            :disabled="form.id && editingSuperAdmin"
          />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="assignVisible" :title="`分配权限 · ${assignRole.roleName || ''}`" width="480px">
      <el-tree
        ref="treeRef"
        :data="permissionTree"
        node-key="id"
        show-checkbox
        default-expand-all
        :props="{ label: 'permissionName', children: 'children' }"
      >
        <template #default="{ data }">
          <span>{{ data.permissionName }}</span>
          <span v-if="data.permissionCode" class="perm-code">{{ data.permissionCode }}</span>
        </template>
      </el-tree>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onAssignSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  assignRolePermissions,
  createRole,
  deleteRole,
  getPermissionTree,
  getRolePermissionIds,
  pageRoles,
  updateRole
} from '../../../api/role'

const loading = ref(false)
const saving = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, roleName: '', roleCode: '' })

const dialogVisible = ref(false)
const formRef = ref()
const editingSuperAdmin = ref(false)
const form = reactive({ id: null, roleName: '', roleCode: '', description: '' })

const rules = {
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  roleCode: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    { pattern: /^[A-Z][A-Z0-9_]{2,49}$/, message: '需为 3-50 位大写字母、数字或下划线', trigger: 'blur' }
  ]
}

const assignVisible = ref(false)
const treeRef = ref()
const permissionTree = ref([])
const assignRole = reactive({ id: null, roleName: '' })

async function loadPage() {
  loading.value = true
  try {
    const res = await pageRoles({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      roleName: query.roleName || undefined,
      roleCode: query.roleCode || undefined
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

function openCreate() {
  Object.assign(form, { id: null, roleName: '', roleCode: '', description: '' })
  editingSuperAdmin.value = false
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    roleName: row.roleName,
    roleCode: row.roleCode,
    description: row.description || ''
  })
  editingSuperAdmin.value = row.roleCode === 'SUPER_ADMIN'
  dialogVisible.value = true
}

async function onSubmit() {
  await formRef.value.validate().catch(() => Promise.reject())
  saving.value = true
  try {
    const payload = {
      id: form.id,
      roleName: form.roleName,
      roleCode: form.roleCode,
      description: form.description || undefined
    }
    if (form.id) {
      await updateRole(payload)
    } else {
      await createRole(payload)
    }
    ElMessage.success(form.id ? '修改成功' : '新增成功')
    dialogVisible.value = false
    loadPage()
  } finally {
    saving.value = false
  }
}

/** 收集树中的叶子节点 ID（用于回显勾选） */
function collectLeafIds(nodes, inRoleIds, result = []) {
  nodes.forEach((node) => {
    if (node.children && node.children.length) {
      collectLeafIds(node.children, inRoleIds, result)
    } else if (inRoleIds.has(node.id)) {
      result.push(node.id)
    }
  })
  return result
}

async function openAssign(row) {
  Object.assign(assignRole, { id: row.id, roleName: row.roleName })
  const [treeRes, idsRes] = await Promise.all([getPermissionTree(), getRolePermissionIds(row.id)])
  permissionTree.value = treeRes.data
  assignVisible.value = true
  await nextTick()
  const granted = new Set(idsRes.data)
  treeRef.value.setCheckedKeys(collectLeafIds(permissionTree.value, granted))
}

async function onAssignSubmit() {
  saving.value = true
  try {
    const checked = treeRef.value.getCheckedKeys()
    const halfChecked = treeRef.value.getHalfCheckedKeys()
    await assignRolePermissions(assignRole.id, [...checked, ...halfChecked])
    ElMessage.success('授权成功，相关用户重新登录后生效')
    assignVisible.value = false
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除角色「${row.roleName}」吗？`, '提示', { type: 'warning' }).catch(() =>
    Promise.reject()
  )
  await deleteRole(row.id)
  ElMessage.success('删除成功')
  loadPage()
}

onMounted(loadPage)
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

.pagination {
  margin-top: 16px;
  justify-content: flex-end;
}

.perm-code {
  margin-left: 8px;
  font-size: 12px;
  color: #9ca3af;
}
</style>
