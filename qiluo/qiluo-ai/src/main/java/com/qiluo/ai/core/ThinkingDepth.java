package com.qiluo.ai.core;

/**
 * 思考深度（推理强度）
 *
 * none 关闭思考；low/medium/high 开启思考并映射为 OpenAI 兼容的 reasoning_effort 参数，
 * 同时开启 returnThinking 以便接收模型的思考过程内容（如 DeepSeek 的 reasoning_content）。
 *
 * @author qiluo
 */
public enum ThinkingDepth
{
    /** 关闭思考 */
    NONE("none", "关闭"),

    /** 低强度思考 */
    LOW("low", "低"),

    /** 中强度思考 */
    MEDIUM("medium", "中"),

    /** 高强度思考 */
    HIGH("high", "高");

    /** 参数编码（请求/存储用） */
    private final String code;

    /** 显示名（前端下拉用） */
    private final String label;

    ThinkingDepth(String code, String label)
    {
        this.code = code;
        this.label = label;
    }

    public String getCode()
    {
        return code;
    }

    public String getLabel()
    {
        return label;
    }

    /**
     * 按编码解析，未知或空值一律回落到关闭
     */
    public static ThinkingDepth fromCode(String code)
    {
        if (code != null)
        {
            for (ThinkingDepth depth : values())
            {
                if (depth.code.equals(code))
                {
                    return depth;
                }
            }
        }
        return NONE;
    }
}
