package com.qiluo.web.controller.ai;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.qiluo.ai.domain.AiModelConfig;
import com.qiluo.ai.service.IAiModelConfigService;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.constant.Constants;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.core.page.TableDataInfo;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;

/**
 * AI模型配置 业务处理
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/ai/model")
public class AiModelConfigController extends BaseController
{
    @Autowired
    private IAiModelConfigService modelConfigService;

    /**
     * 查询AI模型配置列表
     */
    @PreAuthorize("@ss.hasPermi('ai:model:list')")
    @GetMapping("/list")
    public TableDataInfo list(AiModelConfig modelConfig)
    {
        startPage();
        List<AiModelConfig> list = modelConfigService.selectModelConfigList(modelConfig);
        list.forEach(this::maskApiKey);
        return getDataTable(list);
    }

    /**
     * 获取AI模型配置详细信息
     */
    @PreAuthorize("@ss.hasPermi('ai:model:query')")
    @GetMapping("/{modelId}")
    public AjaxResult getInfo(@PathVariable Long modelId)
    {
        return success(maskApiKey(modelConfigService.selectModelConfigByModelId(modelId)));
    }

    /**
     * 新增AI模型配置
     */
    @PreAuthorize("@ss.hasPermi('ai:model:add')")
    @Log(title = "AI模型配置", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody AiModelConfig config)
    {
        if (!modelConfigService.checkConfigKeyUnique(config))
        {
            return error("新增模型配置失败，配置键已存在");
        }
        config.setCreateBy(SecurityUtils.getUsername());
        return toAjax(modelConfigService.insertModelConfig(config));
    }

    /**
     * 修改AI模型配置
     */
    @PreAuthorize("@ss.hasPermi('ai:model:edit')")
    @Log(title = "AI模型配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody AiModelConfig config)
    {
        if (!modelConfigService.checkConfigKeyUnique(config))
        {
            return error("修改模型配置失败，配置键已存在");
        }
        // 前端回传掩码时保持原密钥不变（XML 动态 SQL 跳过 null 字段）
        if (Constants.SECRET_MASK.equals(config.getApiKey()))
        {
            config.setApiKey(null);
        }
        config.setUpdateBy(SecurityUtils.getUsername());
        return toAjax(modelConfigService.updateModelConfig(config));
    }

    /**
     * 删除AI模型配置
     */
    @PreAuthorize("@ss.hasPermi('ai:model:remove')")
    @Log(title = "AI模型配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{modelIds}")
    public AjaxResult remove(@PathVariable Long[] modelIds)
    {
        return toAjax(modelConfigService.deleteModelConfigByModelIds(modelIds));
    }

    /**
     * 切换默认模型
     */
    @PreAuthorize("@ss.hasPermi('ai:model:edit')")
    @Log(title = "AI模型配置", businessType = BusinessType.UPDATE)
    @PutMapping("/default/{modelId}")
    public AjaxResult changeDefault(@PathVariable Long modelId)
    {
        return toAjax(modelConfigService.changeDefaultModel(modelId, SecurityUtils.getUsername()));
    }

    /**
     * API密钥回显脱敏
     */
    private AiModelConfig maskApiKey(AiModelConfig config)
    {
        if (config != null && StringUtils.isNotEmpty(config.getApiKey()))
        {
            config.setApiKey(Constants.SECRET_MASK);
        }
        return config;
    }
}
