import { defineStore } from 'pinia'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('fs_token') || '',
    user: JSON.parse(localStorage.getItem('fs_user') || 'null'),
    canteenName: localStorage.getItem('fs_canteen') || ''
  }),
  actions: {
    setSession(token, user) {
      this.token = token
      this.user = user
      localStorage.setItem('fs_token', token)
      localStorage.setItem('fs_user', JSON.stringify(user))
    },
    setCanteenName(name) {
      this.canteenName = name || ''
      if (this.canteenName) localStorage.setItem('fs_canteen', this.canteenName)
      else localStorage.removeItem('fs_canteen')
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('fs_token')
      localStorage.removeItem('fs_user')
      localStorage.removeItem('fs_canteen')
      this.canteenName = ''
    },
    can(roles) {
      return this.user && roles.includes(this.user.roleCode)
    }
  }
})
