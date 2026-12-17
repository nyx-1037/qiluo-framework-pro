package com.qiluo.system.domain;

import java.util.Date;

/**
 * 用户模块开通对象 sys_user_module
 *
 * open_type：1 自助开通（个人中心）/ 2 管理员授权（用户管理）。
 *
 * @author qiluo
 */
public class SysUserModule
{
    /** 用户ID */
    private Long userId;

    /** 模块ID */
    private Long moduleId;

    /** 开通方式（1自助开通 2管理员授权） */
    private String openType;

    /** 开通时间 */
    private Date openTime;

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public Long getModuleId()
    {
        return moduleId;
    }

    public void setModuleId(Long moduleId)
    {
        this.moduleId = moduleId;
    }

    public String getOpenType()
    {
        return openType;
    }

    public void setOpenType(String openType)
    {
        this.openType = openType;
    }

    public Date getOpenTime()
    {
        return openTime;
    }

    public void setOpenTime(Date openTime)
    {
        this.openTime = openTime;
    }
}
