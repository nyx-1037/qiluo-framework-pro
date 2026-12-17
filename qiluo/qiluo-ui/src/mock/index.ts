// mock 入口（ADR-09）：由 utils/request.ts 在 VITE_APP_MOCK==='true' 时动态加载并挂载。
// 规则表按 handlers 模块聚合，命中走 mock（300-800ms 延迟 + 可注入错误），未命中透传真实 adapter。
// 生产构建（无 VITE_APP_MOCK）时本模块整体不进产物（US-28 生产剥离）。
import type { AxiosInstance } from 'axios'
import { installMock as mountAdapter, resetDb, type MockRule } from './engine'
import { loginRules } from './handlers/login'
import { tenantRules } from './handlers/tenant'
import { deptRules } from './handlers/dept'
import { postRules } from './handlers/post'
import { userRules } from './handlers/user'

const allRules: MockRule[] = [...loginRules, ...tenantRules, ...deptRules, ...postRules, ...userRules]

// 与 request.ts 挂载契约一致：installMock(service)
export function installMock(service: AxiosInstance) {
  mountAdapter(service, allRules)
  // eslint-disable-next-line no-console
  console.info(
    `[mock] 已挂载 ${allRules.length} 条规则（3 persona：admin / huayuadmin / zhangsan，密码均为 admin123）；` +
      '控制台 $mockFail("/system/tenant/list", 500) 注入错误、$mockReset() 重置数据',
  )
}

export { resetDb }
