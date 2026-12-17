package com.qiluo.ai.constant;

/**
 * AI 模块常量（AI 域词汇的唯一事实源）
 *
 * 跨模块通用项（响应码/密钥掩码/状态编码等）在 qiluo-common 的 constant/enums 包管理；
 * 本类只收口 AI 域专属词汇：SSE 事件协议、会话角色、默认标题、布尔型标志编码。
 * 仅被两个及以上类使用的常量才放这里，单处使用的留在原类。
 *
 * @author qiluo
 */
public final class AiConstants
{
    private AiConstants()
    {
    }

    /** SSE 事件：正文增量 */
    public static final String SSE_EVENT_CONTENT = "content";

    /** SSE 事件：思考过程增量 */
    public static final String SSE_EVENT_THINKING = "thinking";

    /** SSE 事件：完成帧 */
    public static final String SSE_EVENT_DONE = "done";

    /** SSE 事件：失败帧 */
    public static final String SSE_EVENT_ERROR = "error";

    /** 会话角色：用户 */
    public static final String CHAT_ROLE_USER = "user";

    /** 会话角色：助手 */
    public static final String CHAT_ROLE_ASSISTANT = "assistant";

    /** 默认会话标题（首条消息发送后自动以消息内容截取替换） */
    public static final String DEFAULT_TITLE = "新对话";

    /** 布尔型字段编码：是（is_default / supports_thinking） */
    public static final String FLAG_YES = "1";

    /** 布尔型字段编码：否（is_default / supports_thinking） */
    public static final String FLAG_NO = "0";

    /** 消息历史单次加载上限（对话页查询与流式上下文窗口共用） */
    public static final int MESSAGE_LIMIT = 500;
}
