package com.qiluo.web.controller.system;

import java.util.List;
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
import org.springframework.web.bind.annotation.RestController;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.core.page.TableDataInfo;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.system.domain.SysServiceModule;
import com.qiluo.system.service.ISysServiceModuleService;

/**
 * 服务模块管理（服务模块开通制：模块注册、菜单绑定、自助开通开关、模块级限流前缀）
 *
 * 权限合成语义：角色（RBAC）决定权限上限，服务模块开通决定实际可用面，
 * 基础模块（is_base=1）全账号默认开通且不可取消/删除。
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/system/module")
public class SysModuleController extends BaseController
{
    @Autowired
    private ISysServiceModuleService moduleService;

    /**
     * 查询服务模块列表
     */
    @PreAuthorize("@ss.hasPermi('system:module:list')")
    @GetMapping("/list")
    public TableDataInfo list(SysServiceModule module)
    {
        startPage();
        List<SysServiceModule> list = moduleService.selectModuleList(module);
        return getDataTable(list);
    }

    /**
     * 查询全部启用中的服务模块（下拉/选择用，无分页）
     */
    @PreAuthorize("@ss.hasPermi('system:module:query')")
    @GetMapping("/enabled")
    public AjaxResult enabled()
    {
        return success(moduleService.selectEnabledModules());
    }

    /**
     * 模块详情（含绑定菜单ID集合）
     */
    @PreAuthorize("@ss.hasPermi('system:module:query')")
    @GetMapping("/{moduleId}")
    public AjaxResult getInfo(@PathVariable Long moduleId)
    {
        return success(moduleService.selectModuleById(moduleId));
    }

    /**
     * 新增服务模块
     */
    @PreAuthorize("@ss.hasPermi('system:module:add')")
    @Log(title = "服务模块管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody SysServiceModule module)
    {
        module.setCreateBy(getUsername());
        return toAjax(moduleService.insertModule(module));
    }

    /**
     * 修改服务模块
     */
    @PreAuthorize("@ss.hasPermi('system:module:edit')")
    @Log(title = "服务模块管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody SysServiceModule module)
    {
        module.setUpdateBy(getUsername());
        return toAjax(moduleService.updateModule(module));
    }

    /**
     * 修改模块状态（启用/停用）
     */
    @PreAuthorize("@ss.hasPermi('system:module:edit')")
    @Log(title = "服务模块管理", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysServiceModule module)
    {
        module.setUpdateBy(getUsername());
        return toAjax(moduleService.changeStatus(module));
    }

    /**
     * 删除服务模块（级联清理菜单绑定与开通记录，基础模块拒绝删除）
     */
    @PreAuthorize("@ss.hasPermi('system:module:remove')")
    @Log(title = "服务模块管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{moduleIds}")
    public AjaxResult remove(@PathVariable Long[] moduleIds)
    {
        return toAjax(moduleService.deleteModuleByIds(moduleIds));
    }
}
