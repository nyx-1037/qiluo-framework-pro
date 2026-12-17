package com.qiluo.system.domain;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.qiluo.common.annotation.Excel;
import com.qiluo.common.core.domain.BaseEntity;

/**
 * 岗位对象 sys_post（租户内平铺，02 契约 §3.3）
 *
 * tenantId 为服务端写入字段：客户端传值一律忽略（非超管以会话租户覆盖，超管编辑时锁定既有归属）。
 *
 * @author qiluo
 */
public class SysPost extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 岗位ID */
    private Long postId;

    /** 所属租户ID（服务端写入，客户端传值忽略） */
    private Long tenantId;

    /** 岗位编码（^[a-zA-Z][a-zA-Z0-9_]*$，同租户内唯一，应用层校验） */
    @Excel(name = "岗位编码")
    private String postCode;

    /** 岗位名称（同租户内唯一，应用层校验） */
    @Excel(name = "岗位名称")
    private String postName;

    /** 显示顺序 */
    private Integer orderNum;

    /** 岗位状态（0正常 1停用） */
    @Excel(name = "岗位状态", readConverterExp = "0=正常,1=停用")
    private String status;

    public Long getPostId()
    {
        return postId;
    }

    public void setPostId(Long postId)
    {
        this.postId = postId;
    }

    public Long getTenantId()
    {
        return tenantId;
    }

    public void setTenantId(Long tenantId)
    {
        this.tenantId = tenantId;
    }

    public String getPostCode()
    {
        return postCode;
    }

    public void setPostCode(String postCode)
    {
        this.postCode = postCode;
    }

    public String getPostName()
    {
        return postName;
    }

    public void setPostName(String postName)
    {
        this.postName = postName;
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

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
            .append("postId", getPostId())
            .append("tenantId", getTenantId())
            .append("postCode", getPostCode())
            .append("postName", getPostName())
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
