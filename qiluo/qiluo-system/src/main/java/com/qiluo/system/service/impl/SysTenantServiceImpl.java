package com.qiluo.system.service.impl;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.qiluo.common.constant.CacheConstants;
import com.qiluo.common.constant.Constants;
import com.qiluo.common.core.domain.entity.SysRole;
import com.qiluo.common.core.domain.entity.SysUser;
import com.qiluo.common.core.domain.model.LoginUser;
import com.qiluo.common.core.redis.RedisCache;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.domain.SysTenant;
import com.qiluo.system.domain.SysUserRole;
import com.qiluo.system.mapper.SysRoleMapper;
import com.qiluo.system.mapper.SysTenantMapper;
import com.qiluo.system.mapper.SysUserMapper;
import com.qiluo.system.mapper.SysUserRoleMapper;
import com.qiluo.system.service.ISysTenantService;

/**
 * 租户管理 业务层处理（02 契约 §5.1 T1-T9 服务面；T10/T11 视角切换在 Controller 层经 TokenService 完成）
 *
 * 安全语义：
 * 1. 租户管理为超管专用面（@PreAuthorize 权限字符仅授超管，§5.7-2）；
 * 2. 删除/停用守卫按 T5/T6 文案执行；tenantId==1 为平台默认租户（禁停用/禁删除）；
 * 3. 计数守卫（countTenantUsers）驱动表为非隔离表 sys_tenant，计数与请求上下文无关，防视角模式绕过；
 * 4. 停用后联动 {@link #evictTenantSessions(Long)} 清在线会话（ADR-10）。
 *
 * @author qiluo
 */
@Service
public class SysTenantServiceImpl implements ISysTenantService
{
    /** 租户编码格式：字母开头，仅含字母、数字、下划线 */
    private static final String TENANT_CODE_PATTERN = "^[a-zA-Z][a-zA-Z0-9_]*$";

    /** 手机号格式（填则校验） */
    private static final String PHONE_PATTERN = "^1[3-9]\\d{9}$";

    @Autowired
    private SysTenantMapper tenantMapper;

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private SysRoleMapper roleMapper;

    @Autowired
    private SysUserRoleMapper userRoleMapper;

    @Autowired
    private RedisCache redisCache;

    /**
     * 查询租户列表（N-6 修正：SQL 不再内联 sys_user 标量子查询，避免租户视角下拦截器
     * fail-closed；userCount 由本层经 selectUserCountGroup 分组聚合填充——全量视角返回
     * 全租户计数，租户视角下拦截器自动收敛为本租户，未命中的租户置 0）
     */
    @Override
    public List<SysTenant> selectTenantList(SysTenant tenant)
    {
        List<SysTenant> tenants = tenantMapper.selectTenantList(tenant);
        if (StringUtils.isEmpty(tenants))
        {
            return tenants;
        }
        // 按租户聚合用户计数（del_flag='0' 口径，含停用用户——与删除守卫 countTenantUsers 口径一致）
        Map<Long, Integer> countMap = new HashMap<>();
        for (Map<String, Object> row : tenantMapper.selectUserCountGroup())
        {
            Object rowTenantId = row.get("tenant_id");
            Object rowCnt = row.get("cnt");
            if (rowTenantId != null && rowCnt != null)
            {
                countMap.put(Long.parseLong(String.valueOf(rowTenantId)), Integer.parseInt(String.valueOf(rowCnt)));
            }
        }
        for (SysTenant t : tenants)
        {
            Integer cnt = countMap.get(t.getTenantId());
            t.setUserCount(cnt == null ? 0 : cnt);
        }
        return tenants;
    }

    /**
     * 按ID查询租户
     */
    @Override
    public SysTenant selectTenantById(Long tenantId)
    {
        return tenantMapper.selectTenantById(tenantId);
    }

    /**
     * 新增租户
     */
    @Override
    public int insertTenant(SysTenant tenant)
    {
        validateTenant(tenant);
        SysTenant info = tenantMapper.checkTenantCodeUnique(tenant.getTenantCode());
        if (StringUtils.isNotNull(info))
        {
            throw new ServiceException("租户编码已存在");
        }
        if (StringUtils.isEmpty(tenant.getStatus()))
        {
            tenant.setStatus("0");
        }
        return tenantMapper.insertTenant(tenant);
    }

    /**
     * 编辑租户
     */
    @Override
    public int updateTenant(SysTenant tenant)
    {
        if (tenant.getTenantId() == null)
        {
            throw new ServiceException("租户ID不能为空");
        }
        validateTenant(tenant);
        SysTenant existing = tenantMapper.selectTenantById(tenant.getTenantId());
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        SysTenant info = tenantMapper.checkTenantCodeUnique(tenant.getTenantCode());
        if (StringUtils.isNotNull(info) && info.getTenantId().longValue() != tenant.getTenantId().longValue())
        {
            throw new ServiceException("租户编码已存在");
        }
        return tenantMapper.updateTenant(tenant);
    }

    /**
     * 批量软删（删除守卫：默认租户禁删；有用户禁删，含停用用户，del_flag='0' 口径）
     */
    @Override
    public int deleteTenantByIds(Long[] tenantIds)
    {
        for (Long tenantId : tenantIds)
        {
            if (Constants.DEFAULT_TENANT_ID.equals(tenantId))
            {
                throw new ServiceException("平台默认租户不允许删除");
            }
            int userCount = tenantMapper.countTenantUsers(tenantId);
            if (userCount > 0)
            {
                throw new ServiceException("该租户下存在 " + userCount + " 个用户，请先处理后再删除");
            }
        }
        return tenantMapper.deleteTenantByIds(tenantIds);
    }

