package com.qiluo.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.qiluo.system.domain.SysUserModule;

/**
 * 用户模块开通 数据层
 *
 * @author qiluo
 */
public interface SysUserModuleMapper
{
    /**
     * 查询用户已开通的模块开通记录（含开通方式与时间）
     *
     * @param userId 用户ID
     * @return 开通记录列表
     */
    public List<SysUserModule> selectUserModulesByUserId(Long userId);

    /**
     * 查询用户已开通的模块键集合
     *
     * @param userId 用户ID
     * @return 模块键列表
     */
    public List<String> selectModuleKeysByUserId(Long userId);

    /**
     * 删除用户的模块开通记录
     *
     * @param userId 用户ID
     * @return 结果
     */
    public int deleteUserModuleByUserId(Long userId);

    /**
     * 删除用户对指定模块的开通记录
     *
     * @param userId   用户ID
     * @param moduleId 模块ID
     * @return 结果
     */
    public int deleteUserModule(@Param("userId") Long userId, @Param("moduleId") Long moduleId);

    /**
     * 批量新增用户模块开通记录
     *
     * @param userModuleList 开通记录列表
     * @return 结果
     */
    public int batchUserModule(List<SysUserModule> userModuleList);

    /**
     * 按模块ID删除开通记录（模块删除时级联）
     *
     * @param moduleIds 需要删除的模块ID
     * @return 结果
     */
    public int deleteUserModuleByModuleIds(Long[] moduleIds);
}
