package com.qiluo.system.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.qiluo.common.core.domain.BaseEntity;

import java.util.Date;

/**
 * 服务模块对象 sys_service_module
 *
 * RAM 风格服务开通制的模块注册实体：角色（RBAC）决定权限上限，
 * 模块开通决定用户实际可用面，基础模块（is_base=1）全账号默认开通。
 *
 * @author qiluo
 */
public class SysServiceModule extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 模块ID */
    private Long moduleId;

    /** 模块键（唯一） */
    private String moduleKey;

    /** 模块名称 */
    private String moduleName;

    /** 模块描述 */
    private String description;

    /** 模块图标 */
    private String icon;

    /** 是否基础模块（1是：全账号默认开通且不可取消） */
    private String isBase;

    /** 是否允许用户自助开通/取消（1是 0否：仅管理员授权） */
    private String selfOpen;

    /** API前缀（分号分隔，模块级限流路由用） */
    private String apiPrefix;

    /** 模块状态（0启用 1停用） */
    private String status;

    /** 显示顺序 */
    private Integer sort;

    // ===== 展示/辅助瞬态字段（不落库） =====

    /** 绑定菜单ID集合（管理页编辑用） */
    private Long[] menuIds;

    /** 当前用户是否已开通（个人中心展示用） */
    private Boolean opened;

    /** 开通时间（个人中心展示用） */
    private Date openTime;

    /** 开通方式（个人中心展示用：1自助开通 2管理员授权） */
    private String openType;

    public Long getModuleId()
    {
        return moduleId;
    }

    public void setModuleId(Long moduleId)
    {
        this.moduleId = moduleId;
    }

    @NotBlank(message = "模块键不能为空")
    @Size(min = 2, max = 50, message = "模块键长度必须在2到50个字符之间")
    @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{1,49}$", message = "模块键必须以字母开头，仅含字母/数字/下划线")
    public String getModuleKey()
    {
        return moduleKey;
    }

    public void setModuleKey(String moduleKey)
    {
        this.moduleKey = moduleKey;
    }

    @NotBlank(message = "模块名称不能为空")
    @Size(min = 0, max = 50, message = "模块名称长度不能超过50个字符")
    public String getModuleName()
    {
        return moduleName;
    }

    public void setModuleName(String moduleName)
    {
        this.moduleName = moduleName;
    }

    public String getDescription()
    {
        return description;
    }

    public void setDescription(String description)
    {
        this.description = description;
    }

    public String getIcon()
    {
        return icon;
    }

    public void setIcon(String icon)
    {
        this.icon = icon;
    }

    public String getIsBase()
    {
        return isBase;
    }

    public void setIsBase(String isBase)
    {
        this.isBase = isBase;
    }

    public String getSelfOpen()
    {
        return selfOpen;
    }

    public void setSelfOpen(String selfOpen)
    {
        this.selfOpen = selfOpen;
    }

    public String getApiPrefix()
    {
        return apiPrefix;
    }

    public void setApiPrefix(String apiPrefix)
    {
        this.apiPrefix = apiPrefix;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public Integer getSort()
    {
        return sort;
    }

    public void setSort(Integer sort)
    {
        this.sort = sort;
    }

    public Long[] getMenuIds()
    {
        return menuIds;
    }

    public void setMenuIds(Long[] menuIds)
    {
        this.menuIds = menuIds;
    }

    public Boolean getOpened()
    {
        return opened;
    }

    public void setOpened(Boolean opened)
    {
        this.opened = opened;
    }

    public Date getOpenTime()
    {
        return openTime;
    }

    public void setOpenTime(Date openTime)
    {
        this.openTime = openTime;
    }

    public String getOpenType()
    {
        return openType;
    }

    public void setOpenType(String openType)
    {
        this.openType = openType;
    }
}
