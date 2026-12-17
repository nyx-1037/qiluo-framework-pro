package com.qiluo.web.controller.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.ArrayUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.github.pagehelper.PageInfo;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.core.domain.entity.SysRole;
import com.qiluo.common.core.domain.entity.SysUser;
import com.qiluo.common.core.page.TableDataInfo;
import com.qiluo.common.core.tenant.TenantGuard;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.common.utils.poi.ExcelUtil;
import com.qiluo.system.domain.SysServiceModule;
import com.qiluo.system.service.ISysPostService;
import com.qiluo.system.service.ISysRoleService;
import com.qiluo.system.service.ISysServiceModuleService;
import com.qiluo.system.service.ISysUserService;
import com.qiluo.framework.web.service.SysPermissionService;

/**
 * 用户信息
 * 
 * @author qiluo
 */
@RestController
@RequestMapping("/system/user")
public class SysUserController extends BaseController
{
    @Autowired
    private ISysUserService userService;

    @Autowired
    private ISysRoleService roleService;

    @Autowired
    private ISysServiceModuleService moduleService;

    @Autowired
    private ISysPostService postService;

    @Autowired
    private SysPermissionService permissionService;

    /**
     * 获取用户列表
     */
    @PreAuthorize("@ss.hasPermi('system:user:list')")
    @GetMapping("/list")
    public TableDataInfo list(SysUser user)
    {
        // 防伪造（§5.7-1）：非超管的 tenantId 筛选参数一律忽略，以会话租户覆盖；超管筛选透传（U1）
        applyTenantScope(user);
        startPage();
        List<SysUser> list = userService.selectUserList(user);
        return getDataTable(list);
    }

    @Log(title = "用户管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('system:user:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, SysUser user)
    {
        List<SysUser> list = userService.selectUserList(user);
        ExcelUtil<SysUser> util = new ExcelUtil<SysUser>(SysUser.class);
        util.exportExcel(response, list, "用户数据");
    }

    @Log(title = "用户管理", businessType = BusinessType.IMPORT)
    @PreAuthorize("@ss.hasPermi('system:user:import')")
    @PostMapping("/importData")
    public AjaxResult importData(MultipartFile file, boolean updateSupport) throws Exception
    {
        ExcelUtil<SysUser> util = new ExcelUtil<SysUser>(SysUser.class);
        List<SysUser> userList = util.importExcel(file.getInputStream());
        String operName = getUsername();
        String message = userService.importUser(userList, updateSupport, operName);
        return success(message);
    }

    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response)
    {
        ExcelUtil<SysUser> util = new ExcelUtil<SysUser>(SysUser.class);
        util.importTemplateExcel(response, "用户数据");
    }

    /**
     * 根据用户编号获取详细信息
     */
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    @GetMapping(value = { "/", "/{userId}" })
    public AjaxResult getInfo(@PathVariable(value = "userId", required = false) Long userId)
    {
        AjaxResult ajax = AjaxResult.success();
        if (StringUtils.isNotNull(userId))
        {
            SysUser sysUser = userService.selectUserById(userId);
            if (StringUtils.isNull(sysUser))
            {
                // 不存在/跨租户统一 404，不泄露资源存在性（U2/ADR-08）
                throw new TenantNotFoundException("资源不存在");
            }
            // 单条资源归属守卫（§5.7-3）：租户开关关闭等兜底场景
            TenantGuard.assertOwned(sysUser.getTenantId());
            ajax.put(AjaxResult.DATA_TAG, sysUser);
            ajax.put("roleIds", sysUser.getRoles().stream().map(SysRole::getRoleId).collect(Collectors.toList()));
            ajax.put("postIds", postService.selectPostIdsByUserId(userId));
        }
        List<SysRole> roles = roleService.selectRoleAll();
        ajax.put("roles", SecurityUtils.isAdmin(userId) ? roles : roles.stream().filter(r -> !r.isAdmin()).collect(Collectors.toList()));
        return ajax;
    }

