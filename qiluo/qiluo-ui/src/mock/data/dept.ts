// mock 种子：部门样本（3 租户 × ≥2 层树 + 停用部门样本；tenant 4/5 为空租户无部门）
import type { DeptItem } from '@/types/api'

export const seedDepts: DeptItem[] = [
  // 平台默认租户（tenantId=1）：两级树
  { deptId: 100, tenantId: 1, parentId: 0, deptName: '平台运营部', leaderUserId: 10, leaderName: '平台运营', phone: '13800000001', orderNum: 1, status: '0' },
  { deptId: 101, tenantId: 1, parentId: 0, deptName: '平台研发部', leaderUserId: 11, leaderName: '平台研发甲', phone: '13800000002', orderNum: 2, status: '0' },
  { deptId: 102, tenantId: 1, parentId: 101, deptName: '平台前端组', leaderUserId: 12, leaderName: '平台研发乙', orderNum: 1, status: '0' },
  // 华宇科技（tenantId=2）：研发中心 → 前端组/后端组 两级 + 停用部门样本
  { deptId: 200, tenantId: 2, parentId: 0, deptName: '总经理办公室', leaderUserId: 2, leaderName: '王华', orderNum: 1, status: '0' },
  { deptId: 201, tenantId: 2, parentId: 0, deptName: '研发中心', leaderUserId: 2, leaderName: '王华', orderNum: 2, status: '0' },
  { deptId: 202, tenantId: 2, parentId: 201, deptName: '前端组', leaderUserId: 3, leaderName: '张三', orderNum: 1, status: '0' },
  { deptId: 203, tenantId: 2, parentId: 201, deptName: '后端组', leaderUserId: 4, leaderName: '李四', orderNum: 2, status: '0' },
  { deptId: 204, tenantId: 2, parentId: 0, deptName: '市场部', orderNum: 3, status: '0' },
  { deptId: 205, tenantId: 2, parentId: 204, deptName: '停用部门样本', orderNum: 1, status: '1' },
  { deptId: 206, tenantId: 2, parentId: 0, deptName: '测试部', orderNum: 4, status: '0' },
  // 星河传媒（tenantId=3，停用租户）：存量数据仍在，接口不可达
  { deptId: 300, tenantId: 3, parentId: 0, deptName: '内容制作中心', orderNum: 1, status: '0' },
]
