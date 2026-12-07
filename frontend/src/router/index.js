import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { public: true }
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('../views/RegisterView.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('../layout/MainLayout.vue'),
    children: [
      {
        path: '',
        name: 'home',
        component: () => import('../views/HomeView.vue'),
        meta: { title: '首页' }
      },
      {
        path: 'plans',
        name: 'plans',
        component: () => import('../views/PlanListView.vue'),
        meta: { title: '采购计划', permission: 'plan:read' }
      },
      {
        path: 'plans/new',
        name: 'plan-create',
        component: () => import('../views/PlanFormView.vue'),
        meta: { title: '新建计划', permission: 'plan:create' }
      },
      {
        path: 'plans/:id/edit',
        name: 'plan-edit',
        component: () => import('../views/PlanFormView.vue'),
        meta: { title: '编辑计划', permission: 'plan:update' }
      },
      {
        path: 'orders',
        name: 'orders',
        component: () => import('../views/OrderListView.vue'),
        meta: { title: '子单', permission: 'order:read' }
      },
      {
        path: 'settlements',
        name: 'settlements',
        component: () => import('../views/SettlementView.vue'),
        meta: { title: '月结', permission: 'settlement:view' }
      },
      {
        path: 'products',
        name: 'products',
        component: () => import('../views/ProductListView.vue'),
        meta: { title: '商品', permission: 'product:read' }
      },
      {
        path: 'suppliers',
        name: 'suppliers',
        component: () => import('../views/SupplierListView.vue'),
        meta: { title: '供货商', permission: 'supplier:read' }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('../views/UserListView.vue'),
        meta: { title: '用户管理', permission: 'user:list' }
      },
      {
        path: 'roles',
        name: 'roles',
        component: () => import('../views/RoleListView.vue'),
        meta: { title: '角色管理', permission: 'role:list' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.public) {
    return auth.isLoggedIn ? '/' : true
  }

  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (to.meta.permission && !auth.hasPermission(to.meta.permission)) {
    ElMessage.error('没有访问该页面的权限')
    return '/'
  }

  return true
})

export default router
