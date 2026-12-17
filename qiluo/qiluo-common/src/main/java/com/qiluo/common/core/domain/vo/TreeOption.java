package com.qiluo.common.core.domain.vo;

import java.io.Serializable;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 泛化树选择 VO（02 契约 §3.6 TreeSelectVO 泛化形态，脱离 SysMenu 绑定）
 *
 * 既有 TreeSelect.java（SysMenu 专用）保持不动；部门树等新选择器统一使用本 VO。
 * 出参形如 {id, label, status, children?}（children 为空时不出参）。
 *
 * @author qiluo
 */
public class TreeOption implements Serializable
{
    private static final long serialVersionUID = 1L;

    /** 节点ID */
    private Long id;

    /** 节点显示名 */
    private String label;

    /** 节点状态（0正常 1停用，前端可拼接"（已停用）"副显示） */
    private String status;

    /** 子节点（空时不出参） */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<TreeOption> children;

    public TreeOption()
    {
    }

    public TreeOption(Long id, String label, String status)
    {
        this.id = id;
        this.label = label;
        this.status = status;
    }

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getLabel()
    {
        return label;
    }

    public void setLabel(String label)
    {
        this.label = label;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public List<TreeOption> getChildren()
    {
        return children;
    }

    public void setChildren(List<TreeOption> children)
    {
        this.children = children;
    }
}
