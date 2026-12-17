package com.qiluo.system.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import com.qiluo.system.domain.SysTenant;

/**
 * 租户管理 数据层
 *
 * 注意：sys_tenant 为平台级共享表（不在租户隔离表白名单内），本 mapper 各语句的
 * 租户数据面由显式 tenant_id 条件承担；列表 userCount 不内联 sys_user 标量子查询
 * （N-6：防租户视角下拦截器 fail-closed），改由 selectUserCountGroup 分组聚合、Service 层填充。
 *
 * @author qiluo
 */
public interface SysTenantMapper
{
    /**
     * 查询租户列表（不含 user_count 列，该瞬态字段由 Service 层聚合填充）
     *
     * @param tenant 筛选条件（tenantName/tenantCode/status）
     * @return 租户集合
     */
    public List<SysTenant> selectTenantList(SysTenant tenant);

    /**
     * 按租户分组统计用户数（del_flag='0' 口径，含停用用户——与删除守卫口径一致）
     *
     * 隔离表 sys_user 驱动的平铺查询：全量视角返回全租户计数；租户视角下拦截器自动
     * 收敛为本租户，语义自洽（N-6：列表 userCount 由本语句聚合、Service 层填充）。
     *
     * @return 每行含 tenant_id / cnt 两键
     */
    public List<Map<String, Object>> selectUserCountGroup();

    /**
     * 按ID查询租户
     *
     * @param tenantId 租户ID
     * @return 租户（不存在返回 null）
     */
    public SysTenant selectTenantById(Long tenantId);

    /**
     * 校验租户编码是否唯一（活记录范围 del_flag='0'，全平台唯一）
     *
     * @param tenantCode 租户编码
     * @return 命中的租户（唯一冲突判定：非空且 tenantId 不同）
     */
    public SysTenant checkTenantCodeUnique(String tenantCode);

    /**
     * 新增租户
     *
     * @param tenant 租户
     * @return 影响行数
     */
    public int insertTenant(SysTenant tenant);

    /**
     * 编辑租户
     *
     * @param tenant 租户
     * @return 影响行数
     */
    public int updateTenant(SysTenant tenant);

    /**
     * 批量软删（del_flag='2'）
     *
     * @param tenantIds 租户ID组
     * @return 影响行数
     */
    public int deleteTenantByIds(Long[] tenantIds);

    /**
     * 修改租户状态（仅 status/update_by/update_time）
     *
     * @param tenant 携带 tenantId + status
     * @return 影响行数
     */
    public int updateTenantStatus(SysTenant tenant);

    /**
     * 租户下拉数据源（仅 status='0'，名称/编码模糊，≤100）
     *
     * @param keyword 关键字（可空）
     * @return 租户集合
     */
    public List<SysTenant> selectTenantOptions(String keyword);

    /**
     * 统计租户用户数（del_flag='0' 口径，含停用用户——T6 删除守卫；
     * 驱动表 sys_tenant 不隔离，计数与请求上下文无关，防视角模式绕过）
     *
     * @param tenantId 租户ID
     * @return 用户数
     */
    public int countTenantUsers(Long tenantId);

    /**
     * 查询某租户持有指定角色（company_admin）的用户ID集合（T2 管理员回显/assignAdmin 全量替换）
     *
     * @param tenantId 租户ID
     * @param roleKey 角色标识（固定 company_admin）
     * @return 用户ID集合
     */
    public List<Long> selectCompanyAdminUserIds(@Param("tenantId") Long tenantId, @Param("roleKey") String roleKey);

    /**
     * 选择器查询用户候选（U6 用户下拉/T8 管理员候选共用；userName/nickName 任一非空即按"账号或昵称"模糊，
     * tenantId/status 精确过滤；驱动表 sys_user 为隔离表，租户面由拦截器与显式条件共同收敛。
     * 归属说明：SysUserMapper 接口不在本任务写入范围，该用户查询语句收敛于本 mapper）
     *
     * @param user 查询条件（userName/nickName/tenantId/status）
     * @return 用户集合（仅含 userId/tenantId/userName/nickName/status 基础列）
     */
    public List<com.qiluo.common.core.domain.entity.SysUser> selectUserOptionList(com.qiluo.common.core.domain.entity.SysUser user);
}
