package com.qiluo.system.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import com.qiluo.common.core.domain.entity.SysMenu;
import com.qiluo.system.domain.SysServiceModule;

/**
 * 服务模块开通制 业务接口
 *
 * RAM 风格轻量授权：角色（RBAC）决定权限上限，服务模块开通决定实际可用面；
 * 基础模块（is_base=1）全账号默认开通，管理域（未绑定模块）不受影响。
 *
 * @author qiluo
 */
public interface ISysServiceModuleService
{
    /**
     * 查询服务模块列表
     *
     * @param module 查询条件
     * @return 模块列表
     */
    public List<SysServiceModule> selectModuleList(SysServiceModule module);

    /**
     * 根据模块ID查询（含绑定菜单ID集合）
     *
     * @param moduleId 模块ID
     * @return 模块信息
     */
    public SysServiceModule selectModuleById(Long moduleId);

    /**
     * 校验模块键是否唯一
     *
     * @param module 模块信息
     * @return 结果（true 唯一）
     */
    public boolean checkModuleKeyUnique(SysServiceModule module);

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
     * 批量删除服务模块（级联清理菜单绑定与开通记录，基础模块拒绝删除）
     *
     * @param moduleIds 模块ID数组
     * @return 结果
     */
    public int deleteModuleByIds(Long[] moduleIds);

    /**
     * 修改模块状态
     *
     * @param module 模块信息
     * @return 结果
     */
    public int changeStatus(SysServiceModule module);

    /**
     * 查询全部启用中的服务模块
     *
     * @return 模块列表
     */
    public List<SysServiceModule> selectEnabledModules();

    /**
     * 查询用户已开通的模块键集合（admin 用户返回全部启用模块）
     *
     * @param userId  用户ID
     * @param isAdmin 是否超级管理员
     * @return 已开通模块键集合
     */
    public Set<String> selectOpenedKeys(Long userId, boolean isAdmin);

    /**
     * 构建权限 → 模块键集合 映射（仅启用中的非基础模块；
     * 模块权限 = 绑定菜单及其全部子孙菜单的 perms 并集）。
     * 用于权限门控：归属模块全部未开通的权限从用户权限集合中剔除。
     *
     * @return 权限字符 → 模块键集合
     */
    public Map<String, Set<String>> selectPermModuleMap();

    /**
     * 为菜单树标注所属模块键（最近祖先绑定原则：绑定节点及其子孙继承该模块键）
     *
     * @param menus 菜单树
     */
    public void annotateModuleKey(List<SysMenu> menus);

    /**
     * 查询个人中心服务授权列表（展示态：opened/openTime/openType 已填充）
     *
     * @param userId  用户ID
     * @param isAdmin 是否超级管理员
     * @return 模块列表
     */
    public List<SysServiceModule> selectUserModuleList(Long userId, boolean isAdmin);

    /**
     * 用户自助/管理员开通模块
     *
     * @param userId   用户ID
     * @param moduleKey 模块键
     * @param byAdmin  是否管理员操作（管理员可开通 self_open=0 的模块）
     * @return 结果
     */
    public int openModule(Long userId, String moduleKey, boolean byAdmin);

    /**
     * 用户自助/管理员取消授权模块（基础模块拒绝取消）
     *
     * @param userId   用户ID
     * @param moduleKey 模块键
     * @param byAdmin  是否管理员操作
     * @return 结果
     */
    public int closeModule(Long userId, String moduleKey, boolean byAdmin);

    /**
     * 管理员为用户分配模块（全量同步，开通方式记为管理员授权）
     *
     * @param userId    用户ID
     * @param moduleIds 模块ID数组（空数组表示清空）
     */
    public void insertUserAuthModules(Long userId, Long[] moduleIds);

    /**
     * 查询菜单被模块绑定的数量（菜单删除前校验）
     *
     * @param menuId 菜单ID
     * @return 数量
     */
    public int checkMenuExistModule(Long menuId);
}
