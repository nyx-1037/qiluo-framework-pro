package com.qiluo.system.service;

import java.util.List;

import com.qiluo.system.domain.SysTenant;

/**
 * 租户管理 服务层（实现见组织域节点：SysTenantServiceImpl + SysTenantMapper + mapper/system/SysTenantMapper.xml）
 *
 * 契约来源：02 技术架构 §5.1（T1-T11）、§3.1（SysTenant 字段表）、ADR-10（停用清会话）。
 * 本接口按跨节点钉死签名先行创建（登录链/组织域实现均按此引用），方法语义详见各方法 javadoc。
 *
 * @author qiluo
 */
public interface ISysTenantService
{
    /**
     * 查询租户列表（分页由 Controller 经 PageHelper 包裹；筛选：tenantName/tenantCode/status）
     *
     * @param tenant 查询条件
     * @return 租户集合（行含 userCount 出参）
     */
    List<SysTenant> selectTenantList(SysTenant tenant);

    /**
     * 按ID查询租户（登录链租户状态校验、详情、getInfo.tenant 复用）
     *
     * @param tenantId 租户ID
     * @return 租户（不存在返回 null）
     */
    SysTenant selectTenantById(Long tenantId);

    /**
     * 新增租户（租户编码活记录范围唯一校验，重复抛"租户编码已存在"；status 缺省置 0）
     *
     * @param tenant 租户
     * @return 影响行数
     */
    int insertTenant(SysTenant tenant);

    /**
     * 编辑租户（tenantId 必传；编码重复抛"租户编码已存在"）
     *
     * @param tenant 租户
     * @return 影响行数
     */
    int updateTenant(SysTenant tenant);

    /**
     * 批量软删（del_flag='0' 口径统计用户数，存在用户时拒绝："该租户下存在 N 个用户，请先处理后再删除"；tenantId==1 禁删）
     *
     * @param tenantIds 租户ID组
     * @return 影响行数
     */
    int deleteTenantByIds(Long[] tenantIds);

    /**
     * 启停租户（tenantId==1 禁停用："平台默认租户不允许停用"；
     * 停用事务提交后必须联动 {@link #evictTenantSessions(Long)} 清在线会话——ADR-10）
     *
     * @param tenant 携带 tenantId + status（0/1）
     * @return 影响行数
     */
    int changeStatus(SysTenant tenant);

    /**
     * 租户下拉数据源（tenantName/tenantCode 模糊，≤100 全量，仅 status='0'；
     * Controller 负责映射 OptionSelectVO{value=tenantId, label=tenantName, extra=tenantCode}）
     *
     * @param keyword 关键字（可空）
     * @return 租户集合
     */
    List<SysTenant> selectTenantOptions(String keyword);

    /**
     * 分配/变更租户管理员（全量替换 sys_user_role 的 company_admin 绑定；
     * 被选用户停用/删除时抛"用户状态已变更"；成功后对被替换管理员与新管理员 refreshOnlineUserPermissions 即时生效）
     *
     * @param tenantId 租户ID
     * @param userId 管理员用户ID
     */
    void assignAdmin(Long tenantId, Long userId);

    /**
     * 清除某租户全部在线会话（扫 login_tokens:* 删除该租户会话，在线用户下一请求 401——US-23）
     *
     * @param tenantId 租户ID
     * @return 清除的会话数
     */
    int evictTenantSessions(Long tenantId);
}
