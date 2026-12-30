import axios from 'axios'

export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 12000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('silver_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})
