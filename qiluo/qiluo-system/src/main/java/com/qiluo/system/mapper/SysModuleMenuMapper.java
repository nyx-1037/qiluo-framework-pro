package com.qiluo.system.mapper;

import java.util.List;
import com.qiluo.system.domain.SysModuleMenu;

/**
 * 服务模块与菜单关联 数据层
 *
 * @author qiluo
 */
public interface SysModuleMenuMapper
{
    /**
     * 查询菜单被模块绑定的数量
     *
     * @param menuId 菜单ID
     * @return 数量
     */
    public int checkMenuExistModule(Long menuId);

    /**
     * 查询模块绑定的全部菜单ID
     *
     * @param moduleId 模块ID
     * @return 菜单ID集合
     */
    public List<Long> selectMenuIdsByModuleId(Long moduleId);

    /**
     * 查询全部模块-菜单绑定
     *
     * @return 绑定列表
     */
    public List<SysModuleMenu> selectAllModuleMenus();

    /**
     * 通过模块ID删除绑定
     *
     * @param moduleId 模块ID
     * @return 结果
     */
    public int deleteModuleMenuByModuleId(Long moduleId);

    /**
     * 批量删除模块菜单绑定（按模块ID）
     *
     * @param moduleIds 需要删除的模块ID
     * @return 结果
     */
    public int deleteModuleMenuByModuleIds(Long[] moduleIds);

    /**
     * 批量新增模块菜单绑定
     *
     * @param moduleMenuList 绑定列表
     * @return 结果
     */
    public int batchModuleMenu(List<SysModuleMenu> moduleMenuList);
}
