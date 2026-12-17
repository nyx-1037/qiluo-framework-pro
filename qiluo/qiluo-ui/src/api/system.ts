// 系统管理 + 系统监控全部接口（协议见 @/types/api，路由以后端 Controller 为准）
// request 泛型 T 为完整响应类型：data 包裹的接口传 ApiResponse<载荷>，顶层平铺字段的传扩展类型
import request from '@/utils/request'
import type {
  ApiResponse,
  AvatarResult,
  CacheInfo,
  DictData,
  DeptItem,
  DeptTreeNode,
  FileUploadResult,
  FileUrlResult,
  OptionSelectItem,
  PageQuery,
  PostItem,
  ProfileResult,
  RoleMenuTreeResult,
  ServiceModule,
  SysCache,
  SysConfig,
  SysDictType,
  SysFile,
  SysLogininfor,
  SysMenu,
  SysNotice,
  SysOssConfig,
  SysOperLog,
  SysRole,
  SysUser,
  SysUserOnline,
  TenantInfo,
  TreeSelect,
  UserOption,
} from '@/types/api'

// ============ 字典（dict store 依赖） ============

// 按字典类型查询字典数据
export function getDicts(dictType: string) {
  return request.get<ApiResponse<DictData[]>>(`/system/dict/data/type/${dictType}`)
}

// ============ 用户管理 ============

// 用户分页列表
export function listUser(params: PageQuery) {
  return request.list<SysUser>('/system/user/list', { params })
}

// 用户详情（data=用户、roleIds/roles/postIds 平铺顶层）
export function getUser(userId: number) {
  return request.get<ApiResponse<SysUser> & { roleIds?: number[]; roles?: SysRole[]; postIds?: number[] }>(
    `/system/user/${userId}`,
  )
}

export function addUser(data: SysUser) {
  return request.post<ApiResponse<null>>('/system/user', data)
}

export function updateUser(data: SysUser) {
  return request.put<ApiResponse<null>>('/system/user', data)
}

export function delUser(userIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/user/${userIds.join(',')}`)
}

// 重置密码
export function resetUserPwd(userId: number, password: string) {
  return request.put<ApiResponse<null>>('/system/user/resetPwd', { userId, password })
}

// 修改用户状态
export function changeUserStatus(userId: number, status: string) {
  return request.put<ApiResponse<null>>('/system/user/changeStatus', { userId, status })
}

// 分配角色（PUT /system/user/authRole?userId=&roleIds=，query 参数）
export function authRole(userId: number, roleIds: number[]) {
  return request.put<ApiResponse<null>>('/system/user/authRole', null, {
    params: { userId, roleIds: roleIds.join(',') },
  })
}

// 分配服务模块（PUT /system/user/authModule?userId=&moduleIds=，query 参数，全量同步）
export function authModule(userId: number, moduleIds: number[]) {
  return request.put<ApiResponse<null>>('/system/user/authModule', null, {
    params: { userId, moduleIds: moduleIds.join(',') },
  })
}

// 用户服务模块授权详情（GET /system/user/authModule/{userId}：user + 展示态 modules）
export function getUserAuthModule(userId: number) {
  return request.get<ApiResponse<SysUser> & { modules?: ServiceModule[] }>(
    `/system/user/authModule/${userId}`,
  )
}

// 角色下拉
export function roleOptionselect() {
  return request.get<ApiResponse<SysRole[]>>('/system/role/optionselect')
}

// ============ 用户候选选择器（US-07/US-04：负责人/管理员远程搜索，禁手填 ID 红线） ============

// 用户远程搜索（tenantId 仅超管生效；keyword 按账号/昵称模糊）
export function userOptionselect(params: {
  tenantId?: number
  keyword?: string
  pageNum?: number
  pageSize?: number
}) {
  return request.list<UserOption>('/system/user/optionselect', { params })
}

// ============ 租户管理（超管专用，02 §5.1 T1-T11） ============

// 租户分页列表
export function listTenant(params: PageQuery & {
  tenantName?: string
  tenantCode?: string
  status?: string
}) {
  return request.list<TenantInfo>('/system/tenant/list', { params })
}

// 租户详情（data=租户实体，当前管理员 admins 平铺顶层）
export function getTenant(tenantId: number) {
  return request.get<ApiResponse<TenantInfo> & { admins?: UserOption[] }>(
    `/system/tenant/${tenantId}`,
  )
}

export function addTenant(data: Partial<TenantInfo>) {
  return request.post<ApiResponse<null>>('/system/tenant', data)
}

export function updateTenant(data: Partial<TenantInfo>) {
  return request.put<ApiResponse<null>>('/system/tenant', data)
}

// 启停（停用触发服务端清该租户在线会话，ADR-10；平台默认租户禁停用）
export function changeTenantStatus(tenantId: number, status: string) {
  return request.put<ApiResponse<null>>('/system/tenant/changeStatus', { tenantId, status })
}

// 批量软删（path 逗号分隔；有用户的租户服务端拒绝）
export function delTenant(tenantIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/tenant/${tenantIds.join(',')}`)
}

