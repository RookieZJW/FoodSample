import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({ baseURL: '', timeout: 20000 })
http.interceptors.request.use(config => {
  const token = localStorage.getItem('fs_token')
  if (token) config.headers.Authorization = 'Bearer ' + token
  return config
})
http.interceptors.response.use(
  res => {
    const data = res.data
    if (data && data.code !== undefined && data.code !== 0) {
      ElMessage.error(data.message || '请求失败')
      return Promise.reject(new Error(data.message))
    }
    return data
  },
  err => {
    if (err.response && err.response.status === 401) {
      localStorage.removeItem('fs_token')
      localStorage.removeItem('fs_user')
      if (!location.pathname.includes('/login')) location.href = '/login'
    } else {
      ElMessage.error(err.response?.data?.message || err.message || '网络异常')
    }
    return Promise.reject(err)
  }
)

export default http
