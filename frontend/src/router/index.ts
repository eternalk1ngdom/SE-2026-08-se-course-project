import { createRouter, createWebHistory } from 'vue-router'
import ChatView from '../views/chat/ChatView.vue'
import PlanView from '../views/plan/PlanView.vue'
import FamilyView from '../views/family/FamilyView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'chat', component: ChatView },
    { path: '/plan', name: 'plan', component: PlanView },
    { path: '/family', name: 'family', component: FamilyView }
  ]
})