// 租户下拉数据源（超管选公司；keyword 名称/编码模糊）
export function tenantOptionselect(keyword?: string) {
  return request.get<ApiResponse<OptionSelectItem[]>>('/system/tenant/optionselect', {
    params: { keyword },
  })
}

// 管理员候选（远程搜索，仅该租户启用用户）
export function tenantAdminCandidates(
  tenantId: number,
  params: { userName?: string; pageNum?: number; pageSize?: number },
) {
  return request.list<UserOption>(`/system/tenant/adminCandidates/${tenantId}`, { params })
}

// 分配/变更管理员（全量替换语义，US-04）
export function assignTenantAdmin(tenantId: number, userId: number) {
  return request.put<ApiResponse<null>>('/system/tenant/assignAdmin', { tenantId, userId })
}

// 超管进入租户视角（成功后前端重拉 getInfo + getRouters）
export function switchTenantView(tenantId: number) {
  return request.post<ApiResponse<null>>(`/system/tenant/switch/${tenantId}`)
}

// 超管退出租户视角
export function exitTenantView() {
  return request.delete<ApiResponse<null>>('/system/tenant/switch')
}

// ============ 部门管理（树，02 §5.2 D1-D9） ============

// 部门平铺列表（前端组树，对齐 menu 页模式；tenantId 仅超管生效）
export function listDept(params?: { deptName?: string; status?: string; tenantId?: number }) {
  return request.get<ApiResponse<DeptItem[]>>('/system/dept/list', { params })
}

export function getDept(deptId: number) {
  return request.get<ApiResponse<DeptItem>>(`/system/dept/${deptId}`)
}

// 编辑用平铺列表（排除自身及子孙，防环）
export function listDeptExcludeDeptId(deptId: number) {
  return request.get<ApiResponse<DeptItem[]>>(`/system/dept/list/exclude/${deptId}`)
}

export function addDept(data: Partial<DeptItem>) {
  return request.post<ApiResponse<null>>('/system/dept', data)
}

export function updateDept(data: Partial<DeptItem>) {
  return request.put<ApiResponse<null>>('/system/dept', data)
}

export function changeDeptStatus(deptId: number, status: string) {
  return request.put<ApiResponse<null>>('/system/dept/changeStatus', { deptId, status })
}

export function delDept(deptId: number) {
  return request.delete<ApiResponse<null>>(`/system/dept/${deptId}`)
}

// 部门树选择数据源（用户表单等；status 传 '0' 过滤停用，tenantId 仅超管生效）
export function deptTreeselect(params?: { status?: string; tenantId?: number }) {
  return request.get<ApiResponse<DeptTreeNode[]>>('/system/dept/treeselect', { params })
}

// 部门平铺简表（其它表单用）
export function deptOptionselect(params?: { status?: string; tenantId?: number }) {
  return request.get<ApiResponse<OptionSelectItem[]>>('/system/dept/optionselect', { params })
}

// ============ 岗位管理（平铺分页，02 §5.3 P1-P7） ============

export function listPost(params: PageQuery & {
  postName?: string
  postCode?: string
  status?: string
  tenantId?: number
}) {
  return request.list<PostItem>('/system/post/list', { params })
}

