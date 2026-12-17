package com.qiluo.ai.service;

import java.util.List;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.qiluo.ai.domain.AiChatMessage;
import com.qiluo.ai.domain.AiChatSession;
import com.qiluo.ai.domain.AiModelConfig;

/**
 * AI对话 服务层（会话/消息管理 + 流式对话编排）
 *
 * @author qiluo
 */
public interface IAiChatService
{
    /**
     * 查询某用户的会话列表（按最近更新倒序）
     *
     * @param userId 用户ID
     * @return 会话集合
     */
    public List<AiChatSession> selectSessionListByUserId(Long userId);

    /**
     * 新建会话（modelId 为空时自动使用默认模型）
     *
     * @param session 会话信息（userId/title/modelId/createBy）
     * @return 会话信息
     */
    public AiChatSession createSession(AiChatSession session);

    /**
     * 重命名会话（校验归属）
     *
     * @param userId 用户ID
     * @param sessionId 会话ID
     * @param title 新标题
     * @param operName 操作人
     * @return 结果
     */
    public int renameSession(Long userId, Long sessionId, String title, String operName);

    /**
     * 批量删除会话及其消息（仅删除归属当前用户的会话）
     *
     * @param userId 用户ID
     * @param sessionIds 会话ID数组
     * @return 结果
     */
    public int deleteSessions(Long userId, Long[] sessionIds);

    /**
     * 查询会话消息历史（按时间正序，最多 limit 条）
     *
     * @param userId 用户ID
     * @param sessionId 会话ID
     * @param limit 最大条数
     * @return 消息集合
     */
    public List<AiChatMessage> selectMessages(Long userId, Long sessionId, int limit);

    /**
     * 查询已启用模型的安全选项列表（不含 api_key，供对话页下拉）
     *
     * @return 模型选项集合
     */
    public List<AiModelConfig> selectEnabledModelOptions();

    /**
     * 流式对话：发送用户消息并以 SSE 推送模型回复
     *
     * 事件协议（data 均为 JSON 字符串）：
     *   content  {"text": "..."}   正文增量
     *   thinking {"text": "..."}   思考过程增量
     *   done     {"messageId": .., "totalTokens": ..}   完成帧
     *   error    {"msg": "..."}    失败帧
     *
     * @param userId 用户ID
     * @param sessionId 会话ID
     * @param content 用户消息内容
     * @param thinkingDepth 思考深度（none/low/medium/high）
     * @return SseEmitter
     */
    public SseEmitter streamChat(Long userId, Long sessionId, String content, String thinkingDepth);

    /**
     * 会话总数（数据大屏统计用）
     *
     * @return 结果
     */
    public int countSessions();

    /**
     * 消息总数（数据大屏统计用）
     *
     * @return 结果
     */
    public int countMessages();
}
