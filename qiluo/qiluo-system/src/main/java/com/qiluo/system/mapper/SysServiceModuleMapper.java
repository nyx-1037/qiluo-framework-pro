package com.qiluo.system.mapper;

import java.util.List;
import com.qiluo.system.domain.SysServiceModule;

/**
 * 服务模块 数据层
 *
 * @author qiluo
 */
public interface SysServiceModuleMapper
{
    /**
     * 查询服务模块列表
     *
     * @param module 查询条件
     * @return 模块列表
     */
    public List<SysServiceModule> selectModuleList(SysServiceModule module);

    /**
     * 根据模块ID查询
     *
     * @param moduleId 模块ID
     * @return 模块信息
     */
    public SysServiceModule selectModuleById(Long moduleId);

    /**
     * 根据模块键查询
     *
     * @param moduleKey 模块键
     * @return 模块信息
     */
    public SysServiceModule selectModuleByKey(String moduleKey);

    /**
     * 新增服务模块
     *
     * @param module 模块信息
     * @return 结果
     */
    public int insertModule(SysServiceModule module);

    /**
     * 修改服务模块
     *
     * @param module 模块信息
     * @return 结果
     */
    public int updateModule(SysServiceModule module);

    /**
     * 批量删除服务模块
     *
     * @param moduleIds 需要删除的模块ID
     * @return 结果
     */
    public int deleteModuleByIds(Long[] moduleIds);
}