export function getPost(postId: number) {
  return request.get<ApiResponse<PostItem>>(`/system/post/${postId}`)
}

export function addPost(data: Partial<PostItem>) {
  return request.post<ApiResponse<null>>('/system/post', data)
}

export function updatePost(data: Partial<PostItem>) {
  return request.put<ApiResponse<null>>('/system/post', data)
}

export function changePostStatus(postId: number, status: string) {
  return request.put<ApiResponse<null>>('/system/post/changeStatus', { postId, status })
}

// 批量删（path 逗号分隔；已分配用户的岗位服务端拒绝）
export function delPost(postIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/post/${postIds.join(',')}`)
}

// 岗位多选下拉数据源（用户表单；tenantId 仅超管生效）
export function postOptionselect(params?: { status?: string; tenantId?: number }) {
  return request.get<ApiResponse<OptionSelectItem[]>>('/system/post/optionselect', { params })
}

// ============ 个人中心 ============

// 当前登录用户个人信息（data=用户完整信息、roleGroup 平铺顶层）
export function getUserProfile() {
  return request.get<ProfileResult>('/system/user/profile')
}

// 修改个人资料（后端仅消费 nickName/email/phonenumber/sex 四字段）
export function updateUserProfile(
  data: Pick<SysUser, 'nickName' | 'email' | 'phonenumber' | 'sex'>,
) {
  return request.put<ApiResponse<null>>('/system/user/profile', data)
}

// 修改密码（PUT JSON body：oldPassword/newPassword，不走 query）
export function updateUserPwd(data: { oldPassword: string; newPassword: string }) {
  return request.put<ApiResponse<null>>('/system/user/profile/updatePwd', data)
}

// 上传头像（multipart，FormData 字段名必须为 avatarfile，由调用方组装）
export function uploadAvatar(formData: FormData) {
  return request.post<AvatarResult>('/system/user/profile/avatar', formData)
}

// 服务模块授权列表（个人中心「服务授权」页，展示态含 opened/openTime/openType）
export function getUserProfileModules() {
  return request.get<ApiResponse<ServiceModule[]>>('/system/user/profile/modules')
}

// 自助开通服务模块（开通后须重拉 getInfo 同步权限与菜单）
export function openUserModule(moduleKey: string) {
  return request.post<ApiResponse<null>>(`/system/user/profile/modules/${moduleKey}`)
}

// 自助取消服务模块授权（基础模块不可取消；取消后须重拉 getInfo 同步权限）
export function closeUserModule(moduleKey: string) {
  return request.delete<ApiResponse<null>>(`/system/user/profile/modules/${moduleKey}`)
}

// ============ 服务模块管理（服务模块开通制管理页） ============

export function listModule(params: PageQuery) {
  return request.list<ServiceModule>('/system/module/list', { params })
}

// 模块详情（data=模块实体，绑定菜单ID集合在 data.menuIds）
export function getModule(moduleId: number) {
  return request.get<ApiResponse<ServiceModule>>(`/system/module/${moduleId}`)
}

export function addModule(data: ServiceModule) {
  return request.post<ApiResponse<null>>('/system/module', data)
}

export function updateModule(data: ServiceModule) {
  return request.put<ApiResponse<null>>('/system/module', data)
}

// 修改模块状态（0启用 1停用）
export function changeModuleStatus(moduleId: number, status: string) {
  return request.put<ApiResponse<null>>('/system/module/changeStatus', { moduleId, status })
}

export function delModule(moduleIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/module/${moduleIds.join(',')}`)
}

// ============ 角色管理 ============

export function listRole(params: PageQuery) {
  return request.list<SysRole>('/system/role/list', { params })
}

export function getRole(roleId: number) {
  return request.get<ApiResponse<SysRole>>(`/system/role/${roleId}`)
}

export function addRole(data: SysRole) {
  return request.post<ApiResponse<null>>('/system/role', data)
}

// 编辑角色（含 menuIds → 后端同步角色菜单授权）
export function updateRole(data: SysRole) {
  return request.put<ApiResponse<null>>('/system/role', data)
}

