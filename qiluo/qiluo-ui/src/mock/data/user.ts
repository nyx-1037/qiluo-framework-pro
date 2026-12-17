// mock 种子：用户样本（每有效租户 5+ 用户；含停用用户样本；密码统一 admin123，仅 mock 使用）
// roleKeys 为 mock 角色键（真实后端经 sys_user_role 关联，mock 内用 roleIds 映射换算）
import type { SysUser } from '@/types/api'

export interface MockUser extends SysUser {
  userId: number
  tenantId: number
  userName: string
  /** mock 登录口令（所有样本账号统一 admin123） */
  password: string
  roleKeys: string[]
  postIds?: number[]
  delFlag?: string
}

export const seedUsers: MockUser[] = [
  // 平台默认租户（tenantId=1，5 用户）
  { userId: 1, tenantId: 1, deptId: 100, userName: 'admin', nickName: '七洛管理员', password: 'admin123', roleKeys: ['superadmin'], postIds: [310], phonenumber: '15888888888', email: 'admin@qiluo.local', sex: '2', status: '0', createTime: '2026-01-01 00:00:00', remark: '超级管理员（userId==1 硬编码特判）' },
  { userId: 10, tenantId: 1, deptId: 100, userName: 'platformop', nickName: '平台运营', password: 'admin123', roleKeys: ['common'], postIds: [311], phonenumber: '13800000001', sex: '1', status: '0', createTime: '2026-01-05 10:00:00' },
  { userId: 11, tenantId: 1, deptId: 101, userName: 'pdev1', nickName: '平台研发甲', password: 'admin123', roleKeys: ['common'], postIds: [312], phonenumber: '13800000002', sex: '0', status: '0', createTime: '2026-01-06 10:00:00' },
  { userId: 12, tenantId: 1, deptId: 102, userName: 'pdev2', nickName: '平台研发乙', password: 'admin123', roleKeys: ['common'], postIds: [312], phonenumber: '13800000003', sex: '0', status: '0', createTime: '2026-01-07 10:00:00' },
  { userId: 13, tenantId: 1, deptId: 101, userName: 'pdev3', nickName: '平台研发丙', password: 'admin123', roleKeys: ['common'], postIds: [312], phonenumber: '13800000004', sex: '1', status: '0', createTime: '2026-01-08 10:00:00' },
  // 华宇科技（tenantId=2，7 用户：公司管理员 + 普通 + 停用样本）
  { userId: 2, tenantId: 2, deptId: 200, userName: 'huayuadmin', nickName: '王华', password: 'admin123', roleKeys: ['company_admin'], postIds: [300], phonenumber: '13812345678', sex: '0', status: '0', createTime: '2026-02-16 09:00:00', remark: '华宇科技管理员（可被「分配管理员」替换）' },
  { userId: 3, tenantId: 2, deptId: 202, userName: 'zhangsan', nickName: '张三', password: 'admin123', roleKeys: ['common'], postIds: [301], phonenumber: '13811112222', sex: '0', status: '0', createTime: '2026-02-17 09:00:00' },
  { userId: 4, tenantId: 2, deptId: 203, userName: 'lisi', nickName: '李四', password: 'admin123', roleKeys: ['common'], postIds: [302], phonenumber: '13833334444', sex: '0', status: '0', createTime: '2026-02-18 09:00:00' },
  { userId: 5, tenantId: 2, deptId: 202, userName: 'wangwu', nickName: '王五', password: 'admin123', roleKeys: ['common'], postIds: [301, 303], phonenumber: '13855556666', sex: '1', status: '0', createTime: '2026-02-19 09:00:00' },
  { userId: 6, tenantId: 2, deptId: 204, userName: 'zhaoliu', nickName: '赵六（停用样本）', password: 'admin123', roleKeys: ['common'], postIds: [], phonenumber: '13877778888', sex: '0', status: '1', createTime: '2026-02-20 09:00:00' },
  { userId: 7, tenantId: 2, deptId: 206, userName: 'sunqi', nickName: '孙七', password: 'admin123', roleKeys: ['common'], postIds: [303], phonenumber: '13899990000', sex: '0', status: '0', createTime: '2026-02-21 09:00:00' },
  { userId: 8, tenantId: 2, deptId: 202, userName: 'zhouba', nickName: '周八', password: 'admin123', roleKeys: ['common'], postIds: [301], phonenumber: '13812123434', sex: '1', status: '0', createTime: '2026-02-22 09:00:00' },
  // 星河传媒（tenantId=3，停用租户：用户不可登录）
  { userId: 9, tenantId: 3, deptId: 300, userName: 'xinghe_user', nickName: '星河用户甲', password: 'admin123', roleKeys: ['common'], postIds: [320], phonenumber: '13900001111', sex: '0', status: '0', createTime: '2026-03-21 09:00:00' },
]
