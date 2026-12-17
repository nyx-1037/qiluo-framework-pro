package com.qiluo.system.domain;

/**
 * 服务模块和菜单关联对象 sys_module_menu
 *
 * 模块权限 = 绑定菜单及其全部子孙菜单的 perms 并集。
 *
 * @author qiluo
 */
public class SysModuleMenu
{
    /** 模块ID */
    private Long moduleId;

    /** 菜单ID */
    private Long menuId;

    public Long getModuleId()
    {
        return moduleId;
    }

    public void setModuleId(Long moduleId)
    {
        this.moduleId = moduleId;
    }

    public Long getMenuId()
    {
        return menuId;
    }

    public void setMenuId(Long menuId)
    {
        this.menuId = menuId;
    }
}