    /**
     * 启停租户（默认租户禁停用；停用成功后清该租户全部在线会话——ADR-10）
     */
    @Override
    public int changeStatus(SysTenant tenant)
    {
        if (tenant.getTenantId() == null)
        {
            throw new ServiceException("租户ID不能为空");
        }
        String status = tenant.getStatus();
        if (!"0".equals(status) && !"1".equals(status))
        {
            throw new ServiceException("状态值不合法");
        }
        SysTenant existing = tenantMapper.selectTenantById(tenant.getTenantId());
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        if ("1".equals(status) && Constants.DEFAULT_TENANT_ID.equals(tenant.getTenantId()))
        {
            throw new ServiceException("平台默认租户不允许停用");
        }
        int rows = tenantMapper.updateTenantStatus(tenant);
        if (rows > 0 && "1".equals(status))
        {
            evictTenantSessions(tenant.getTenantId());
        }
        return rows;
    }

    /**
     * 租户下拉数据源
     */
    @Override
    public List<SysTenant> selectTenantOptions(String keyword)
    {
        return tenantMapper.selectTenantOptions(keyword);
    }

    /**
     * 分配/变更租户管理员（全量替换语义：撤销同租户其他用户身上的 company_admin 绑定后授予新管理员）
     *
     * 注意：模块依赖方向为 framework → system，本层不可反向引用 SysPermissionService；
     * 在线会话权限刷新（refreshOnlineUserPermissions）由 Controller 层（qiluo-admin）对本方法
     * 前后查询出的旧/新管理员统一执行，保证 US-04 AC2/AC3 即时生效。
     */
    @Override
    @Transactional
    public void assignAdmin(Long tenantId, Long userId)
    {
        SysTenant tenant = tenantMapper.selectTenantById(tenantId);
        if (tenant == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        SysUser user = userMapper.selectUserById(userId);
        // 被选用户停用/删除/不属于该租户 → 统一按状态变更拒绝（T9 错误文案）
        if (user == null || !"0".equals(user.getStatus()) || !"0".equals(user.getDelFlag())
                || !tenantId.equals(user.getTenantId()))
        {
            throw new ServiceException("用户状态已变更");
        }
        SysRole role = roleMapper.checkRoleKeyUnique(Constants.COMPANY_ADMIN_ROLE_KEY);
        if (role == null)
        {
            throw new ServiceException("公司管理员角色不存在，请检查初始化数据");
        }
        // 全量替换：撤销该租户现有 company_admin 绑定（含目标用户旧绑定），再授予目标用户
        List<Long> oldAdminIds = tenantMapper.selectCompanyAdminUserIds(tenantId, Constants.COMPANY_ADMIN_ROLE_KEY);
        if (StringUtils.isNotEmpty(oldAdminIds))
        {
            userRoleMapper.deleteUserRoleInfos(role.getRoleId(), oldAdminIds.toArray(new Long[0]));
        }
        SysUserRole userRole = new SysUserRole();
        userRole.setUserId(userId);
        userRole.setRoleId(role.getRoleId());
        userRoleMapper.batchUserRole(Collections.singletonList(userRole));
    }

    /**
     * 清除某租户全部在线会话（扫 login_tokens:* 删除，在线用户下一请求 401——US-23 AC1）。
     * 清除范围含两类会话：归属该租户的租户用户会话（tenantId 匹配）+ 正驻留该租户视角的超管会话
     * （viewTenantId 匹配，22 报告 M2：停用后不得继续在该租户视角读写）。
     */
    @Override
    public int evictTenantSessions(Long tenantId)
    {
        if (tenantId == null)
        {
            return 0;
        }
        Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
        if (keys == null || keys.isEmpty())
        {
            return 0;
        }
        int evicted = 0;
        for (String key : keys)
        {
            LoginUser loginUser = redisCache.getCacheObject(key);
            if (loginUser == null)
            {
                continue;
            }
            boolean tenantUser = tenantId.equals(loginUser.getTenantId());
            boolean superAdminInView = tenantId.equals(loginUser.getViewTenantId());
            if (!tenantUser && !superAdminInView)
            {
                continue;
            }
            redisCache.deleteObject(key);
            evicted++;
        }
        return evicted;
    }

    /**
     * 新增/编辑共用的基础字段校验（§3.1 字段表：编码/名称/电话，填则校验）
     */
    private void validateTenant(SysTenant tenant)
    {
        if (StringUtils.isEmpty(tenant.getTenantCode()))
        {
            throw new ServiceException("租户编码不能为空");
        }
        if (!tenant.getTenantCode().matches(TENANT_CODE_PATTERN))
        {
            throw new ServiceException("租户编码格式不正确，需字母开头且仅含字母、数字、下划线");
        }
        if (tenant.getTenantCode().length() > 64)
        {
            throw new ServiceException("租户编码长度不能超过64个字符");
        }
        if (StringUtils.isEmpty(tenant.getTenantName()))
        {
            throw new ServiceException("租户名称不能为空");
        }
        if (tenant.getTenantName().length() > 50)
        {
            throw new ServiceException("租户名称长度不能超过50个字符");
        }
        if (StringUtils.isNotEmpty(tenant.getContactPhone()) && !tenant.getContactPhone().matches(PHONE_PATTERN))
        {
            throw new ServiceException("联系电话格式不正确");
        }
    }
}
