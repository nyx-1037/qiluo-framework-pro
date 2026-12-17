package com.qiluo.ai.domain;

import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * AI对话消息对象 ai_chat_message
 *
 * @author qiluo
 */
public class AiChatMessage
{
    /** 消息ID */
    private Long messageId;

    /** 会话ID（关联ai_chat_session） */
    private Long sessionId;

    /** 角色（user/assistant） */
    private String role;

    /** 消息内容 */
    private String content;

    /** 思考/推理过程内容（可空） */
    private String thinking;

    /** 生成时的思考深度（none/low/medium/high） */
    private String thinkingDepth;

    /** 实际使用模型标识（快照） */
    private String modelName;

    /** 本次回复token用量 */
    private Integer totalTokens;

    /** 创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    public Long getMessageId()
    {
        return messageId;
    }

    public void setMessageId(Long messageId)
    {
        this.messageId = messageId;
    }

    public Long getSessionId()
    {
        return sessionId;
    }

    public void setSessionId(Long sessionId)
    {
        this.sessionId = sessionId;
    }

    public String getRole()
    {
        return role;
    }

    public void setRole(String role)
    {
        this.role = role;
    }

    public String getContent()
    {
        return content;
    }

    public void setContent(String content)
    {
        this.content = content;
    }

    public String getThinking()
    {
        return thinking;
    }

    public void setThinking(String thinking)
    {
        this.thinking = thinking;
    }

    public String getThinkingDepth()
    {
        return thinkingDepth;
    }

    public void setThinkingDepth(String thinkingDepth)
    {
        this.thinkingDepth = thinkingDepth;
    }

    public String getModelName()
    {
        return modelName;
    }

    public void setModelName(String modelName)
    {
        this.modelName = modelName;
    }

    public Integer getTotalTokens()
    {
        return totalTokens;
    }

    public void setTotalTokens(Integer totalTokens)
    {
        this.totalTokens = totalTokens;
    }

    public Date getCreateTime()
    {
        return createTime;
    }

    public void setCreateTime(Date createTime)
    {
        this.createTime = createTime;
    }
}
