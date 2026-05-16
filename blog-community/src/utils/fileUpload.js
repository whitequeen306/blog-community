import api from '@/api'

/**
 * 上传文件到 MinIO（后端 /api/file/upload），返回可存库的访问路径。
 *
 * @param {File | Blob} file 浏览器 File 或等价对象
 * @param {string} [bizType] 业务标记，如 user-avatar、article-cover
 * @returns {Promise<string>} 形如 /api/file/preview/{id}，与当前站点同源即可用于 img src
 */
export async function uploadFileToServer(file, bizType) {
  if (!file) {
    throw new Error('请选择文件')
  }
  const fd = new FormData()
  fd.append('file', file)
  if (bizType != null && String(bizType).trim() !== '') {
    fd.append('bizType', String(bizType).trim())
  }
  const { data } = await api.post('/file/upload', fd, {
    timeout: 120_000,
    // 勿手写 Content-Type，由浏览器带 multipart boundary
  })
  if (data.code !== 0) {
    throw new Error(data.message || '上传失败')
  }
  const url = data.data?.fileUrl
  if (!url) {
    throw new Error('未返回文件地址')
  }
  return url
}
