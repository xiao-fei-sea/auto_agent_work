import request from './request'

/** 文件分页：GET /api/file/page */
export function pageFiles(params) {
  return request.get('/file/page', { params })
}

/** 上传文件：POST /api/file/upload（multipart） */
export function uploadFile(file, options = {}) {
  const formData = new FormData()
  formData.append('file', file)
  if (options.categoryId != null) {
    formData.append('categoryId', options.categoryId)
  }
  if (options.remark) {
    formData.append('remark', options.remark)
  }
  return request.post('/file/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 60000
  })
}

export function deleteFile(id) {
  return request.delete('/file/delete', { params: { id } })
}

/** 下载地址（浏览器携带 Token 场景由前端 blob 下载处理） */
export function downloadUrl(id) {
  return `/api/file/${id}/download`
}

/** 以 blob 方式下载，携带 Authorization 头 */
export async function downloadFile(id, fileName) {
  const res = await request.get(`/file/${id}/download`, { responseType: 'blob' })
  const blob = new Blob([res])
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = fileName || `file-${id}`
  link.click()
  URL.revokeObjectURL(link.href)
}
