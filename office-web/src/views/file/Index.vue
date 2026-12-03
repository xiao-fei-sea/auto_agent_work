<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="文件名关键词"
          clearable
          style="width: 220px"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <el-upload :show-file-list="false" :http-request="doUpload" :disabled="uploading">
          <el-button type="success" :loading="uploading">上传文件</el-button>
        </el-upload>
        <span class="hint">单文件 ≤ 20MB，禁止可执行脚本类文件</span>
      </div>

      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="originalName" label="文件名" min-width="240" show-overflow-tooltip />
        <el-table-column label="大小" width="110">
          <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
        </el-table-column>
        <el-table-column prop="fileExt" label="类型" width="90">
          <template #default="{ row }">{{ row.fileExt || '-' }}</template>
        </el-table-column>
        <el-table-column prop="uploaderName" label="上传人" width="110" />
        <el-table-column prop="createTime" label="上传时间" width="175" />
        <el-table-column prop="remark" label="备注" min-width="140">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button link type="primary" @click="onDownload(row)">下载</el-button>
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
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { deleteFile, downloadFile, pageFiles, uploadFile } from '../../api/file'

const loading = ref(false)
const uploading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })

async function loadPage() {
  loading.value = true
  try {
    const res = await pageFiles({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined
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

async function doUpload(options) {
  uploading.value = true
  try {
    await uploadFile(options.file)
    ElMessage.success('上传成功')
    loadPage()
  } finally {
    uploading.value = false
  }
}

async function onDownload(row) {
  await downloadFile(row.id, row.originalName)
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除「${row.originalName}」吗？`, '提示', { type: 'warning' }).catch(() =>
    Promise.reject()
  )
  await deleteFile(row.id)
  ElMessage.success('删除成功')
  loadPage()
}

function formatSize(size) {
  if (size == null) return '-'
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

onMounted(loadPage)
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.hint {
  color: #9ca3af;
  font-size: 13px;
}

.pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
