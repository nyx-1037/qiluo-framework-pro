package com.qiluo.common.core.tenant;

/**
 * 租户资源不存在异常（跨租户访问/目标资源不存在）
 *
 * 由 GlobalExceptionHandler 统一映射为 AjaxResult code=404「资源不存在」，
 * 响应体不携带目标资源任何字段——不泄露资源存在性（02 契约 ADR-08 / NFR-S2）。
 *
 * @author qiluo
 */
public class TenantNotFoundException extends RuntimeException
{
    private static final long serialVersionUID = 1L;

    public TenantNotFoundException(String message)
    {
        super(message);
    }
}
