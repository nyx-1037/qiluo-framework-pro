package com.qiluo.ai.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.qiluo.ai.domain.AiChatMessage;

/**
 * AI对话消息 数据层
 *
 * @author qiluo
 */
public interface AiChatMessageMapper
{
    /**
     * 查询会话的消息列表（按时间正序，最多 limit 条）
     *
     * @param sessionId 会话ID
     * @param limit 最大条数
     * @return 消息集合
     */
    public List<AiChatMessage> selectMessageListBySessionId(@Param("sessionId") Long sessionId, @Param("limit") int limit);

    /**
     * 新增消息
     *
     * @param message 消息信息
     * @return 结果
     */
    public int insertMessage(AiChatMessage message);

    /**
     * 批量删除会话下的消息
     *
     * @param sessionIds 会话ID数组
     * @return 结果
     */
    public int deleteMessageBySessionIds(Long[] sessionIds);

    /**
     * 删除早于指定时间截点的消息（数据清理用）
     *
     * @param cutoff 时间截点
     * @return 删除行数
     */
    public int deleteMessageBefore(java.util.Date cutoff);

    /**
     * 消息总数（数据大屏统计用）
     *
     * @return 结果
     */
    public int selectMessageCount();
}
