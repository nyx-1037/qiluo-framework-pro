package com.qiluo.framework.web.service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import com.qiluo.common.constant.CacheConstants;
import com.qiluo.common.constant.Constants;
import com.qiluo.common.constant.UserConstants;
import com.qiluo.common.core.domain.entity.SysRole;
import com.qiluo.common.core.domain.entity.SysUser;
import com.qiluo.common.core.domain.model.LoginUser;
import com.qiluo.common.core.redis.RedisCache;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.service.ISysMenuService;
import com.qiluo.system.service.ISysRoleService;
import com.qiluo.system.service.ISysServiceModuleService;

/**
 * 用户权限处理
 *
 * 权限合成（服务模块开通制）：有效权限 = RBAC权限中未绑定模块的部分
 * ∪ 已开通模块覆盖的部分（归属模块任一开通即保留）；
 * admin 恒为全部权限。角色决定权限上限，模块开通决定实际可用面。
 *
 * @author qiluo
 */
@Component
public class SysPermissionService
{
    private static final Logger log = LoggerFactory.getLogger(SysPermissionService.class);

    @Autowired
    private ISysRoleService roleService;

    @Autowired
    private ISysMenuService menuService;

    @Autowired
    private ISysServiceModuleService moduleService;

    @Autowired
    private RedisCache redisCache;

    /**
     * 获取角色数据权限
     * 
     * @param user 用户信息
     * @return 角色权限信息
     */
    public Set<String> getRolePermission(SysUser user)
    {
        Set<String> roles = new HashSet<String>();
        // 管理员拥有所有权限
        if (user.isAdmin())
        {
            roles.add(Constants.SUPER_ADMIN);
        }
        else
        {
            roles.addAll(roleService.selectRolePermissionByUserId(user.getUserId()));
        }
        return roles;
    }

    /**
     * 获取菜单数据权限（叠加服务模块开通门控）
     * 
     * @param user 用户信息
     * @return 菜单权限信息
     */
    public Set<String> getMenuPermission(SysUser user)
    {
        Set<String> perms = new HashSet<String>();
        // 管理员拥有所有权限
        if (user.isAdmin())
        {
            perms.add(Constants.ALL_PERMISSION);
        }
        else
        {
            List<SysRole> roles = user.getRoles();
            if (!CollectionUtils.isEmpty(roles))
            {
                // 多角色设置permissions属性，以便数据权限匹配权限
                for (SysRole role : roles)
                {
                    if (StringUtils.equals(role.getStatus(), UserConstants.ROLE_NORMAL) && !role.isAdmin())
                    {
                        Set<String> rolePerms = menuService.selectMenuPermsByRoleId(role.getRoleId());
                        role.setPermissions(rolePerms);
                        perms.addAll(rolePerms);
                    }
                }
            }
            else
            {
                perms.addAll(menuService.selectMenuPermsByUserId(user.getUserId()));
            }
            // 服务模块门控：剔除归属模块全部未开通的权限（未绑定模块/基础模块的权限保留）
            applyModuleGate(perms, user.getUserId());
        }
        return perms;
    }

    /**
     * 服务模块开通门控：归属模块全部未开通的权限从集合中剔除；
     * 权限归属多个模块时任一模块开通即保留（与角色并集语义一致）。
     * 模块服务异常（如旧库未执行 Pro 增量升级段）时降级跳过门控回落纯 RBAC——
     * 角色仍是权限上限，不阻断登录链路。
     */
    private void applyModuleGate(Set<String> perms, Long userId)
    {
        if (perms.isEmpty())
        {
            return;
        }
        Map<String, Set<String>> permModuleMap;
        Set<String> openedKeys;
        try
        {
            permModuleMap = moduleService.selectPermModuleMap();
            if (permModuleMap.isEmpty())
            {
                return;
            }
            openedKeys = moduleService.selectOpenedKeys(userId, false);
        }
        catch (Exception e)
        {
            log.warn("服务模块权限门控降级跳过（模块服务异常）：{}", e.getMessage());
            return;
        }
        perms.removeIf(perm ->
        {
            Set<String> owningModules = permModuleMap.get(perm);
            if (owningModules == null || owningModules.isEmpty())
            {
                return false;
            }
            for (String moduleKey : owningModules)
            {
                if (openedKeys.contains(moduleKey))
                {
                    return false;
                }
            }
            return true;
        });
    }

    /**
     * 管理员变更用户服务模块授权后，即时刷新该用户全部在线会话的权限集合。
     * 自助开通/取消由当前请求的 LoginUser 直接写回缓存，不走此方法；
     * 写回保留剩余过期时间，不重置会话有效期。
     *
     * @param userId 用户ID
     * @return 刷新的在线会话数
     */
    public int refreshOnlineUserPermissions(Long userId)
    {
        if (userId == null)
        {
            return 0;
        }
        Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
        if (CollectionUtils.isEmpty(keys))
        {
            return 0;
        }
        int refreshed = 0;
        for (String key : keys)
        {
            LoginUser loginUser = redisCache.getCacheObject(key);
            if (loginUser == null || !userId.equals(loginUser.getUserId()))
            {
                continue;
            }
            loginUser.setPermissions(getMenuPermission(loginUser.getUser()));
            long ttl = redisCache.getExpire(key);
            if (ttl > 0)
            {
                redisCache.setCacheObject(key, loginUser, (int) ttl, TimeUnit.SECONDS);
                refreshed++;
            }
        }
        return refreshed;
    }
}