export function delRole(roleIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/role/${roleIds.join(',')}`)
}

export function changeRoleStatus(roleId: number, status: string) {
  return request.put<ApiResponse<null>>('/system/role/changeStatus', { roleId, status })
}

// 角色已授权菜单树：{ checkedKeys, menus } 平铺顶层（路径在 menu 控制器下）
export function roleMenuTreeselect(roleId: number) {
  return request.get<RoleMenuTreeResult>(`/system/menu/roleMenuTreeselect/${roleId}`)
}

// ============ 菜单管理 ============

// 菜单平铺列表（前端组树）
export function listMenu(params?: PageQuery) {
  return request.get<ApiResponse<SysMenu[]>>('/system/menu/list', { params })
}

export function getMenu(menuId: number) {
  return request.get<ApiResponse<SysMenu>>(`/system/menu/${menuId}`)
}

export function addMenu(data: SysMenu) {
  return request.post<ApiResponse<null>>('/system/menu', data)
}

export function updateMenu(data: SysMenu) {
  return request.put<ApiResponse<null>>('/system/menu', data)
}

export function delMenu(menuId: number) {
  return request.delete<ApiResponse<null>>(`/system/menu/${menuId}`)
}

// 菜单下拉树
export function menuTreeselect() {
  return request.get<ApiResponse<TreeSelect[]>>('/system/menu/treeselect')
}

// 批量保存同级菜单排序（拖拽排序：[{ menuId, orderNum }]）
export function sortMenu(data: Pick<SysMenu, 'menuId' | 'orderNum'>[]) {
  return request.put<ApiResponse<null>>('/system/menu/sort', data)
}

// ============ 通知公告 ============

export function listNotice(params: PageQuery) {
  return request.list<SysNotice>('/system/notice/list', { params })
}

export function getNotice(noticeId: number) {
  return request.get<ApiResponse<SysNotice>>(`/system/notice/${noticeId}`)
}

export function addNotice(data: SysNotice) {
  return request.post<ApiResponse<null>>('/system/notice', data)
}

export function updateNotice(data: SysNotice) {
  return request.put<ApiResponse<null>>('/system/notice', data)
}

export function delNotice(noticeIds: number[]) {
  return request.delete<ApiResponse<null>>(`/system/notice/${noticeIds.join(',')}`)
}

// ============ 字典类型 ============

export function listDictType(params: PageQuery) {
  return request.list<SysDictType>('/system/dict/type/list', { params })
}

export function getDictType(dictId: number) {
  return request.get<ApiResponse<SysDictType>>(`/system/dict/type/${dictId}`)
}

export function addDictType(data: SysDictType) {
  return request.post<ApiResponse<null>>('/system/dict/type', data)
}

export function updateDictType(data: SysDictType) {
  return request.put<ApiResponse<null>>('/system/dict/type', data)
}

export function delDictType(dictIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/dict/type/${dictIds.join(',')}`)
}

// 刷新字典缓存（注意为 DELETE 方法）
export function refreshDictCache() {
  return request.delete<ApiResponse<null>>('/system/dict/type/refreshCache')
}

// ============ 字典数据 ============

export function listDictData(params: PageQuery & { dictType?: string }) {
  return request.list<DictData>('/system/dict/data/list', { params })
}

export function addDictData(data: DictData) {
  return request.post<ApiResponse<null>>('/system/dict/data', data)
}

export function updateDictData(data: DictData) {
  return request.put<ApiResponse<null>>('/system/dict/data', data)
}

export function delDictData(dictCodes: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/dict/data/${dictCodes.join(',')}`)
}

// ============ 参数配置 ============

export function listConfig(params: PageQuery) {
  return request.list<SysConfig>('/system/config/list', { params })
}

export function getConfig(configId: number) {
  return request.get<ApiResponse<SysConfig>>(`/system/config/${configId}`)
}

export function addConfig(data: SysConfig) {
  return request.post<ApiResponse<null>>('/system/config', data)
}

export function updateConfig(data: SysConfig) {
  return request.put<ApiResponse<null>>('/system/config', data)
}

export function delConfig(configIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/config/${configIds.join(',')}`)
}

// 刷新参数缓存（DELETE 方法）
export function refreshConfigCache() {
  return request.delete<ApiResponse<null>>('/system/config/refreshCache')
}

