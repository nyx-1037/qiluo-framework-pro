package com.qiluo.web.controller.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.github.pagehelper.PageInfo;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.core.domain.entity.SysUser;
import com.qiluo.common.core.domain.vo.OptionItem;
import com.qiluo.common.core.page.TableDataInfo;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.framework.web.service.SysPermissionService;
import com.qiluo.framework.web.service.TokenService;
import com.qiluo.system.domain.SysTenant;
import com.qiluo.system.service.ISysTenantService;
import com.qiluo.system.service.ISysUserService;

/**
 * 租户管理（超管专用管理面，02 契约 §5.1 T1-T11）
 *
 * 安全语义：
 * 1. 权限字符 system:tenant:* 仅授超管角色（§5.6 种子保证），@PreAuthorize 兜底；
 * 2. T10/T11 视角切换 userId==1 与权限字符双重判定（ADR-06）；
 * 3. assignAdmin 的会话权限刷新在本层执行（framework → system 依赖方向，服务层不可反向引用 SysPermissionService）。
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/system/tenant")
public class SysTenantController extends BaseController
{
    @Autowired
    private ISysTenantService tenantService;

    @Autowired
    private ISysUserService userService;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private SysPermissionService permissionService;

    /**
     * T1 查询租户列表（分页，含 userCount）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:list')")
    @GetMapping("/list")
    public TableDataInfo list(SysTenant tenant)
    {
        startPage();
        List<SysTenant> list = tenantService.selectTenantList(tenant);
        return getDataTable(list);
    }

    /**
     * T2 获取租户详情（含当前管理员 admins 回显）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:query')")
    @GetMapping(value = "/{tenantId}")
    public AjaxResult getInfo(@PathVariable("tenantId") Long tenantId)
    {
        SysTenant tenant = tenantService.selectTenantById(tenantId);
        if (StringUtils.isNull(tenant))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        AjaxResult ajax = AjaxResult.success(tenant);
        List<Map<String, Object>> admins = new ArrayList<Map<String, Object>>();
        for (Long userId : userService.selectCompanyAdminUserIds(tenantId))
        {
            SysUser user = userService.selectUserById(userId);
            if (user == null)
            {
                continue;
            }
            Map<String, Object> admin = new LinkedHashMap<String, Object>();
            admin.put("userId", user.getUserId());
            admin.put("userName", user.getUserName());
            admin.put("nickName", user.getNickName());
            admins.add(admin);
        }
        ajax.put("admins", admins);
        return ajax;
    }

    /**
     * T3 新增租户
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:add')")
    @Log(title = "租户管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysTenant tenant)
    {
        tenant.setCreateBy(getUsername());
        return toAjax(tenantService.insertTenant(tenant));
    }

    /**
     * T4 编辑租户
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:edit')")
    @Log(title = "租户管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SysTenant tenant)
    {
        tenant.setUpdateBy(getUsername());
        return toAjax(tenantService.updateTenant(tenant));
    }

    /**
     * T5 启停租户（停用成功后联动清该租户在线会话）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:changeStatus')")
    @Log(title = "租户管理", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysTenant tenant)
    {
        tenant.setUpdateBy(getUsername());
        return toAjax(tenantService.changeStatus(tenant));
    }

    /**
     * T6 删除租户（批量软删，逗号分隔；有用户禁删）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:remove')")
    @Log(title = "租户管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{tenantIds}")
    public AjaxResult remove(@PathVariable Long[] tenantIds)
    {
        return toAjax(tenantService.deleteTenantByIds(tenantIds));
    }

    /**
     * T7 租户下拉数据源（名称/编码模糊，≤100）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:query')")
    @GetMapping("/optionselect")
    public AjaxResult optionselect(@RequestParam(value = "keyword", required = false) String keyword)
    {
        List<SysTenant> tenants = tenantService.selectTenantOptions(keyword);
        List<OptionItem> options = new ArrayList<OptionItem>(tenants.size());
        for (SysTenant tenant : tenants)
        {
            options.add(new OptionItem(tenant.getTenantId(), tenant.getTenantName(), tenant.getTenantCode()));
        }
        return success(options);
    }

    /**
     * T8 管理员候选远程搜索（仅 status='0' 的该租户用户，分页）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:query')")
    @GetMapping("/adminCandidates/{tenantId}")
    public TableDataInfo adminCandidates(@PathVariable("tenantId") Long tenantId, SysUser user)
    {
        if (StringUtils.isNull(tenantService.selectTenantById(tenantId)))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        user.setTenantId(tenantId);
        user.setStatus("0");
        startPage();
        List<SysUser> list = userService.selectUserOptionList(user);
        long total = new PageInfo<SysUser>(list).getTotal();
        TableDataInfo rsp = getDataTable(toUserOptions(list));
        rsp.setTotal(total);
        return rsp;
    }

    /**
     * T9 分配/变更租户管理员（全量替换语义；旧/新管理员在线权限即时刷新）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:assignAdmin')")
    @Log(title = "租户管理", businessType = BusinessType.GRANT)
    @PutMapping("/assignAdmin")
    public AjaxResult assignAdmin(@RequestBody Map<String, Long> body)
    {
        Long tenantId = body.get("tenantId");
        Long userId = body.get("userId");
        if (tenantId == null || userId == null)
        {
            return error("租户ID和用户ID不能为空");
        }
        // 服务层在 system 模块不可反向引用 SysPermissionService（依赖方向 framework → system），
        // 旧/新管理员的在线会话权限刷新由本层统一执行，保证 US-04 AC2/AC3 即时生效
        List<Long> oldAdminIds = userService.selectCompanyAdminUserIds(tenantId);
        tenantService.assignAdmin(tenantId, userId);
        Set<Long> affected = new LinkedHashSet<Long>(oldAdminIds);
        affected.add(userId);
        for (Long uid : affected)
        {
            permissionService.refreshOnlineUserPermissions(uid);
        }
        return success();
    }

    /**
     * T10 超管进入租户视角（写会话 viewTenantId；租户停用/不存在 → 404）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:switch')")
    @Log(title = "租户视角", businessType = BusinessType.UPDATE)
    @PostMapping("/switch/{tenantId}")
    public AjaxResult switchTenant(@PathVariable("tenantId") Long tenantId)
    {
        if (!SecurityUtils.isAdmin(getUserId()))
        {
            return AjaxResult.error(403, "没有权限操作租户视角");
        }
        SysTenant tenant = tenantService.selectTenantById(tenantId);
        if (tenant == null || !"0".equals(tenant.getStatus()))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        tokenService.setTenantView(SecurityUtils.getLoginUser(), tenantId);
        return success();
    }

    /**
     * T11 退出租户视角（viewTenantId 清空，回到平台全量视角）
     */
    @PreAuthorize("@ss.hasPermi('system:tenant:switch')")
    @Log(title = "租户视角", businessType = BusinessType.UPDATE)
    @DeleteMapping("/switch")
    public AjaxResult exitSwitch()
    {
        if (!SecurityUtils.isAdmin(getUserId()))
        {
            return AjaxResult.error(403, "没有权限操作租户视角");
        }
        tokenService.clearTenantView(SecurityUtils.getLoginUser());
        return success();
    }

    /**
     * 候选行投影：{userId, userName, nickName, status}（02 §3.6 用户候选契约）
     */
    private List<Map<String, Object>> toUserOptions(List<SysUser> list)
    {
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>(list.size());
        for (SysUser user : list)
        {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("userId", user.getUserId());
            row.put("userName", user.getUserName());
            row.put("nickName", user.getNickName());
            row.put("status", user.getStatus());
            rows.add(row);
        }
        return rows;
    }
}
