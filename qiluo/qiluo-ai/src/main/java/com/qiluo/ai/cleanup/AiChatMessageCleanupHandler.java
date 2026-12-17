package com.qiluo.ai.cleanup;

import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.qiluo.ai.mapper.AiChatMessageMapper;
import com.qiluo.common.core.cleanup.CleanupHandler;

/**
 * AI 对话消息清理处理器（ai_chat_message，按 create_time）
 *
 * 演示业务模块的零侵入接入：实现 CleanupHandler + @Component 即完成注册，
 * 自动出现在【系统监控-数据清理】页面，qiluo-ai 无需依赖 qiluo-system。
 *
 * @author qiluo
 */
@Component
public class AiChatMessageCleanupHandler implements CleanupHandler
{
    @Autowired
    private AiChatMessageMapper messageMapper;

    @Override
    public String getKey()
    {
        return "aiChatMessage";
    }

    @Override
    public String getTableName()
    {
        return "ai_chat_message";
    }

    @Override
    public String getDescription()
    {
        return "AI 对话消息（含思考过程，会话删除时已级联清理，此处兜底超期消息）";
    }

    @Override
    public int getDefaultRetainDays()
    {
        return 180;
    }

    @Override
    public int cleanup(Date cutoff)
    {
        return messageMapper.deleteMessageBefore(cutoff);
    }
}