// ============ 文件管理 ============

export function listFile(params: PageQuery) {
  return request.list<SysFile>('/system/file/list', { params })
}

export function delFile(fileIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/file/${fileIds.join(',')}`)
}

// 获取文件访问地址（云存储为签名临时地址，local 为 /profile/upload/...）
export function getFileUrl(fileId: number) {
  return request.get<FileUrlResult>(`/system/file/${fileId}/url`)
}

// 上传文件（FormData：file + 可选 type）
export function uploadFile(formData: FormData) {
  return request.post<FileUploadResult>('/system/file/upload', formData)
}

// ============ 存储配置 ============

export function listOssConfig(params: PageQuery) {
  return request.list<SysOssConfig>('/system/oss/config/list', { params })
}

export function getOssConfig(ossConfigId: number) {
  return request.get<ApiResponse<SysOssConfig>>(`/system/oss/config/${ossConfigId}`)
}

export function addOssConfig(data: SysOssConfig) {
  return request.post<ApiResponse<null>>('/system/oss/config', data)
}

// 编辑（secretKey 回显为 ****** 掩码，原样回传后端识别掩码跳过更新）
export function updateOssConfig(data: SysOssConfig) {
  return request.put<ApiResponse<null>>('/system/oss/config', data)
}

export function delOssConfig(ossConfigIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/system/oss/config/${ossConfigIds.join(',')}`)
}

// 设为默认存储
export function setOssDefault(configKey: string) {
  return request.put<ApiResponse<null>>(`/system/oss/config/default/${configKey}`)
}

// ============ 在线用户 ============

export function listOnline(params: PageQuery) {
  return request.list<SysUserOnline>('/monitor/online/list', { params })
}

// 强退
export function forceLogout(tokenId: string) {
  return request.delete<ApiResponse<null>>(`/monitor/online/${tokenId}`)
}

// ============ 操作日志 ============

export function listOperLog(params: PageQuery) {
  return request.list<SysOperLog>('/monitor/operlog/list', { params })
}

export function delOperLog(operIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/monitor/operlog/${operIds.join(',')}`)
}

export function cleanOperLog() {
  return request.delete<ApiResponse<null>>('/monitor/operlog/clean')
}

// ============ 登录日志 ============

export function listLogininfor(params: PageQuery) {
  return request.list<SysLogininfor>('/monitor/logininfor/list', { params })
}

export function delLogininfor(infoIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/monitor/logininfor/${infoIds.join(',')}`)
}

export function cleanLogininfor() {
  return request.delete<ApiResponse<null>>('/monitor/logininfor/clean')
}

// 解锁（清除该用户的 Redis 登录重试锁定）
export function unlockLogininfor(userName: string) {
  return request.get<ApiResponse<null>>(`/monitor/logininfor/unlock/${userName}`)
}

// ============ 缓存监控 ============

// 缓存监控概览：data = { info, dbSize, commandStats }
export function getCacheInfo() {
  return request.get<ApiResponse<CacheInfo>>('/monitor/cache')
}

// 缓存名称列表
export function getCacheNames() {
  return request.get<ApiResponse<SysCache[]>>('/monitor/cache/getNames')
}

// 指定缓存名称下的键列表
export function getCacheKeys(cacheName: string) {
  return request.get<ApiResponse<string[]>>(`/monitor/cache/getKeys/${cacheName}`)
}

// 键内容
export function getCacheValue(cacheName: string, cacheKey: string) {
  return request.get<ApiResponse<SysCache>>(`/monitor/cache/getValue/${cacheName}/${cacheKey}`)
}

export function clearCacheName(cacheName: string) {
  return request.delete<ApiResponse<null>>(`/monitor/cache/clearCacheName/${cacheName}`)
}

export function clearCacheKey(cacheKey: string) {
  return request.delete<ApiResponse<null>>(`/monitor/cache/clearCacheKey/${cacheKey}`)
}

export function clearCacheAll() {
  return request.delete<ApiResponse<null>>('/monitor/cache/clearCacheAll')
}

// 统一导出（业务侧便捷引用）
export type { ApiResponse, PageQuery }
