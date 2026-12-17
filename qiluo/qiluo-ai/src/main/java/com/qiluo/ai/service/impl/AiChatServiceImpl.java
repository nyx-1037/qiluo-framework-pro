package com.qiluo.ai.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.alibaba.fastjson2.JSON;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import com.qiluo.ai.constant.AiConstants;
import com.qiluo.ai.core.AiModelRegistry;
import com.qiluo.ai.core.ThinkingDepth;
import com.qiluo.ai.domain.AiChatMessage;
import com.qiluo.ai.domain.AiChatSession;
import com.qiluo.ai.domain.AiModelConfig;
import com.qiluo.ai.mapper.AiChatMessageMapper;
import com.qiluo.ai.mapper.AiChatSessionMapper;
import com.qiluo.ai.service.IAiChatService;
import com.qiluo.ai.service.IAiModelConfigService;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.common.utils.StringUtils;

/**
 * AI对话 业务层处理
 *
 * 流式对话管道：归属与模型校验 -> 同会话并发守卫 -> 保存用户消息 ->
 * 按配置窗口组装上下文（系统提示词 + 历史） -> LangChain4j 流式调用 -> SSE 增量推送 -> 回复落库。
 *
 * @author qiluo
 */
@Service
public class AiChatServiceImpl implements IAiChatService
{
    /** 历史消息窗口默认条数（配置缺失或非法时兜底） */
    private static final int DEFAULT_MAX_MESSAGES = 20;

    /** SSE 连接最长保持时间（毫秒） */
    private static final long SSE_TIMEOUT = 10 * 60 * 1000L;

    /** 同一会话同时只允许一个流式请求 */
    private final ConcurrentHashMap<Long, Boolean> streamingSessions = new ConcurrentHashMap<>();

    @Autowired
    private AiChatSessionMapper sessionMapper;

    @Autowired
    private AiChatMessageMapper messageMapper;

    @Autowired
    private IAiModelConfigService modelConfigService;

    @Autowired
    private AiModelRegistry modelRegistry;

    @Override
    public List<AiChatSession> selectSessionListByUserId(Long userId)
    {
        return sessionMapper.selectSessionListByUserId(userId);
    }

    @Override
    public AiChatSession createSession(AiChatSession session)
    {
        AiModelConfig config = resolveModel(session.getModelId());
        if (config == null)
        {
            throw new ServiceException("没有可用的模型配置，请先在模型配置页新增并启用");
        }
        session.setModelId(config.getModelId());
        sessionMapper.insertSession(session);
        return session;
    }

    @Override
    public int renameSession(Long userId, Long sessionId, String title, String operName)
    {
        AiChatSession session = requireOwnedSession(userId, sessionId);
        session.setTitle(title);
        session.setUpdateBy(operName);
        return sessionMapper.updateSession(session);
    }

    @Override
    public int deleteSessions(Long userId, Long[] sessionIds)
    {
        List<Long> ownedIds = new ArrayList<>();
        for (Long sessionId : sessionIds)
        {
            requireOwnedSession(userId, sessionId);
            ownedIds.add(sessionId);
        }
        Long[] owned = ownedIds.toArray(new Long[0]);
        int rows = sessionMapper.deleteSessionBySessionIds(owned);
        if (rows > 0)
        {
            messageMapper.deleteMessageBySessionIds(owned);
        }
        return rows;
    }

    @Override
    public List<AiChatMessage> selectMessages(Long userId, Long sessionId, int limit)
    {
        requireOwnedSession(userId, sessionId);
        int safeLimit = limit <= 0 || limit > AiConstants.MESSAGE_LIMIT ? AiConstants.MESSAGE_LIMIT : limit;
        List<AiChatMessage> messages = messageMapper.selectMessageListBySessionId(sessionId, safeLimit);
        Collections.reverse(messages);
        return messages;
    }

    @Override
    public List<AiModelConfig> selectEnabledModelOptions()
    {
        List<AiModelConfig> options = new ArrayList<>();
        for (AiModelConfig config : modelConfigService.selectEnabledModelList())
        {
            // 对话页仅需展示字段，剔除 api_key 等敏感配置
            AiModelConfig option = new AiModelConfig();
            option.setModelId(config.getModelId());
            option.setConfigKey(config.getConfigKey());
            option.setModelName(config.getModelName());
            option.setModel(config.getModel());
            option.setSupportsThinking(config.getSupportsThinking());
            option.setIsDefault(config.getIsDefault());
            options.add(option);
        }
        return options;
    }

