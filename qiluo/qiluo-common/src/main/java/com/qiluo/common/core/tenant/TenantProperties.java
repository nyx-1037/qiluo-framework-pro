package com.qiluo.common.core.tenant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 多租户配置（application.yml：{@code qiluo.tenant.*}）
 *
 * <p>本类<b>无条件注册</b>（不随 enabled 门控），供 JwtAuthenticationTokenFilter / SysLoginService /
 * TenantGuard 读取降级开关；仅 {@link TenantStatementInterceptor} 按 enabled 条件注册。</p>
 *
 * <p>注入判定采用<b>正向白名单</b>（编排者裁决，覆盖 02 契约 §4.3 的 ignore-tables 运行时机制）：
 * 仅当语句驱动表（SELECT 的 from / UPDATE 的 update / DELETE 的 delete from）或 INSERT 目标表
 * ∈ {@code tables} 白名单时才注入 tenant_id；白名单外的语句一律放行。</p>
 *
 * <p><b>安全文档：不隔离表清单及理由（02 契约 §4.3，仅评审参照，不做运行时判定）</b>——
 * 新增共享表无需登记（白名单外默认放行），但新增<b>隔离表</b>必须同步登记 {@code tables}：
 * <ul>
 * <li>sys_tenant：租户表本身，列表即跨租户数据（超管管理面）</li>
 * <li>sys_menu：平台级配置全局共享，误隔离=登录即崩（空菜单）</li>
 * <li>sys_role / sys_user_role / sys_role_menu / sys_user_post：角色与关联 V1 全局共享，
 *     user_role/user_post 按 user_id 关联，用户行已被隔离，分配关系间接收窄</li>
 * <li>sys_dict_type / sys_dict_data / sys_config：平台级配置</li>
 * <li>sys_service_module / sys_module_menu / sys_user_module：服务模块开通为账号维度，与租户正交</li>
 * <li>sys_logininfor / sys_oper_log：日志按 user_id 关联（租户维度筛选列 V1.1）</li>
 * <li>sys_file / sys_oss_config / ai_model_config / ai_chat_session / ai_chat_message：
 *     V1.1 演进（访问路径收敛于隔离后的用户上下文按 user_id 查询）</li>
 * <li>sys_scheduled_task / sys_scheduled_task_log：调度为平台运维面</li>
 * <li>sys_rate_limit：平台安全面，fail-open 语义与租户无关</li>
 * </ul></p>
 *
 * @author qiluo
 */
@Component
@ConfigurationProperties(prefix = "qiluo.tenant")
public class TenantProperties
{
    /**
     * 租户机制总开关。false（降级语义，02 契约 §11 S2）：注入拦截器不注册（SQL 不注入隔离条件）、
     * 登录链不校验租户状态、请求不设置租户上下文（TenantGuard 直通）——
     * 已产生租户数据的库在此状态下退化为依赖业务代码自身守卫，回滚切换前应先停用非默认租户
     */
    private boolean enabled = true;

    /** 调试开关：true 时对每条命中注入的语句输出 DEBUG 日志「[tenant] statementId -> finalSql」 */
    private boolean debugSql = false;

    /** 隔离表白名单（正向判定，默认 V1 四张组织域表；小写表名） */
    private List<String> tables = new ArrayList<>(Arrays.asList("sys_user", "sys_dept", "sys_post", "sys_notice"));

    public boolean isEnabled()
    {
        return enabled;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    public boolean isDebugSql()
    {
        return debugSql;
    }

    public void setDebugSql(boolean debugSql)
    {
        this.debugSql = debugSql;
    }

    public List<String> getTables()
    {
        return tables;
    }

    public void setTables(List<String> tables)
    {
        this.tables = tables;
    }
}
