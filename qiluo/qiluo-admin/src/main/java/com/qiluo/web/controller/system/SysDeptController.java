package com.qiluo.web.controller.system;

import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.ArrayUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.core.domain.vo.OptionItem;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.domain.SysDept;
import com.qiluo.system.service.ISysDeptService;

/**
 * 部门管理（树，02 契约 §5.2 D1-D9）
 *
 * 安全语义（§5.7 防伪造总则）：非超管的 query/body tenantId 一律忽略并以会话租户覆盖；
 * 单条资源归属守卫在 Service 层（TenantGuard），跨租户 → 404。
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/system/dept")
public class SysDeptController extends BaseController
{
    @Autowired
    private ISysDeptService deptService;

    /**
     * D1 查询部门列表（树平铺，不分页，对齐菜单页模式）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:list')")
    @GetMapping("/list")
    public AjaxResult list(SysDept dept)
    {
        applyTenantScope(dept);
        List<SysDept> depts = deptService.selectDeptList(dept);
        return success(depts);
    }

    /**
     * D2 获取部门详情（跨租户 → 404，ADR-08）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:query')")
    @GetMapping(value = "/{deptId}")
    public AjaxResult getInfo(@PathVariable("deptId") Long deptId)
    {
        SysDept dept = deptService.selectDeptById(deptId);
        if (StringUtils.isNull(dept))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        return success(dept);
    }

    /**
     * D3 编辑排除部门树（排除自身及子孙，防环）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:query')")
    @GetMapping("/list/exclude/{deptId}")
    public AjaxResult excludeChild(@PathVariable("deptId") Long deptId)
    {
        SysDept dept = deptService.selectDeptById(deptId);
        if (StringUtils.isNull(dept))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        // 限定被编辑部门所在租户（非超管由隔离拦截器二次收敛，超管避免混入他租户节点）
        SysDept query = new SysDept();
        query.setTenantId(dept.getTenantId());
        List<SysDept> depts = deptService.selectDeptList(query);
        depts.removeIf(d -> d.getDeptId().intValue() == deptId.intValue()
                || ArrayUtils.contains(StringUtils.split(d.getAncestors(), ","), deptId + ""));
        return success(depts);
    }

    /**
     * D4 新增部门
     */
    @PreAuthorize("@ss.hasPermi('system:dept:add')")
    @Log(title = "部门管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysDept dept)
    {
        applyTenantScope(dept);
        dept.setCreateBy(getUsername());
        return toAjax(deptService.insertDept(dept));
    }

    /**
     * D5 编辑部门（服务端锁定归属租户；上级禁选自身/子孙）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:edit')")
    @Log(title = "部门管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SysDept dept)
    {
        applyTenantScope(dept);
        dept.setUpdateBy(getUsername());
        return toAjax(deptService.updateDept(dept));
    }

    /**
     * D6 部门状态修改
     */
    @PreAuthorize("@ss.hasPermi('system:dept:changeStatus')")
    @Log(title = "部门管理", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysDept dept)
    {
        dept.setUpdateBy(getUsername());
        return toAjax(deptService.changeDeptStatus(dept));
    }

    /**
     * D7 删除部门（有子部门/有用户禁删）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:remove')")
    @Log(title = "部门管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{deptId}")
    public AjaxResult remove(@PathVariable Long deptId)
    {
        return toAjax(deptService.deleteDeptById(deptId));
    }

    /**
     * D8 部门树选择数据源（用户表单部门树；status 传 '0' 过滤停用）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:query')")
    @GetMapping("/treeselect")
    public AjaxResult treeselect(SysDept dept)
    {
        applyTenantScope(dept);
        return success(deptService.buildDeptTreeSelect(deptService.selectDeptList(dept)));
    }

    /**
     * D9 部门平铺简表（其它表单用；extra=负责人昵称）
     */
    @PreAuthorize("@ss.hasPermi('system:dept:query')")
    @GetMapping("/optionselect")
    public AjaxResult optionselect(SysDept dept)
    {
        applyTenantScope(dept);
        List<SysDept> depts = deptService.selectDeptList(dept);
        List<OptionItem> options = new ArrayList<OptionItem>(depts.size());
        for (SysDept d : depts)
        {
            options.add(new OptionItem(d.getDeptId(), d.getDeptName(), d.getLeaderName()));
        }
        return success(options);
    }

    /**
     * 防伪造（§5.7-1）：非超管的 tenantId 参数一律忽略，以会话租户覆盖
     */
    private void applyTenantScope(SysDept dept)
    {
        if (!SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            dept.setTenantId(SecurityUtils.getLoginUser().getTenantId());
        }
    }
}
