// 后端协议类型定义（AjaxResult / TableDataInfo 协议）
// AjaxResult 本质是 HashMap：业务载荷在 data 字段（DATA_TAG），附加键（token/user/roles 等）平铺在顶层

// 统一响应（code === 200 成功，601 为 warn 提示）
export interface ApiResponse<T = unknown> {
  code: number
  msg: string
  data?: T
  [key: string]: unknown
}

// 分页表格响应
export interface TableDataInfo<T = unknown> {
  code: number
  msg: string
  total: number
  rows: T[]
}

// 登录表单（code/uuid 为滑块验证码 ticket，批次 8 接入；当前后端开关关闭时可不传）
export interface LoginFormData {
  username: string
  password: string
  code?: string
  uuid?: string
}

// tianai 验证码类型（sys_config sys.account.captchaTypes 可配的 4 种，1.5.2 原生支持）
export type CaptchaType = 'SLIDER' | 'ROTATE' | 'CONCAT' | 'WORD_IMAGE_CLICK'

// tianai ImageCaptchaVO（GET /captcha/generate 的 captcha 字段，tianai-captcha 1.5.2 契约）
export interface ImageCaptchaVO {
  type?: CaptchaType
  /** 背景图（base64；CONCAT 下发的背景自带错位缝，无独立拼图） */
  backgroundImage?: string
  /** 移动图（base64）：SLIDER=拼图块、ROTATE=预旋转的透明长条画布、WORD_IMAGE_CLICK=按序点选提示条、CONCAT=无 */
  templateImage?: string
  backgroundImageTag?: string
  templateImageTag?: string
  backgroundImageWidth?: number
  backgroundImageHeight?: number
  templateImageWidth?: number
  templateImageHeight?: number
  /** 扩展数据：CONCAT 下发 { randomY }（上带错位切缝的原始纵坐标，滑动层裁剪用） */
  data?: { randomY?: number } | null
}

// GET /captcha/generate 响应：captcha/secretKey 平铺在顶层
export interface CaptchaGenerateResult extends ApiResponse<null> {
  captcha?: ImageCaptchaVO
  secretKey?: string
}

// POST /captcha/check 响应：ticket/uuid 平铺在顶层（登录时 code=ticket、uuid 透传）
export interface CaptchaCheckResult extends ApiResponse<null> {
  ticket?: string
  uuid?: string
}

// ============ 首页概览 / 数据大屏（字段名与后端契约一致） ============

// 登录趋势单点
export interface LoginTrendPoint {
  date: string
  count: number
}

// 操作类型分布单点（name 对应字典 sys_oper_type 标签）
export interface OperTypeDistPoint {
  name: string
  value: number
}

// 按存储类型的文件统计（fileType：aliyun/tencent/minio/local）
export interface FileStatItem {
  fileType: string
  count: number
  totalSize: number
}

// GET /dashboard/home 响应 data（登录即可见，无后台敏感数据）
export interface HomeStats {
  fileStats?: FileStatItem[]
  unreadNoticeCount?: number
}

// 首页公告条目（GET /dashboard/notices，readFlag 为当前用户已读标记）
export interface HomeNotice {
  noticeId: number
  noticeTitle: string
  /** 1通知 2公告 */
  noticeType: string
  noticeContent?: string
  createTime?: string
  readFlag: boolean
}

// GET /dashboard/notices 响应 data
export interface HomeNoticeResult {
  list?: HomeNotice[]
  unread?: number
}

// GET /dashboard/screen 响应 data（需 system:screen:list 权限）
export interface ScreenStats {
  loginTrend?: LoginTrendPoint[]
  operTypeDist?: OperTypeDistPoint[]
  onlineCount?: number
  fileStats?: FileStatItem[]
  userCount?: number
  roleCount?: number
  noticeCount?: number
  aiSessionCount?: number
  aiMessageCount?: number
  tableCount?: number
  tableTotalSize?: number
}

// 通知公告（管理页实体；noticeType：1通知 2公告；status：0正常 1关闭）
export interface SysNotice {
  noticeId?: number
  noticeTitle?: string
  noticeType?: string
  noticeContent?: string
  status?: string
  createBy?: string
  createTime?: string
  remark?: string
  [key: string]: unknown
}

