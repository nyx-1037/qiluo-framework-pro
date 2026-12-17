package com.qiluo.common.core.tenant;

/**
 * 租户上下文（ThreadLocal 持有当前请求的租户ID）
 *
 * 线程安全约定（契约红线）：
 * 1. 唯一写入口为 JwtAuthenticationTokenFilter（每请求设置，try/finally {@link #clear()} 收口，防线程池串号）；
 * 2. 业务代码禁止直接 set（异步/调度等特殊路径如需租户作业，入口显式 set + finally clear）；
 * 3. 上下文为空（null）语义 = 不隔离：超管全量视角、匿名路径（/login 等）、无会话的调度线程。
 *
 * @author qiluo
 */
public final class TenantContext
{
    private static final ThreadLocal<Long> TENANT = new ThreadLocal<>();

    private TenantContext()
    {
    }

    /**
     * 设置当前线程租户ID（由 JwtAuthenticationTokenFilter 每请求设置）
     *
     * @param tenantId 租户ID
     */
    public static void setTenantId(Long tenantId)
    {
        TENANT.set(tenantId);
    }

    /**
     * 获取当前线程租户ID
     *
     * @return 租户ID；null = 不隔离（超管全量/匿名路径/异步线程）
     */
    public static Long getTenantId()
    {
        return TENANT.get();
    }

    /**
     * 获取当前线程租户ID（强约束版）
     *
     * @return 租户ID
     * @throws TenantException 上下文为空时抛出（隔离表写操作 fail-closed）
     */
    public static Long getRequiredTenantId()
    {
        Long tenantId = TENANT.get();
        if (tenantId == null)
        {
            throw new TenantException("当前线程缺少租户上下文，租户隔离表写操作被拒绝");
        }
        return tenantId;
    }

    /**
     * 清理当前线程租户上下文（与 set 成对，finally 必调）
     */
    public static void clear()
    {
        TENANT.remove();
    }
}