    @Override
    public SseEmitter streamChat(Long userId, Long sessionId, String content, String thinkingDepth)
    {
        AiChatSession session = requireOwnedSession(userId, sessionId);
        if (StringUtils.isEmpty(content))
        {
            throw new ServiceException("消息内容不能为空");
        }
        Boolean previous = streamingSessions.putIfAbsent(sessionId, Boolean.TRUE);
        if (previous != null)
        {
            throw new ServiceException("该会话正在生成回复，请稍候");
        }
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        emitter.onCompletion(() -> streamingSessions.remove(sessionId));

        AiModelConfig config = resolveModel(session.getModelId());
        if (config == null)
        {
            sendEvent(emitter, AiConstants.SSE_EVENT_ERROR,errorData("没有可用的模型配置，请先在模型配置页新增并启用"));
            emitter.complete();
            return emitter;
        }
        ThinkingDepth requested = ThinkingDepth.fromCode(thinkingDepth);
        ThinkingDepth depth = AiConstants.FLAG_YES.equals(config.getSupportsThinking()) ? requested : ThinkingDepth.NONE;
        autoRenameIfDefault(session, content);

        // 先落库用户消息，保证刷新页面后历史完整
        AiChatMessage userMessage = new AiChatMessage();
        userMessage.setSessionId(sessionId);
        userMessage.setRole(AiConstants.CHAT_ROLE_USER);
        userMessage.setContent(content);
        messageMapper.insertMessage(userMessage);

        List<ChatMessage> context = buildContext(sessionId, config);

        StringBuilder contentBuf = new StringBuilder();
        StringBuilder thinkingBuf = new StringBuilder();
        AtomicBoolean terminated = new AtomicBoolean(false);
        try
        {
            OpenAiStreamingChatModel model = modelRegistry.getStreamingModel(config, depth);
            ChatRequest request = ChatRequest.builder().messages(context).build();
            model.chat(request, new StreamingChatResponseHandler()
            {
                @Override
                public void onPartialResponse(String token)
                {
                    if (token == null || token.isEmpty())
                    {
                        return;
                    }
                    contentBuf.append(token);
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("text", token);
                    sendEvent(emitter, AiConstants.SSE_EVENT_CONTENT, data);
                }

                @Override
                public void onPartialThinking(PartialThinking partialThinking)
                {
                    String text = partialThinking.text();
                    if (text == null || text.isEmpty())
                    {
                        return;
                    }
                    thinkingBuf.append(text);
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("text", text);
                    sendEvent(emitter, AiConstants.SSE_EVENT_THINKING, data);
                }

                @Override
                public void onCompleteResponse(ChatResponse response)
                {
                    if (!terminated.compareAndSet(false, true))
                    {
                        return;
                    }
                    String thinking = thinkingBuf.length() > 0 ? thinkingBuf.toString() : extractThinking(response);
                    Integer totalTokens = extractTotalTokens(response);
                    Long messageId = persistAssistantMessage(sessionId, depth, config, contentBuf.toString(), thinking, totalTokens);
                    touchSession(sessionId);
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("messageId", messageId);
                    data.put("totalTokens", totalTokens);
                    if (sendEvent(emitter, AiConstants.SSE_EVENT_DONE, data))
                    {
                        emitter.complete();
                    }
                }

                @Override
                public void onError(Throwable error)
                {
                    if (!terminated.compareAndSet(false, true))
                    {
                        return;
                    }
                    // 已生成的部分内容也落库，避免前端中断/服务异常丢失记录
                    if (contentBuf.length() > 0)
                    {
                        persistAssistantMessage(sessionId, depth, config, contentBuf.toString(), thinkingBuf.toString(), null);
                        touchSession(sessionId);
                    }
                    Map<String, Object> data = errorData("生成失败：" + resolveErrorText(error));
                    if (sendEvent(emitter, AiConstants.SSE_EVENT_ERROR,data))
                    {
                        emitter.complete();
                    }
                }
            });
        }
        catch (Exception e)
        {
            // 同步阶段异常（如模型构建失败、端点不可达），终止帧兜底
            if (terminated.compareAndSet(false, true))
            {
                if (sendEvent(emitter, AiConstants.SSE_EVENT_ERROR,errorData("生成失败：" + resolveErrorText(e))))
                {
                    emitter.complete();
                }
            }
        }
        return emitter;
    }

    /**
     * 校验会话存在且归属当前用户
     */
    private AiChatSession requireOwnedSession(Long userId, Long sessionId)
    {
        AiChatSession session = sessionMapper.selectSessionBySessionId(sessionId);
        if (session == null || !session.getUserId().equals(userId))
        {
            throw new ServiceException("会话不存在或无权访问");
        }
        return session;
    }