// 当前登录用户
export interface UserInfo {
  userId?: number
  userName: string
  nickName?: string
  avatar?: string
  phonenumber?: string
  email?: string
  /** 性别（sys_user_sex 字典值：0 男 / 1 女 / 2 未知） */
  sex?: string
  /** 创建时间 */
  createTime?: string
  /** 所属部门（GET /system/user/profile 返回，展示用 deptName） */
  dept?: DeptInfo
  /** 拥有的角色列表（GET /system/user/profile 返回完整角色实体） */
  roles?: SysRole[]
  [key: string]: unknown
}

// getInfo 响应：user/roles/permissions/modules 平铺在顶层
export interface InfoResult extends ApiResponse<null> {
  user?: UserInfo
  roles?: string[]
  permissions?: string[]
  /** 服务模块授权列表（服务模块开通制：前端据此渲染锁标与首次使用开通弹窗） */
  modules?: ServiceModule[]
  /** 多租户扩展：是否超级管理员（userId==1，服务端口径） */
  isSuperAdmin?: boolean
  /** 多租户扩展：会话角色是否含 company_admin（服务端计算下发，前端不自判） */
  isCompanyAdmin?: boolean
  /** 多租户扩展：超管当前视角租户（null=平台全量视角） */
  viewTenantId?: number | null
  /** 多租户扩展：会话归属公司简要（超管未切视角时为 null=平台全量视角） */
  tenant?: TenantBrief | null
}

// POST /login 响应：token 平铺在顶层
export interface LoginResult extends ApiResponse<null> {
  token?: string
}

// 后端菜单项（getRouters 返回的动态路由树节点，RouterVo 协议）
export interface MenuItem {
  name: string
  path: string
  hidden?: boolean
  redirect?: string
  /** 'Layout' 表示布局组件，其余为 @/views 下的视图路径（如 system/user/index） */
  component?: string
  alwaysShow?: boolean
  meta?: MenuMeta
  children?: MenuItem[]
}

// 带 index signature 以兼容 vue-router 的 RouteMeta（Record<string | number | symbol, unknown>）
export interface MenuMeta {
  title: string
  icon?: string
  noCache?: boolean
  link?: string
  /** 所属服务模块键（服务模块开通制：未开通模块的菜单弹窗引导开通） */
  moduleKey?: string
  [key: string | number | symbol]: unknown
}

// ============ 服务模块开通制 ============

// 服务模块（RAM 风格：角色决定权限上限，模块开通决定实际可用面）
export interface ServiceModule {
  moduleId?: number
  moduleKey?: string
  moduleName?: string
  description?: string
  icon?: string
  /** 是否基础模块（1是：全账号默认开通且不可取消） */
  isBase?: string
  /** 是否允许自助开通/取消（1是 0否：仅管理员授权） */
  selfOpen?: string
  /** API前缀（分号分隔，模块级限流路由用） */
  apiPrefix?: string
  /** 模块状态（0启用 1停用） */
  status?: string
  sort?: number
  /** 绑定菜单ID集合（管理页编辑回显） */
  menuIds?: number[]
  /** 展示态：当前用户是否已开通 */
  opened?: boolean
  /** 展示态：开通时间 */
  openTime?: string
  /** 展示态：开通方式（1自助开通 2管理员授权） */
  openType?: string
  remark?: string
  createTime?: string
  [key: string]: unknown
}

// ============ 系统管理实体 ============

// 用户
export interface SysUser {
  userId?: number
  deptId?: number | null
  userName?: string
  nickName?: string
  email?: string
  phonenumber?: string
  sex?: string
  password?: string
  status?: string
  remark?: string
  /** 已分配角色 id 集合（getInfo 编辑回显时在顶层返回） */
  roleIds?: number[]
  /** 已分配岗位 id 集合（交互字段，落 sys_user_post；编辑回显/提交） */
  postIds?: number[]
  /** 角色下拉列表（GET /system/user/ 顶层返回全量角色） */
  roles?: SysRole[]
  /** 所属租户（仅超管可显式指定；公司管理员创建时服务端强制会话租户覆盖） */
  tenantId?: number
  /** 出参：所属公司名称（列表 join 带出，超管列表"所属公司"列） */
  tenantName?: string
  /** 出参：部门名称（join 带出） */
  deptName?: string
  /** 出参：岗位名逗号拼接 */
  postNames?: string
  loginIp?: string
  loginDate?: string
  createTime?: string
  [key: string]: unknown
}

