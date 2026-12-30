import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useUserStore = defineStore('user', () => {
  const userId = ref<number>(1)
  const realName = ref<string>('王建国')
  const role = ref<'ELDER' | 'FAMILY'>('ELDER')

  function switchDemoRole(newRole: 'ELDER' | 'FAMILY') {
    role.value = newRole
    if (newRole === 'ELDER') {
      userId.value = 1
      realName.value = '王建国'
    } else {
      userId.value = 2
      realName.value = '李敏（已授权家属）'
    }
  }

  return { userId, realName, role, switchDemoRole }
})
