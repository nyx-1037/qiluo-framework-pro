// mock 种子：租户样本（US-30 边界：默认租户/停用租户/空租户/超长名样本）
// adminUserId 为 mock 扩展字段（分配管理员回显/换管理员摘权用，对齐 data/user.ts 样本用户；
// 真实后端无此字段，管理员关系经 sys_user_role + getTenant.admins 下发）
import type { TenantInfo } from '@/types/api'

/** mock 租户扩展：TenantInfo + 持久化辅助字段（真实契约外，handlers 按 MockTenant 读写） */
export interface MockTenant extends TenantInfo {
  /** 当前管理员 userId（租户 4/5 无管理员 → 详情 admins=[] 空态样本） */
  adminUserId?: number
  /** 软删标记（T6 批量删） */
  delFlag?: string
}

export const seedTenants: MockTenant[] = [
  {
    tenantId: 1,
    tenantCode: 'default',
    tenantName: '平台默认租户',
    contactUserName: 'admin',
    contactPhone: '15888888888',
    status: '0',
    remark: '默认租户（admin 归属，禁停用）',
    createTime: '2026-01-01 00:00:00',
    adminUserId: 1,
  },
  {
    tenantId: 2,
    tenantCode: 'huayu',
    tenantName: '华宇科技有限公司',
    contactUserName: '王华',
    contactPhone: '13812345678',
    status: '0',
    remark: '全量样本租户：多级部门/岗位/7 用户',
    createTime: '2026-02-15 09:30:00',
    adminUserId: 2,
  },
  {
    tenantId: 3,
    tenantCode: 'xinghe',
    tenantName: '星河传媒集团',
    contactUserName: '李星',
    contactPhone: '13987654321',
    status: '1',
    remark: '停用租户样本：登录拒绝、在线会话即清',
    createTime: '2026-03-20 14:00:00',
    adminUserId: 9,
  },
  {
    tenantId: 4,
    tenantCode: 'cloudlab',
    tenantName: '云梯实验室',
    status: '0',
    remark: '空租户样本：无部门/岗位/用户',
    createTime: '2026-04-10 10:00:00',
  },
  {
    tenantId: 5,
    tenantCode: 'longname',
    // 50 字符上限边界样本
    tenantName: '一二三四五六七八九十'.repeat(5),
    status: '0',
    remark: '公司名称 50 字符上限边界样本',
    createTime: '2026-05-01 08:00:00',
  },
]
