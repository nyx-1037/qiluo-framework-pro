package com.qiluo.ai.service;

import java.util.List;
import com.qiluo.ai.domain.AiModelConfig;

/**
 * AI模型配置 服务层
 *
 * @author qiluo
 */
public interface IAiModelConfigService
{
    /**
     * 查询AI模型配置列表
     *
     * @param modelConfig AI模型配置信息
     * @return AI模型配置集合
     */
    public List<AiModelConfig> selectModelConfigList(AiModelConfig modelConfig);

    /**
     * 根据ID查询AI模型配置
     *
     * @param modelId 模型配置ID
     * @return AI模型配置信息
     */
    public AiModelConfig selectModelConfigByModelId(Long modelId);

    /**
     * 查询默认模型配置（is_default='1' 且 status='0'）
     *
     * @return AI模型配置信息
     */
    public AiModelConfig selectDefaultModelConfig();

    /**
     * 查询已启用的模型配置列表（status='0'）
     *
     * @return AI模型配置集合
     */
    public List<AiModelConfig> selectEnabledModelList();

    /**
     * 校验配置键是否唯一
     *
     * @param modelConfig AI模型配置信息
     * @return 结果（true 唯一可用）
     */
    public boolean checkConfigKeyUnique(AiModelConfig modelConfig);

    /**
     * 新增AI模型配置
     *
     * @param modelConfig AI模型配置信息
     * @return 结果
     */
    public int insertModelConfig(AiModelConfig modelConfig);

    /**
     * 修改AI模型配置
     *
     * @param modelConfig AI模型配置信息
     * @return 结果
     */
    public int updateModelConfig(AiModelConfig modelConfig);

    /**
     * 批量删除AI模型配置
     *
     * @param modelIds 需要删除的模型配置ID
     * @return 结果
     */
    public int deleteModelConfigByModelIds(Long[] modelIds);

    /**
     * 切换默认模型
     *
     * @param modelId 模型配置ID
     * @param operName 操作人
     * @return 结果
     */
    public int changeDefaultModel(Long modelId, String operName);
}
