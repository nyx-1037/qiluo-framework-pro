// mock 种子：岗位样本（≥3 岗位/有效租户；岗位编码同租户唯一）
import type { PostItem } from '@/types/api'

export const seedPosts: PostItem[] = [
  // 平台默认租户（tenantId=1）
  { postId: 310, tenantId: 1, postName: '平台管理员', postCode: 'PLATFORM_ADMIN', orderNum: 1, status: '0' },
  { postId: 311, tenantId: 1, postName: '运营专员', postCode: 'OPERATION', orderNum: 2, status: '0' },
  { postId: 312, tenantId: 1, postName: '研发工程师', postCode: 'PLATFORM_DEV', orderNum: 3, status: '0' },
  // 华宇科技（tenantId=2）
  { postId: 300, tenantId: 2, postName: '项目经理', postCode: 'PM', orderNum: 1, status: '0' },
  { postId: 301, tenantId: 2, postName: '前端工程师', postCode: 'FE', orderNum: 2, status: '0' },
  { postId: 302, tenantId: 2, postName: '后端工程师', postCode: 'BE', orderNum: 3, status: '0' },
  { postId: 303, tenantId: 2, postName: '测试工程师', postCode: 'QA', orderNum: 4, status: '0' },
  // 星河传媒（tenantId=3，停用租户）
  { postId: 320, tenantId: 3, postName: '编导', postCode: 'DIRECTOR', orderNum: 1, status: '0' },
  { postId: 321, tenantId: 3, postName: '剪辑师', postCode: 'EDITOR', orderNum: 2, status: '0' },
]
