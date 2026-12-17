// 用户状态：token 持久化（js-cookie）、登录 / 登出 / 用户信息、服务模块开通状态
import { getToken, removeToken, setToken } from '@/utils/auth'
import { resetRouter } from '@/router'
import { login as loginApi, logout as logoutApi, getInfo as getInfoApi } from '@/api/login'
import type { LoginFormData, ServiceModule, TenantBrief, UserInfo } from '@/types/api'

export const useUserStore = defineStore('user', () => {
  const token = ref<string>(getToken() ?? '')
  const userInfo = ref<UserInfo | null>(null)
  const roles = ref<string[]>([])
  const permissions = ref<string[]>([])
  // 服务模块授权列表（getInfo 下发；基础模块 opened 恒为 true）
  const modules = ref<ServiceModule[]>([])
  // 多租户视角（getInfo 服务端口径下发；ADR-06）
  /** 会话归属公司简要（超管未切视角时为 null = 平台全量视角） */
  const tenant = ref<TenantBrief | null>(null)
  /** 会话角色含 company_admin（服务端计算，前端不自判） */
  const isCompanyAdmin = ref(false)
  /** 超管判定（服务端口径 userId==1；保留 isAdminUser 本地兜底） */
  const isSuperAdmin = ref(false)
  /** 超管当前视角租户（null = 全量视角；非空时布局显示视角横幅） */
  const viewTenantId = ref<number | null>(null)
  // 用户信息是否已成功拉取过。不能用 roles.length 判断"未初始化"——
  // 自助注册用户可能没有任何角色，roles 恒为空数组会让守卫陷入无限 getInfo 循环
  const infoLoaded = ref(false)

  // 超管判定（与后端 SecurityUtils.isAdmin 对齐：userId=1 恒为全部权限；本地兜底）
  const isAdminUser = computed(() => userInfo.value?.userId === 1)

  async function login(loginForm: LoginFormData) {
    const res = await loginApi(loginForm)
    // POST /login 返回 { code, msg, token }：token 平铺在顶层
    const jwt = res.token
    if (typeof jwt !== 'string' || !jwt) {
      return Promise.reject(new Error('登录返回中缺少 token'))
    }
    token.value = jwt
    setToken(jwt)
  }

  // 拉取当前用户信息（路由守卫在有 token 且未拉取过信息时调用；模块开通/取消后也调用以同步权限）
  async function getInfo() {
    const res = await getInfoApi()
    // getInfo 返回 { code, msg, user, roles, permissions, modules }：字段平铺在顶层
    if (!res.user) {
      return Promise.reject(new Error('获取用户信息失败'))
    }
    userInfo.value = res.user
    roles.value = res.roles ?? []
    permissions.value = res.permissions ?? []
    modules.value = res.modules ?? []
    // 多租户视角：服务端口径优先，userId==1 本地兜底（旧后端未下发新字段时不退化）
    isSuperAdmin.value = res.isSuperAdmin ?? userInfo.value.userId === 1
    isCompanyAdmin.value = res.isCompanyAdmin ?? false
    viewTenantId.value = res.viewTenantId ?? null
    tenant.value = res.tenant ?? null
    infoLoaded.value = true
  }

  // 服务模块是否已开通（未知模块键视为不涉及开通制，直接放行）
  function isModuleOpened(moduleKey?: string): boolean {
    if (!moduleKey) return true
    const mod = modules.value.find((m) => m.moduleKey === moduleKey)
    return mod ? !!mod.opened : true
  }

  // 退出登录：通知后端 + 清理本地状态
  async function logOut() {
    try {
      await logoutApi()
    } catch {
      // 后端登出失败不阻断本地清理
    }
    resetToken()
  }

  // 仅清理登录态（登出 / 401 场景复用）
  function resetToken() {
    token.value = ''
    userInfo.value = null
    roles.value = []
    permissions.value = []
    modules.value = []
    tenant.value = null
    isCompanyAdmin.value = false
    isSuperAdmin.value = false
    viewTenantId.value = null
    infoLoaded.value = false
    removeToken()
    // 移除动态路由，防止切换账号后旧用户页面路由越权可见（幂等）
    resetRouter()
  }

  return {
    token,
    userInfo,
    roles,
    permissions,
    modules,
    tenant,
    isCompanyAdmin,
    isSuperAdmin,
    viewTenantId,
    infoLoaded,
    isAdminUser,
    login,
    getInfo,
    isModuleOpened,
    logOut,
    resetToken,
  }
})
