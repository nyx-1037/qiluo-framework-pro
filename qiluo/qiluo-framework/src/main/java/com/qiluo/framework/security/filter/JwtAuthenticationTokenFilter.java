package com.qiluo.framework.security.filter;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import com.qiluo.common.core.domain.model.LoginUser;
import com.qiluo.common.core.tenant.TenantContext;
import com.qiluo.common.core.tenant.TenantProperties;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.framework.web.service.TokenService;

/**
 * token过滤器 验证token有效性
 * 
 * @author qiluo
 */
@Component
public class JwtAuthenticationTokenFilter extends OncePerRequestFilter
{
    @Autowired
    private TokenService tokenService;

    /** 租户配置（无条件注册）；总开关关闭时不设置租户上下文（02 契约 §11 S2 降级语义，审查意见 22-M1/P6） */
    @Autowired(required = false)
    private TenantProperties tenantProperties;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException
    {
        LoginUser loginUser = tokenService.getLoginUser(request);
        try
        {
            if (StringUtils.isNotNull(loginUser))
            {
                if (StringUtils.isNull(SecurityUtils.getAuthentication()))
                {
                    tokenService.verifyToken(loginUser);
                    UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
                    authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authenticationToken);
                }
                // 租户上下文（02 契约 §4.1）：普通用户=归属租户；超管已切视角=viewTenantId；超管未切不设置（全量）。
                // qiluo.tenant.enabled=false 时跳过设置：上下文恒空 = 列表不注入、TenantGuard 直通，与拦截器不注册一致降级
                if (tenantProperties == null || tenantProperties.isEnabled())
                {
                    if (!SecurityUtils.isAdmin(loginUser.getUserId()))
                    {
                        TenantContext.setTenantId(loginUser.getTenantId());
                    }
                    else if (loginUser.getViewTenantId() != null)
                    {
                        TenantContext.setTenantId(loginUser.getViewTenantId());
                    }
                }
            }
            chain.doFilter(request, response);
        }
        finally
        {
            TenantContext.clear(); // set/clear 成对，finally 收口，防线程池串号
        }
    }
}
