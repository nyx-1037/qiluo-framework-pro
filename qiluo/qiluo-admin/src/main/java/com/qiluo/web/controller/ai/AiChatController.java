package com.qiluo.web.controller.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.qiluo.ai.constant.AiConstants;
import com.qiluo.ai.domain.AiChatMessage;
import com.qiluo.ai.domain.AiChatSession;
import com.qiluo.ai.service.IAiChatService;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;

/**
 * AI对话 业务处理（会话/消息管理 + SSE 流式对话）
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/ai/chat")
public class AiChatController extends BaseController
{
    @Autowired
    private IAiChatService chatService;

    /**
     * 查询当前用户的会话列表
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:list')")
    @GetMapping("/sessions")
    public AjaxResult sessions()
    {
        return success(chatService.selectSessionListByUserId(SecurityUtils.getUserId()));
    }

    /**
     * 新建会话
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:add')")
    @Log(title = "AI会话", businessType = BusinessType.INSERT)
    @PostMapping("/sessions")
    public AjaxResult createSession(@RequestBody AiChatSession body)
    {
        AiChatSession session = new AiChatSession();
        session.setUserId(SecurityUtils.getUserId());
        session.setTitle(body.getTitle());
        session.setModelId(body.getModelId());
        session.setCreateBy(SecurityUtils.getUsername());
        return success(chatService.createSession(session));
    }

    /**
     * 重命名会话
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:edit')")
    @Log(title = "AI会话", businessType = BusinessType.UPDATE)
    @PutMapping("/sessions/{sessionId}")
    public AjaxResult renameSession(@PathVariable Long sessionId, @RequestBody AiChatSession body)
    {
        return toAjax(chatService.renameSession(SecurityUtils.getUserId(), sessionId, body.getTitle(), SecurityUtils.getUsername()));
    }

    /**
     * 删除会话（连同消息）
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:remove')")
    @Log(title = "AI会话", businessType = BusinessType.DELETE)
    @DeleteMapping("/sessions/{sessionIds}")
    public AjaxResult removeSessions(@PathVariable Long[] sessionIds)
    {
        return toAjax(chatService.deleteSessions(SecurityUtils.getUserId(), sessionIds));
    }

    /**
     * 查询会话消息历史
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:list')")
    @GetMapping("/sessions/{sessionId}/messages")
    public AjaxResult messages(@PathVariable Long sessionId)
    {
        return success(chatService.selectMessages(SecurityUtils.getUserId(), sessionId, AiConstants.MESSAGE_LIMIT));
    }

    /**
     * 已启用模型选项（对话页下拉，不含密钥等敏感配置）
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:list')")
    @GetMapping("/model/options")
    public AjaxResult modelOptions()
    {
        return success(chatService.selectEnabledModelOptions());
    }

    /**
     * 流式对话（SSE 事件流：content/thinking/done/error，高频接口不记录操作日志）
     */
    @PreAuthorize("@ss.hasPermi('ai:chat:list')")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody AiChatMessage body)
    {
        return chatService.streamChat(SecurityUtils.getUserId(), body.getSessionId(), body.getContent(), body.getThinkingDepth());
    }
}
