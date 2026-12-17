package com.qiluo.common.core.tenant;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.qiluo.common.utils.SecurityUtils;

/**
 * 租户归属守卫（单条资源访问的跨租户兜底，02 契约 §5.7 总则 3）
 *
 * 隔离拦截器已保证列表查询按租户收敛；单条 get/编辑/删除需 Service 层显式调用
 * {@link #assertOwned(Long)} 校验行归属，非超管且不匹配 → 抛 {@link TenantNotFoundException}
 * → GlobalExceptionHandler 出 code=404「资源不存在」，响应体零字段（不泄露资源存在性）。
 *
 * @author qiluo
 */
public final class TenantGuard
{
    /**
     * 租户配置引用（{@link TenantProperties} 无条件注册，由 {@link TenantPropertiesBinder} 注入）；
     * null（非 Spring 环境）时按开启处理，仅依赖上下文空直通
     */
    private static volatile TenantProperties properties;

    private TenantGuard()
    {
    }

    /**
     * 断言目标行归属当前租户
     *
     * 直通规则（02 契约钉死签名）：
     * 1. 上下文为空 → 直通（超管全量视角 / 匿名 / 平台异步路径）；
     * 2. 总开关关闭（qiluo.tenant.enabled=false，02 契约 §11 S2 降级语义）→ 直通
     *    （降级时上下文本就不被设置，此为纵深防御，审查意见 22-M1/P6）；
     * 3. 超管（SecurityUtils.isAdmin）→ 直通；
     * 4. 其余：上下文租户 != rowTenantId（含行租户为 null 的异常数据）→ 抛 TenantNotFoundException。
     *
     * @param rowTenantId 目标行的 tenant_id（sys_dept/sys_post 允许空列，但业务层写入时强制赋值）
     */
    public static void assertOwned(Long rowTenantId)
    {
        Long contextTenantId = TenantContext.getTenantId();
        if (contextTenantId == null)
        {
            return;
        }
        if (properties != null && !properties.isEnabled())
        {
            // 总开关关闭：直通（降级语义下不因行归属拦截任何请求）
            return;
        }
        boolean superAdmin;
        try
        {
            superAdmin = SecurityUtils.isAdmin(SecurityUtils.getUserId());
        }
        catch (Exception e)
        {
            // 上下文非空却取不到身份（异常态）：按非超管从严判定
            superAdmin = false;
        }
        if (superAdmin || contextTenantId.equals(rowTenantId))
        {
            return;
        }
        throw new TenantNotFoundException("资源不存在");
    }

    /**
     * 仅用于向本静态工具类注入无条件注册的 {@link TenantProperties}（无任何业务逻辑）
     */
    @Component
    static class TenantPropertiesBinder
    {
        @Autowired(required = false)
        void bind(TenantProperties tenantProperties)
        {
            TenantGuard.properties = tenantProperties;
        }
    }
}
