package com.qiluo.ai.mapper;

import java.util.List;
import com.qiluo.ai.domain.AiChatSession;

/**
 * AI对话会话 数据层
 *
 * @author qiluo
 */
public interface AiChatSessionMapper
{
    /**
     * 查询某用户的会话列表（按最近更新倒序）
     *
     * @param userId 用户ID
     * @return 会话集合
     */
    public List<AiChatSession> selectSessionListByUserId(Long userId);

    /**
     * 根据ID查询会话
     *
     * @param sessionId 会话ID
     * @return 会话信息
     */
    public AiChatSession selectSessionBySessionId(Long sessionId);

    /**
     * 新增会话
     *
     * @param session 会话信息
     * @return 结果
     */
    public int insertSession(AiChatSession session);

    /**
     * 修改会话（标题/模型）
     *
     * @param session 会话信息
     * @return 结果
     */
    public int updateSession(AiChatSession session);

    /**
     * 批量删除会话
     *
     * @param sessionIds 需要删除的会话ID
     * @return 结果
     */
    public int deleteSessionBySessionIds(Long[] sessionIds);

    /**
     * 会话总数（数据大屏统计用）
     *
     * @return 结果
     */
    public int selectSessionCount();
}