    /**
     * 新增用户
     */
    @PreAuthorize("@ss.hasPermi('system:user:add')")
    @Log(title = "用户管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody SysUser user)
    {
        if (!userService.checkUserNameUnique(user))
        {
            return error("新增用户'" + user.getUserName() + "'失败，登录账号已存在");
        }
        else if (StringUtils.isNotEmpty(user.getPhonenumber()) && !userService.checkPhoneUnique(user))
        {
            return error("新增用户'" + user.getUserName() + "'失败，手机号码已存在");
        }
        else if (StringUtils.isNotEmpty(user.getEmail()) && !userService.checkEmailUnique(user))
        {
            return error("新增用户'" + user.getUserName() + "'失败，邮箱账号已存在");
        }
        // 防伪造（§5.7-1）：非超管的 tenantId 请求值一律忽略，以会话租户覆盖（US-17 AC2）；超管可显式指定
        applyTenantScope(user);
        user.setCreateBy(getUsername());
        user.setPassword(SecurityUtils.encryptPassword(user.getPassword()));
        return toAjax(userService.insertUser(user));
    }

    /**
     * 修改用户
     */
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody SysUser user)
    {
        userService.checkUserAllowed(user);
        if (!userService.checkUserNameUnique(user))
        {
            return error("修改用户'" + user.getUserName() + "'失败，登录账号已存在");
        }
        else if (StringUtils.isNotEmpty(user.getPhonenumber()) && !userService.checkPhoneUnique(user))
        {
            return error("修改用户'" + user.getUserName() + "'失败，手机号码已存在");
        }
        else if (StringUtils.isNotEmpty(user.getEmail()) && !userService.checkEmailUnique(user))
        {
            return error("修改用户'" + user.getUserName() + "'失败，邮箱账号已存在");
        }
        user.setUpdateBy(getUsername());
        return toAjax(userService.updateUser(user));
    }

    /**
     * 删除用户
     */
    @PreAuthorize("@ss.hasPermi('system:user:remove')")
    @Log(title = "用户管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{userIds}")
    public AjaxResult remove(@PathVariable Long[] userIds)
    {
        if (ArrayUtils.contains(userIds, getUserId()))
        {
            return error("当前用户不能删除");
        }
        return toAjax(userService.deleteUserByIds(userIds));
    }

    /**
     * 重置密码
     */
    @PreAuthorize("@ss.hasPermi('system:user:resetPwd')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE)
    @PutMapping("/resetPwd")
    public AjaxResult resetPwd(@RequestBody SysUser user)
    {
        userService.checkUserAllowed(user);
        user.setPassword(SecurityUtils.encryptPassword(user.getPassword()));
        user.setUpdateBy(getUsername());
        return toAjax(userService.resetPwd(user));
    }

    /**
     * 状态修改
     */
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysUser user)
    {
        userService.checkUserAllowed(user);
        user.setUpdateBy(getUsername());
        return toAjax(userService.updateUserStatus(user));
    }

    /**
     * 根据用户编号获取授权角色
     */
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    @GetMapping("/authRole/{userId}")
    public AjaxResult authRole(@PathVariable("userId") Long userId)
    {
        AjaxResult ajax = AjaxResult.success();
        SysUser user = userService.selectUserById(userId);
        if (StringUtils.isNull(user))
        {
            // 不存在/跨租户统一 404，不泄露资源存在性（ADR-08）
            throw new TenantNotFoundException("资源不存在");
        }
        // 单条资源归属守卫（§5.7-3）：跨租户读用户对象（PII/角色分配 oracle）→ 404
        TenantGuard.assertOwned(user.getTenantId());
        List<SysRole> roles = roleService.selectRolesByUserId(userId);
        ajax.put("user", user);
        ajax.put("roles", SecurityUtils.isAdmin(userId) ? roles : roles.stream().filter(r -> !r.isAdmin()).collect(Collectors.toList()));
        return ajax;
    }

