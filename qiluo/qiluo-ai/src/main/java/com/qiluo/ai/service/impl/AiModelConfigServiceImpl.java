package com.qiluo.ai.service.impl;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.qiluo.ai.constant.AiConstants;
import com.qiluo.ai.core.AiModelRegistry;
import com.qiluo.ai.domain.AiModelConfig;
import com.qiluo.ai.mapper.AiModelConfigMapper;
import com.qiluo.ai.service.IAiModelConfigService;
import com.qiluo.common.enums.UserStatus;
import com.qiluo.common.exception.ServiceException;

/**
 * AI模型配置 业务层处理
 *
 * 增删改后统一刷新 AiModelRegistry 缓存，保证动态配置热生效。
 *
 * @author qiluo
 */
@Service
public class AiModelConfigServiceImpl implements IAiModelConfigService
{
    @Autowired
    private AiModelConfigMapper modelConfigMapper;

    @Autowired
    private AiModelRegistry modelRegistry;

    @Override
    public List<AiModelConfig> selectModelConfigList(AiModelConfig modelConfig)
    {
        return modelConfigMapper.selectModelConfigList(modelConfig);
    }

    @Override
    public AiModelConfig selectModelConfigByModelId(Long modelId)
    {
        return modelConfigMapper.selectModelConfigByModelId(modelId);
    }

    @Override
    public AiModelConfig selectDefaultModelConfig()
    {
        return modelConfigMapper.selectDefaultModelConfig();
    }

    @Override
    public List<AiModelConfig> selectEnabledModelList()
    {
        AiModelConfig query = new AiModelConfig();
        query.setStatus(UserStatus.OK.getCode());
        return modelConfigMapper.selectModelConfigList(query);
    }

    @Override
    public boolean checkConfigKeyUnique(AiModelConfig modelConfig)
    {
        Long modelId = modelConfig.getModelId() == null ? -1L : modelConfig.getModelId();
        AiModelConfig query = new AiModelConfig();
        query.setConfigKey(modelConfig.getConfigKey());
        List<AiModelConfig> list = modelConfigMapper.selectModelConfigList(query);
        return list.stream().noneMatch(c -> c.getConfigKey().equals(modelConfig.getConfigKey()) && !modelId.equals(c.getModelId()));
    }

    @Override
    public int insertModelConfig(AiModelConfig modelConfig)
    {
        int rows = modelConfigMapper.insertModelConfig(modelConfig);
        if (rows > 0)
        {
            modelRegistry.refresh();
        }
        return rows;
    }

    @Override
    public int updateModelConfig(AiModelConfig modelConfig)
    {
        int rows = modelConfigMapper.updateModelConfig(modelConfig);
        if (rows > 0)
        {
            modelRegistry.refresh();
        }
        return rows;
    }

    @Override
    public int deleteModelConfigByModelIds(Long[] modelIds)
    {
        int rows = modelConfigMapper.deleteModelConfigByModelIds(modelIds);
        if (rows > 0)
        {
            modelRegistry.refresh();
        }
        return rows;
    }

    @Override
    @Transactional
    public int changeDefaultModel(Long modelId, String operName)
    {
        AiModelConfig target = modelConfigMapper.selectModelConfigByModelId(modelId);
        if (target == null)
        {
            throw new ServiceException("AI模型配置不存在：" + modelId);
        }
        if (!UserStatus.OK.getCode().equals(target.getStatus()))
        {
            throw new ServiceException("停用的模型不能设为默认");
        }
        // 清空原默认标识，再指定新默认
        modelConfigMapper.resetDefaultFlag(operName);
        target.setIsDefault(AiConstants.FLAG_YES);
        target.setUpdateBy(operName);
        int rows = modelConfigMapper.updateModelConfig(target);
        if (rows > 0)
        {
            modelRegistry.refresh();
        }
        return rows;
    }
}