// 角色
export interface SysRole {
  roleId?: number
  roleName?: string
  roleKey?: string
  roleSort?: number
  /** 菜单树选择项是否关联显示：true=父子联动（check-strictly=false） */
  menuCheckStrictly?: boolean
  status?: string
  remark?: string
  menuIds?: number[]
  createTime?: string
  [key: string]: unknown
}

// 菜单（menuType：M 目录 / C 菜单 / F 按钮；isFrame 0=是外链；isCache 0=缓存）
export interface SysMenu {
  menuId?: number
  menuName?: string
  parentId?: number
  parentName?: string
  orderNum?: number
  path?: string
  component?: string
  query?: string
  routeName?: string
  isFrame?: string
  isCache?: string
  menuType?: string
  visible?: string
  status?: string
  perms?: string
  icon?: string
  children?: SysMenu[]
  [key: string]: unknown
}

// 树选择节点（treeselect / roleMenuTreeselect 返回）
export interface TreeSelect {
  id?: number
  label?: string
  children?: TreeSelect[]
}

// 字典类型
export interface SysDictType {
  dictId?: number
  dictName?: string
  dictType?: string
  status?: string
  remark?: string
  createTime?: string
  [key: string]: unknown
}

// 字典数据项
export interface DictData {
  dictCode?: number
  dictSort?: number
  dictLabel?: string
  dictValue?: string
  dictType?: string
  listClass?: string
  isDefault?: string
  status?: string
  remark?: string
  [key: string]: unknown
}

// 参数配置（configType：Y=系统内置 N=普通）
export interface SysConfig {
  configId?: number
  configName?: string
  configKey?: string
  configValue?: string
  configType?: string
  remark?: string
  createTime?: string
  [key: string]: unknown
}

// 文件记录（fileType：aliyun/tencent/minio/local）
export interface SysFile {
  fileId?: number
  fileName?: string
  originalName?: string
  fileKey?: string
  fileType?: string
  mimeType?: string
  fileSize?: number
  createTime?: string
  [key: string]: unknown
}

// 上传响应：fileId/fileName/fileType/url 平铺在顶层
export interface FileUploadResult extends ApiResponse<null> {
  fileId?: number
  fileName?: string
  fileType?: string
  url?: string
}

// 获取文件访问地址响应：url 平铺在顶层
export interface FileUrlResult extends ApiResponse<null> {
  url?: string
}

// 对象存储配置（status：0=默认存储 1=停用；secretKey 回显为 ****** 掩码）
export interface SysOssConfig {
  ossConfigId?: number
  configKey?: string
  accessKey?: string
  secretKey?: string
  endpoint?: string
  bucketName?: string
  isHttps?: string
  status?: string
  remark?: string
  [key: string]: unknown
}

// 在线用户（loginTime 为毫秒时间戳）
export interface SysUserOnline {
  tokenId?: string
  userName?: string
  ipaddr?: string
  loginLocation?: string
  browser?: string
  os?: string
  loginTime?: number
  [key: string]: unknown
}

// 操作日志（businessType 对应字典 sys_oper_type）
export interface SysOperLog {
  operId?: number
  title?: string
  businessType?: number
  method?: string
  requestMethod?: string
  operatorType?: number
  operName?: string
  operUrl?: string
  operIp?: string
  operLocation?: string
  operParam?: string
  jsonResult?: string
  status?: string
  errorMsg?: string
  operTime?: string
  costTime?: number
  [key: string]: unknown
}

// 登录日志（status：0=成功 1=失败）
export interface SysLogininfor {
  infoId?: number
  userName?: string
  ipaddr?: string
  loginLocation?: string
  browser?: string
  os?: string
  status?: string
  msg?: string
  loginTime?: string
  [key: string]: unknown
}

// 缓存对象（缓存键管理）
export interface SysCache {
  cacheName?: string
  cacheKey?: string
  cacheValue?: string
  remark?: string
}

// 缓存监控响应 data：Redis info / dbSize / commandStats
export interface CacheInfo {
  info?: Record<string, string>
  dbSize?: number
  commandStats?: { name?: string; value?: string }[]
}

// roleMenuTreeselect 响应：checkedKeys / menus 平铺在顶层
export interface RoleMenuTreeResult extends ApiResponse<null> {
  checkedKeys?: number[]
  menus?: TreeSelect[]
}