    /**
     * 用户授权角色
     */
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.GRANT)
    @PutMapping("/authRole")
    public AjaxResult insertAuthRole(Long userId, Long[] roleIds)
    {
        // 写侧目标租户守卫（G4/N-2）：与 GET 侧同构，先取目标用户，不存在/跨租户统一 404 且零写入（ADR-08）
        SysUser target = userService.selectUserById(userId);
        if (StringUtils.isNull(target))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        // 单条资源归属守卫（§5.7-3）：跨租户改写他租户用户角色授权 → 404
        TenantGuard.assertOwned(target.getTenantId());
        userService.insertUserAuth(userId, roleIds);
        return success();
    }

    /**
     * 根据用户编号获取服务模块授权（服务模块开通制）
     */
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    @GetMapping("/authModule/{userId}")
    public AjaxResult authModule(@PathVariable("userId") Long userId)
    {
        AjaxResult ajax = AjaxResult.success();
        SysUser user = userService.selectUserById(userId);
        if (StringUtils.isNull(user))
        {
            // 不存在/跨租户统一 404，不泄露资源存在性（ADR-08）
            throw new TenantNotFoundException("资源不存在");
        }
        // 单条资源归属守卫（§5.7-3）：跨租户读用户对象（PII/服务模块开通信息）→ 404
        TenantGuard.assertOwned(user.getTenantId());
        boolean isAdmin = SecurityUtils.isAdmin(userId);
        // 展示态列表：opened/openTime/openType 已填充，前端勾选后回传 moduleId 集合
        ajax.put("user", user);
        ajax.put("modules", moduleService.selectUserModuleList(userId, isAdmin));
        return ajax;
    }

    /**
     * 用户授权服务模块（全量同步；同步刷新目标用户在线会话权限，被回收模块的接口即时 403）
     */
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.GRANT)
    @PutMapping("/authModule")
    public AjaxResult insertAuthModule(Long userId, Long[] moduleIds)
    {
        // 写侧目标租户守卫（G4/N-2）：与 GET 侧同构，先取目标用户，不存在/跨租户统一 404 且零写入（ADR-08）
        SysUser target = userService.selectUserById(userId);
        if (StringUtils.isNull(target))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        // 单条资源归属守卫（§5.7-3）：跨租户改写他租户用户服务模块授权 → 404
        TenantGuard.assertOwned(target.getTenantId());
        userService.insertUserAuthModules(userId, moduleIds);
        // 目标用户可能在线：重算其模块门控权限并写回全部在线会话，避免回收后旧权限存活到下次刷新页面
        permissionService.refreshOnlineUserPermissions(userId);
        return success();
    }

    /**
     * U6 用户候选远程搜索（负责人/管理员候选；keyword 匹配账号或昵称，分页；
     * 行投影 {userId, userName, nickName, status}，02 §3.6 用户候选契约）
     */
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    @GetMapping("/optionselect")
    public TableDataInfo optionselect(SysUser user, @RequestParam(value = "keyword", required = false) String keyword)
    {
        if (StringUtils.isNotEmpty(keyword))
        {
            user.setUserName(keyword);
        }
        // 防伪造（§5.7-1）：非超管的 tenantId 参数一律忽略，以会话租户覆盖
        applyTenantScope(user);
        startPage();
        List<SysUser> list = userService.selectUserOptionList(user);
        long total = new PageInfo<SysUser>(list).getTotal();
        TableDataInfo rsp = getDataTable(toUserOptions(list));
        rsp.setTotal(total);
        return rsp;
    }

    /**
     * 防伪造（§5.7-1）：非超管的 tenantId 参数一律忽略，以会话租户覆盖
     */
    private void applyTenantScope(SysUser user)
    {
        if (!SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            user.setTenantId(SecurityUtils.getLoginUser().getTenantId());
        }
    }

    /**
     * 候选行投影：{userId, userName, nickName, status}
     */
    private List<Map<String, Object>> toUserOptions(List<SysUser> list)
    {
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>(list.size());
        for (SysUser u : list)
        {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("userId", u.getUserId());
            row.put("userName", u.getUserName());
            row.put("nickName", u.getNickName());
            row.put("status", u.getStatus());
            rows.add(row);
        }
        return rows;
    }
}