    /**
     * 解析会话使用的模型配置：会话指定模型失效/停用时回退默认模型，再回退任一启用模型
     */
    private AiModelConfig resolveModel(Long modelId)
    {
        AiModelConfig config = null;
        if (modelId != null)
        {
            config = modelConfigService.selectModelConfigByModelId(modelId);
            if (config != null && !"0".equals(config.getStatus()))
            {
                config = null;
            }
        }
        if (config == null)
        {
            config = modelConfigService.selectDefaultModelConfig();
        }
        if (config == null)
        {
            List<AiModelConfig> enabled = modelConfigService.selectEnabledModelList();
            config = enabled.isEmpty() ? null : enabled.get(0);
        }
        return config;
    }

    /**
     * 默认标题的会话在首条消息发送后自动以消息内容命名
     */
    private void autoRenameIfDefault(AiChatSession session, String content)
    {
        if (StringUtils.isEmpty(session.getTitle()) || AiConstants.DEFAULT_TITLE.equals(session.getTitle()))
        {
            AiChatSession rename = new AiChatSession();
            rename.setSessionId(session.getSessionId());
            rename.setTitle(StringUtils.abbreviate(content.trim(), 50));
            sessionMapper.updateSession(rename);
        }
    }

    /**
     * 组装上下文窗口：系统提示词 + 最近 max_messages 条历史（含刚保存的用户消息）
     */
    private List<ChatMessage> buildContext(Long sessionId, AiModelConfig config)
    {
        int window = config.getMaxMessages() == null || config.getMaxMessages() <= 0 ? DEFAULT_MAX_MESSAGES : config.getMaxMessages();
        List<AiChatMessage> history = messageMapper.selectMessageListBySessionId(sessionId, window);
        Collections.reverse(history);

        List<ChatMessage> messages = new ArrayList<>();
        if (StringUtils.isNotEmpty(config.getSystemPrompt()))
        {
            messages.add(SystemMessage.from(config.getSystemPrompt()));
        }
        for (AiChatMessage message : history)
        {
            if (StringUtils.isEmpty(message.getContent()))
            {
                continue;
            }
            if (AiConstants.CHAT_ROLE_USER.equals(message.getRole()))
            {
                messages.add(UserMessage.from(message.getContent()));
            }
            else if (AiConstants.CHAT_ROLE_ASSISTANT.equals(message.getRole()))
            {
                messages.add(AiMessage.from(message.getContent()));
            }
        }
        return messages;
    }

    /**
     * 保存助手回复并返回消息ID
     */
    private Long persistAssistantMessage(Long sessionId, ThinkingDepth depth, AiModelConfig config,
                                         String content, String thinking, Integer totalTokens)
    {
        AiChatMessage assistant = new AiChatMessage();
        assistant.setSessionId(sessionId);
        assistant.setRole(AiConstants.CHAT_ROLE_ASSISTANT);
        assistant.setContent(content);
        assistant.setThinking(StringUtils.isEmpty(thinking) ? null : thinking);
        assistant.setThinkingDepth(depth.getCode());
        assistant.setModelName(config.getModel());
        assistant.setTotalTokens(totalTokens);
        messageMapper.insertMessage(assistant);
        return assistant.getMessageId();
    }

    /**
     * 刷新会话更新时间（用于会话列表按最近活跃排序）
     */
    private void touchSession(Long sessionId)
    {
        AiChatSession touch = new AiChatSession();
        touch.setSessionId(sessionId);
        sessionMapper.updateSession(touch);
    }

    private String extractThinking(ChatResponse response)
    {
        if (response == null || response.aiMessage() == null || response.aiMessage().thinking() == null)
        {
            return null;
        }
        String thinking = response.aiMessage().thinking();
        return StringUtils.isEmpty(thinking) ? null : thinking;
    }

    private Integer extractTotalTokens(ChatResponse response)
    {
        if (response == null || response.metadata() == null || response.metadata().tokenUsage() == null)
        {
            return null;
        }
        return response.metadata().tokenUsage().totalTokenCount();
    }

    private Map<String, Object> errorData(String msg)
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("msg", msg);
        return data;
    }

    private String resolveErrorText(Throwable error)
    {
        if (error.getMessage() != null && !error.getMessage().isEmpty())
        {
            return error.getMessage();
        }
        return error.getClass().getSimpleName();
    }

    /**
     * 发送 SSE 事件帧（data 为 JSON 字符串，避免换行截断）；客户端已断开时返回 false 并停止后续推送
     */
    private boolean sendEvent(SseEmitter emitter, String event, Map<String, Object> data)
    {
        try
        {
            emitter.send(SseEmitter.event().name(event).data(JSON.toJSONString(data)));
            return true;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    @Override
    public int countSessions()
    {
        return sessionMapper.selectSessionCount();
    }

    @Override
    public int countMessages()
    {
        return messageMapper.selectMessageCount();
    }
}
