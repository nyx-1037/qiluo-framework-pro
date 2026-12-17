package com.qiluo.common.core.domain.vo;

import java.io.Serializable;

/**
 * 泛化下拉选项 VO（02 契约 §3.6 OptionSelectVO：{value, label, extra}）
 *
 * extra 存编码/昵称等副显示（如"名称（编码）"），满足组织选择选择器化的红线（US-12 AC1）。
 *
 * @author qiluo
 */
public class OptionItem implements Serializable
{
    private static final long serialVersionUID = 1L;

    /** 选项值（主键ID） */
    private Long value;

    /** 选项显示名 */
    private String label;

    /** 副显示（编码/昵称等，可空） */
    private String extra;

    public OptionItem()
    {
    }

    public OptionItem(Long value, String label)
    {
        this.value = value;
        this.label = label;
    }

    public OptionItem(Long value, String label, String extra)
    {
        this.value = value;
        this.label = label;
        this.extra = extra;
    }

    public Long getValue()
    {
        return value;
    }

    public void setValue(Long value)
    {
        this.value = value;
    }

    public String getLabel()
    {
        return label;
    }

    public void setLabel(String label)
    {
        this.label = label;
    }

    public String getExtra()
    {
        return extra;
    }

    public void setExtra(String extra)
    {
        this.extra = extra;
    }
}
