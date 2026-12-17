package com.qiluo.ai.core;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import com.qiluo.ai.domain.AiModelConfig;

/**
 * AI模型注册表：按配置键缓存 LangChain4j 模型实例，实现"动态配置、热生效"
 *
 * 模型实例构建轻量（无网络调用），缓存键为 configKey（阻塞模型）或 configKey|depth（流式模型，
 * 因思考深度决定 returnThinking / reasoningEffort 构建参数）。配置增删改后调用 refresh() 清空缓存。
 *
 * 二次开发可直接注入本类获取模型实例：
 *   阻塞调用：modelRegistry.getChatModel(config).chat("你好")
 *   流式调用：modelRegistry.getStreamingModel(config, depth).chat(request, handler)
 *
 * @author qiluo
 */
@Component
public class AiModelRegistry
{
    /** 流式模型缓存：configKey|depth -&gt; model */
    private final ConcurrentHashMap<String, OpenAiStreamingChatModel> streamingCache = new ConcurrentHashMap<>();

    /** 阻塞模型缓存：configKey -&gt; model（无思考参数，供简单阻塞调用复用） */
    private final ConcurrentHashMap<String, OpenAiChatModel> chatCache = new ConcurrentHashMap<>();

    /**
     * 获取流式模型（按配置与思考深度缓存）
     */
    public OpenAiStreamingChatModel getStreamingModel(AiModelConfig config, ThinkingDepth depth)
    {
        String key = config.getConfigKey() + "|" + depth.getCode();
        return streamingCache.computeIfAbsent(key, k -> buildStreamingModel(config, depth));
    }

    /**
     * 获取阻塞模型（无思考参数）
     */
    public ChatModel getChatModel(AiModelConfig config)
    {
        return chatCache.computeIfAbsent(config.getConfigKey(), k -> buildChatModel(config));
    }

    /**
     * 模型配置变更后清空全部缓存（下次使用时按新配置重建）
     */
    public void refresh()
    {
        streamingCache.clear();
        chatCache.clear();
    }

    /**
     * 按配置构建流式模型
     */
    private OpenAiStreamingChatModel buildStreamingModel(AiModelConfig config, ThinkingDepth depth)
    {
        var builder = OpenAiStreamingChatModel.builder()
            .baseUrl(config.getBaseUrl())
            .apiKey(config.getApiKey())
            .modelName(config.getModel())
            .timeout(Duration.ofSeconds(resolveTimeout(config)));
        if (config.getTemperature() != null)
        {
            builder.temperature(config.getTemperature());
        }
        if (config.getMaxTokens() != null)
        {
            builder.maxTokens(config.getMaxTokens());
        }
        if (depth != ThinkingDepth.NONE)
        {
            // 开启思考：接收思考过程 + 传递推理强度（不支持的兼容端点一般会忽略该参数）
            builder.returnThinking(true).reasoningEffort(depth.getCode());
        }
        else
        {
            builder.returnThinking(false);
        }
        return builder.build();
    }

    /**
     * 按配置构建阻塞模型
     */
    private OpenAiChatModel buildChatModel(AiModelConfig config)
    {
        var builder = OpenAiChatModel.builder()
            .baseUrl(config.getBaseUrl())
            .apiKey(config.getApiKey())
            .modelName(config.getModel())
            .timeout(Duration.ofSeconds(resolveTimeout(config)));
        if (config.getTemperature() != null)
        {
            builder.temperature(config.getTemperature());
        }
        if (config.getMaxTokens() != null)
        {
            builder.maxTokens(config.getMaxTokens());
        }
        return builder.build();
    }

    private int resolveTimeout(AiModelConfig config)
    {
        return config.getTimeoutSeconds() == null || config.getTimeoutSeconds() <= 0 ? 120 : config.getTimeoutSeconds();
    }
}
