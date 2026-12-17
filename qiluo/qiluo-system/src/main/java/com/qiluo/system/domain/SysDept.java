package com.qiluo.system.domain;

import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.qiluo.common.annotation.Excel;
import com.qiluo.common.core.domain.BaseEntity;

/**
 * 部门对象 sys_dept（租户内 parent_id 树，02 契约 §3.2）
 *
 * tenantId 为服务端写入字段：客户端传值一律忽略（非超管以会话租户覆盖，超管编辑时锁定既有归属）。
 *
 * @author qiluo
 */
public class SysDept extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 部门ID */
    private Long deptId;

    /** 所属租户ID（服务端写入，客户端传值忽略） */
    private Long tenantId;

    /** 父部门ID（0=一级部门；树选择器选取，禁选自身/子孙） */
    private Long parentId;

    /** 祖级列表（如 0,1,5；组树与防环用，服务端维护） */
    private String ancestors;

    /** 部门名称（同租户内唯一，应用层校验） */
    @Excel(name = "部门名称")
    private String deptName;

    /** 负责人用户ID（选择器选取，本租户候选） */
    private Long leaderUserId;

    /** 负责人昵称（出参：join sys_user 带出） */
    private String leaderName;

    /** 联系电话 */
    private String phone;

    /** 显示顺序 */
    private Integer orderNum;

    /** 部门状态（0正常 1停用） */
    @Excel(name = "部门状态", readConverterExp = "0=正常,1=停用")
    private String status;

    /** 子部门（出参：树接口返回） */
    private List<SysDept> children = new ArrayList<SysDept>();

    public Long getDeptId()
    {
        return deptId;
    }

    public void setDeptId(Long deptId)
    {
        this.deptId = deptId;
    }

    public Long getTenantId()
    {
        return tenantId;
    }

    public void setTenantId(Long tenantId)
    {
        this.tenantId = tenantId;
    }

    public Long getParentId()
    {
        return parentId;
    }

    public void setParentId(Long parentId)
    {
        this.parentId = parentId;
    }

    public String getAncestors()
    {
        return ancestors;
    }

    public void setAncestors(String ancestors)
    {
        this.ancestors = ancestors;
    }

    public String getDeptName()
    {
        return deptName;
    }

    public void setDeptName(String deptName)
    {
        this.deptName = deptName;
    }

    public Long getLeaderUserId()
    {
        return leaderUserId;
    }

    public void setLeaderUserId(Long leaderUserId)
    {
        this.leaderUserId = leaderUserId;
    }

    public String getLeaderName()
    {
        return leaderName;
    }

    public void setLeaderName(String leaderName)
    {
        this.leaderName = leaderName;
    }

    public String getPhone()
    {
        return phone;
    }

    public void setPhone(String phone)
    {
        this.phone = phone;
    }

    public Integer getOrderNum()
    {
        return orderNum;
    }

    public void setOrderNum(Integer orderNum)
    {
        this.orderNum = orderNum;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public List<SysDept> getChildren()
    {
        return children;
    }

    public void setChildren(List<SysDept> children)
    {
        this.children = children;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
            .append("deptId", getDeptId())
            .append("tenantId", getTenantId())
            .append("parentId", getParentId())
            .append("ancestors", getAncestors())
            .append("deptName", getDeptName())
            .append("leaderUserId", getLeaderUserId())
            .append("phone", getPhone())
            .append("orderNum", getOrderNum())
            .append("status", getStatus())
            .append("createBy", getCreateBy())
            .append("createTime", getCreateTime())
            .append("updateBy", getUpdateBy())
            .append("updateTime", getUpdateTime())
            .append("remark", getRemark())
            .toString();
    }
}