// 分页查询参数基础
export interface PageQuery {
  pageNum?: number
  pageSize?: number
  [key: string]: unknown
}

// ============ 多租户组织域（租户=公司，ADR-02；类型与 02 契约 §3/§7.1 一致） ============

// 租户（=公司组织；tenantCode 全平台唯一活记录，status：0正常 1停用）
export interface TenantInfo {
  tenantId: number
  tenantCode: string
  tenantName: string
  contactUserName?: string
  contactPhone?: string
  status: string
  /** 出参：该租户用户数（列表页删除守卫预判展示） */
  userCount?: number
  remark?: string
  createTime?: string
  [key: string]: unknown
}

// getInfo.tenant 下发的会话公司简要（超管未切视角时为 null）
export interface TenantBrief {
  tenantId: number
  tenantName: string
  tenantCode: string
  status: string
}

// 部门（租户内 parentId 树；tenantId 出参由服务端写入）
export interface DeptItem {
  deptId: number
  tenantId: number
  parentId: number
  deptName: string
  /** 负责人用户ID（选择器选取，本租户候选） */
  leaderUserId?: number
  /** 出参：负责人昵称（join 带出） */
  leaderName?: string
  phone?: string
  orderNum: number
  status: string
  /** 树接口返回 */
  children?: DeptItem[]
  [key: string]: unknown
}

// 部门树选择节点（GET /system/dept/treeselect 返回，复用 TreeSelect 形态并携带 status）
export interface DeptTreeNode {
  id: number
  label: string
  status: string
  children?: DeptTreeNode[]
}

// 岗位（租户内平铺；postCode 同租户唯一）
export interface PostItem {
  postId: number
  tenantId: number
  postName: string
  postCode: string
  orderNum: number
  status: string
  [key: string]: unknown
}

// 通用下拉选项（OptionSelectVO：extra 存编码/昵称等副显示，如"名称（编码）"）
export interface OptionSelectItem {
  value: number
  label: string
  extra?: string
}

// 用户候选（负责人/管理员远程搜索返回项，仅启用用户）
export interface UserOption {
  userId: number
  userName: string
  nickName: string
  status: string
}

// 部门（个人中心信息展示用精简实体，完整部门管理暂无独立接口）
// @deprecated 既有预留残留，组织管理上线后升级为 DeptItem 别名保留兼容，新代码一律用 DeptItem
export type DeptInfo = DeptItem

// GET /system/user/profile 响应：data=用户完整信息、roleGroup 平铺在顶层
export interface ProfileResult extends ApiResponse<UserInfo> {
  roleGroup?: string
}

// POST /system/user/profile/avatar 响应：imgUrl 平铺在顶层（local 存储为 /profile/upload/... 相对路径）
export interface AvatarResult extends ApiResponse<null> {
  imgUrl?: string
}

// ============ AI 模块 ============

// AI模型配置（status：0=正常 1=停用；is_default：1=默认模型；api_key 回显为 ****** 掩码）
export interface AiModelConfig {
  modelId?: number
  configKey?: string
  modelName?: string
  provider?: string
  baseUrl?: string
  apiKey?: string
  model?: string
  systemPrompt?: string
  temperature?: number
  maxTokens?: number
  maxMessages?: number
  timeoutSeconds?: number
  supportsThinking?: string
  isDefault?: string
  status?: string
  remark?: string
  [key: string]: unknown
}

// AI对话会话
export interface AiChatSession {
  sessionId?: number
  userId?: number
  title?: string
  modelId?: number
  createTime?: string
  updateTime?: string
  [key: string]: unknown
}

// AI对话消息（role：user/assistant；thinking 为思考过程内容）
export interface AiChatMessage {
  messageId?: number
  sessionId?: number
  role?: string
  content?: string
  thinking?: string
  thinkingDepth?: string
  modelName?: string
  totalTokens?: number
  createTime?: string
  [key: string]: unknown
}

// 思考深度（none/low/medium/high，映射 OpenAI 兼容 reasoning_effort）
export type ThinkingDepth = 'none' | 'low' | 'medium' | 'high'

// ============ 站点公开配置 ============

// GET /site/config 响应：siteName/siteTitle 平铺顶层，registerEnabled/captchaEnabled 为布尔
export interface SiteConfigResult extends ApiResponse<null> {
  siteName?: string
  siteTitle?: string
  registerEnabled?: boolean
  captchaEnabled?: boolean
}
