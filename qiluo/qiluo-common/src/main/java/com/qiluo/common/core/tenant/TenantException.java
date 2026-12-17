package com.qiluo.common.core.tenant;

/**
 * 租户机制运行时异常（隔离表语句注入失败 / 上下文缺失等 fail-closed 场景）
 *
 * 由既有 GlobalExceptionHandler 的 RuntimeException 出口统一返回 500；
 * 跨租户访问不存在的资源请使用 {@link TenantNotFoundException}（映射 404）。
 *
 * @author qiluo
 */
public class TenantException extends RuntimeException
{
    private static final long serialVersionUID = 1L;

    public TenantException(String message)
    {
        super(message);
    }

    public TenantException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
