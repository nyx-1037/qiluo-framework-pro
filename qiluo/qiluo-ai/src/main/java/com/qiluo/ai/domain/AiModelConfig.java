package com.qiluo.ai.domain;

import jakarta.validation.constraints.NotBlank;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.qiluo.common.core.domain.BaseEntity;

/**
 * AI模型配置对象 ai_model_config
 *
 * @author qiluo
 */
public class AiModelConfig extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 模型配置ID */
    private Long modelId;

    /** 配置键（唯一，模型注册/缓存标识） */
    private String configKey;

    /** 显示名称 */
    private String modelName;

    /** 供应商类型（openai=OpenAI兼容协议） */
    private String provider;

    /** API基础地址（OpenAI兼容端点） */
    private String baseUrl;

    /** API密钥 */
    private String apiKey;

    /** 模型标识（如 deepseek-chat / qwen-plus） */
    private String model;

    /** 系统提示词（可空） */
    private String systemPrompt;

    /** 温度（0-2） */
    private Double temperature;

    /** 单次回复最大输出token数 */
    private Integer maxTokens;

    /** 携带历史消息条数（上下文窗口） */
    private Integer maxMessages;

    /** 请求超时时间（秒） */
    private Integer timeoutSeconds;

    /** 是否支持深度思考（0否 1是） */
    private String supportsThinking;

    /** 是否默认模型（0否 1是） */
    private String isDefault;

    /** 状态（0正常 1停用） */
    private String status;

    public Long getModelId()
    {
        return modelId;
    }

    public void setModelId(Long modelId)
    {
        this.modelId = modelId;
    }

    @NotBlank(message = "配置键不能为空")
    public String getConfigKey()
    {
        return configKey;
    }

    public void setConfigKey(String configKey)
    {
        this.configKey = configKey;
    }

    public String getModelName()
    {
        return modelName;
    }

    public void setModelName(String modelName)
    {
        this.modelName = modelName;
    }

    public String getProvider()
    {
        return provider;
    }

    public void setProvider(String provider)
    {
        this.provider = provider;
    }

    @NotBlank(message = "API基础地址不能为空")
    public String getBaseUrl()
    {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl)
    {
        this.baseUrl = baseUrl;
    }

    public String getApiKey()
    {
        return apiKey;
    }

    public void setApiKey(String apiKey)
    {
        this.apiKey = apiKey;
    }

    @NotBlank(message = "模型标识不能为空")
    public String getModel()
    {
        return model;
    }

    public void setModel(String model)
    {
        this.model = model;
    }

    public String getSystemPrompt()
    {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt)
    {
        this.systemPrompt = systemPrompt;
    }

    public Double getTemperature()
    {
        return temperature;
    }

    public void setTemperature(Double temperature)
    {
        this.temperature = temperature;
    }

    public Integer getMaxTokens()
    {
        return maxTokens;
    }

    public void setMaxTokens(Integer maxTokens)
    {
        this.maxTokens = maxTokens;
    }

    public Integer getMaxMessages()
    {
        return maxMessages;
    }

    public void setMaxMessages(Integer maxMessages)
    {
        this.maxMessages = maxMessages;
    }

    public Integer getTimeoutSeconds()
    {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(Integer timeoutSeconds)
    {
        this.timeoutSeconds = timeoutSeconds;
    }

    public String getSupportsThinking()
    {
        return supportsThinking;
    }

    public void setSupportsThinking(String supportsThinking)
    {
        this.supportsThinking = supportsThinking;
    }

    public String getIsDefault()
    {
        return isDefault;
    }

    public void setIsDefault(String isDefault)
    {
        this.isDefault = isDefault;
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
    public String toString()
    {
        return new ToStringBuilder(this, ToStringStyle.MULTI_LINE_STYLE)
            .append("modelId", getModelId())
            .append("configKey", getConfigKey())
            .append("modelName", getModelName())
            .append("provider", getProvider())
            .append("baseUrl", getBaseUrl())
            .append("model", getModel())
            .append("temperature", getTemperature())
            .append("maxTokens", getMaxTokens())
            .append("maxMessages", getMaxMessages())
            .append("timeoutSeconds", getTimeoutSeconds())
            .append("supportsThinking", getSupportsThinking())
            .append("isDefault", getIsDefault())
            .append("status", getStatus())
            .append("createBy", getCreateBy())
            .append("createTime", getCreateTime())
            .append("updateBy", getUpdateBy())
            .append("updateTime", getUpdateTime())
            .append("remark", getRemark())
            .toString();
    }
}
