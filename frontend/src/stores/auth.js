import { defineStore } from 'pinia'
import request from '../api/request'

function readUser() {
  try {
    return JSON.parse(localStorage.getItem('user') || 'null')
  } catch (e) {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    user: readUser()
  }),

  getters: {
    isLoggedIn: (state) => !!state.token,
    roles: (state) => state.user?.roles || [],
    permissions: (state) => state.user?.permissions || []
  },

  actions: {
    async login(form) {
      const data = await request.post('/auth/login', form)
      this.token = data.token
      this.user = data.user
      localStorage.setItem('token', data.token)
      localStorage.setItem('user', JSON.stringify(data.user))
      return data.user
    },

    async logout() {
      try {
        await request.post('/auth/logout')
      } finally {
        this.clear()
      }
    },

    clear() {
      this.token = ''
      this.user = null
      localStorage.removeItem('token')
      localStorage.removeItem('user')
    },

    hasPermission(code) {
      return this.permissions.includes(code)
    }
  }
})
