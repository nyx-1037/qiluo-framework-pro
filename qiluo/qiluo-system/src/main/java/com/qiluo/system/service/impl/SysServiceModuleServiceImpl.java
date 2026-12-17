package com.qiluo.system.service.impl;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.qiluo.common.core.domain.entity.SysMenu;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.domain.SysModuleMenu;
import com.qiluo.system.domain.SysServiceModule;
import com.qiluo.system.domain.SysUserModule;
import com.qiluo.system.mapper.SysMenuMapper;
import com.qiluo.system.mapper.SysModuleMenuMapper;
import com.qiluo.system.mapper.SysServiceModuleMapper;
import com.qiluo.system.mapper.SysUserModuleMapper;
import com.qiluo.system.service.ISysServiceModuleService;

/**
 * 服务模块开通制 业务实现
 *
 * 权限合成公式（非 admin）：有效权限 = 基础权限 ∪（RBAC权限 ∩ 已开通模块权限），
 * 未绑定模块的权限（管理域）不受影响。模块权限 = 绑定菜单及其全部子孙菜单的 perms 并集。
 *
 * @author qiluo
 */
@Service
public class SysServiceModuleServiceImpl implements ISysServiceModuleService
{
    private static final Logger log = LoggerFactory.getLogger(SysServiceModuleServiceImpl.class);

    /** is_base / self_open 的"是"值 */
    private static final String FLAG_YES = "1";

    /** status 启用/停用 */
    private static final String STATUS_NORMAL = "0";
    private static final String STATUS_STOP = "1";

    /** 开通方式：2 管理员授权 */
    private static final String OPEN_TYPE_ADMIN = "2";

    @Autowired
    private SysServiceModuleMapper moduleMapper;

    @Autowired
    private SysModuleMenuMapper moduleMenuMapper;

    @Autowired
    private SysUserModuleMapper userModuleMapper;

    @Autowired
    private SysMenuMapper menuMapper;

    @Override
    public List<SysServiceModule> selectModuleList(SysServiceModule module)
    {
        return moduleMapper.selectModuleList(module);
    }

    @Override
    public SysServiceModule selectModuleById(Long moduleId)
    {
        SysServiceModule module = moduleMapper.selectModuleById(moduleId);
        if (module != null)
        {
            List<Long> menuIds = moduleMenuMapper.selectMenuIdsByModuleId(module.getModuleId());
            module.setMenuIds(menuIds.toArray(new Long[0]));
        }
        return module;
    }

    @Override
    public boolean checkModuleKeyUnique(SysServiceModule module)
    {
        Long moduleId = module.getModuleId() == null ? -1L : module.getModuleId();
        SysServiceModule found = moduleMapper.selectModuleByKey(module.getModuleKey());
        return found == null || found.getModuleId().longValue() == moduleId.longValue();
    }

    @Override
    @Transactional
    public int insertModule(SysServiceModule module)
    {
        validateModule(module);
        if (!checkModuleKeyUnique(module))
        {
            throw new ServiceException("新增模块'" + module.getModuleName() + "'失败，模块键已存在");
        }
        ensureBaseUnique(module, true);
        int rows = moduleMapper.insertModule(module);
        insertModuleMenus(module);
        return rows;
    }

    @Override
    @Transactional
    public int updateModule(SysServiceModule module)
    {
        validateModule(module);
        if (!checkModuleKeyUnique(module))
        {
            throw new ServiceException("修改模块'" + module.getModuleName() + "'失败，模块键已存在");
        }
        ensureBaseUnique(module, false);
        // 基础模块的 is_base 标志不允许变更，防止出现多基础模块/无基础模块
        SysServiceModule origin = moduleMapper.selectModuleById(module.getModuleId());
        if (origin != null && FLAG_YES.equals(origin.getIsBase()) && !FLAG_YES.equals(module.getIsBase()))
        {
            module.setIsBase(FLAG_YES);
        }
        int rows = moduleMapper.updateModule(module);
        // 全量替换菜单绑定（menuIds 为 null 表示本次不涉及绑定变更，保持既有绑定）
        if (module.getMenuIds() != null)
        {
            moduleMenuMapper.deleteModuleMenuByModuleId(module.getModuleId());
            insertModuleMenus(module);
        }
        return rows;
    }

    @Override
    @Transactional
    public int deleteModuleByIds(Long[] moduleIds)
    {
        for (Long moduleId : moduleIds)
        {
            SysServiceModule module = moduleMapper.selectModuleById(moduleId);
            if (module != null && FLAG_YES.equals(module.getIsBase()))
            {
                throw new ServiceException("基础功能模块是全账号保障能力，不允许删除");
            }
        }
        moduleMenuMapper.deleteModuleMenuByModuleIds(moduleIds);
        userModuleMapper.deleteUserModuleByModuleIds(moduleIds);
        return moduleMapper.deleteModuleByIds(moduleIds);
    }

    @Override
    public int changeStatus(SysServiceModule module)
    {
        SysServiceModule origin = moduleMapper.selectModuleById(module.getModuleId());
        if (origin != null && FLAG_YES.equals(origin.getIsBase()) && STATUS_STOP.equals(module.getStatus()))
        {
            // 基础模块停用无门控意义，直接拒绝避免误导
            throw new ServiceException("基础功能模块为全账号保障能力，不允许停用");
        }
        return moduleMapper.updateModule(module);
    }

    @Override
    public List<SysServiceModule> selectEnabledModules()
    {
        SysServiceModule query = new SysServiceModule();
        query.setStatus(STATUS_NORMAL);
        return moduleMapper.selectModuleList(query);
    }

    @Override
    public Set<String> selectOpenedKeys(Long userId, boolean isAdmin)
    {
        List<SysServiceModule> enabled = selectEnabledModules();
        if (isAdmin)
        {
            Set<String> keys = new HashSet<>();
            for (SysServiceModule module : enabled)
            {
                keys.add(module.getModuleKey());
            }
            return keys;
        }
        return new HashSet<>(userModuleMapper.selectModuleKeysByUserId(userId));
    }

    @Override
    public Map<String, Set<String>> selectPermModuleMap()
    {
        List<SysServiceModule> enabled = selectEnabledModules();
        List<SysModuleMenu> bindings = moduleMenuMapper.selectAllModuleMenus();
        if (enabled.isEmpty() || bindings.isEmpty())
        {
            return Map.of();
        }
        // 全量菜单（含按钮），构建父子索引
        List<SysMenu> allMenus = menuMapper.selectMenuList(new SysMenu());
        Map<Long, List<SysMenu>> childrenMap = new HashMap<>();
        Map<Long, SysMenu> menuMap = new HashMap<>();
        for (SysMenu menu : allMenus)
        {
            menuMap.put(menu.getMenuId(), menu);
            childrenMap.computeIfAbsent(menu.getParentId(), k -> new ArrayList<>()).add(menu);
        }
        // 模块ID → 模块键（仅启用中的非基础模块参与门控）
        Map<Long, String> enabledKeys = new HashMap<>();
        for (SysServiceModule module : enabled)
        {
            if (!FLAG_YES.equals(module.getIsBase()))
            {
                enabledKeys.put(module.getModuleId(), module.getModuleKey());
            }
        }
        // 模块 → 子树权限并集
        Map<String, Set<String>> modulePerms = new HashMap<>();
        for (SysModuleMenu binding : bindings)
        {
            String moduleKey = enabledKeys.get(binding.getModuleId());
            if (moduleKey == null)
            {
                continue;
            }
            Set<String> perms = modulePerms.computeIfAbsent(moduleKey, k -> new HashSet<>());
            collectSubtreePerms(binding.getMenuId(), childrenMap, menuMap, perms);
        }
        // 翻转为 权限 → 模块键集合
        Map<String, Set<String>> permModuleMap = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : modulePerms.entrySet())
        {
            for (String perm : entry.getValue())
            {
                permModuleMap.computeIfAbsent(perm, k -> new HashSet<>()).add(entry.getKey());
            }
        }
        return permModuleMap;
    }

    @Override
    public void annotateModuleKey(List<SysMenu> menus)
    {
        // 降级：模块服务异常（如旧库未执行 Pro 增量升级段）时不标注 moduleKey，
        // 菜单视为普通菜单，不阻断 getRouters 路由链路
        List<SysModuleMenu> bindings;
        Map<Long, String> moduleKeyById = new HashMap<>();
        try
        {
            bindings = moduleMenuMapper.selectAllModuleMenus();
            for (SysServiceModule module : selectEnabledModules())
            {
                moduleKeyById.put(module.getModuleId(), module.getModuleKey());
            }
        }
        catch (Exception e)
        {
            log.warn("服务模块路由标注降级跳过（模块服务异常）：{}", e.getMessage());
            return;
        }
        if (bindings.isEmpty())
        {
            return;
        }
        Map<Long, String> bindingKeys = new HashMap<>();
        for (SysModuleMenu binding : bindings)
        {
            String key = moduleKeyById.get(binding.getModuleId());
            if (key != null)
            {
                bindingKeys.put(binding.getMenuId(), key);
            }
        }
        annotateChildren(menus, null, bindingKeys);
    }

    @Override
    public List<SysServiceModule> selectUserModuleList(Long userId, boolean isAdmin)
    {
        List<SysServiceModule> modules;
        Map<Long, SysUserModule> openedMap = new HashMap<>();
        try
        {
            modules = selectEnabledModules();
            // 降级：模块服务异常（如旧库未执行 Pro 增量升级段）时返回空列表，不阻断 getInfo 登录链路
            if (!isAdmin)
            {
                for (SysUserModule record : userModuleMapper.selectUserModulesByUserId(userId))
                {
                    openedMap.put(record.getModuleId(), record);
                }
            }
        }
        catch (Exception e)
        {
            log.warn("服务模块授权列表降级返回空（模块服务异常）：{}", e.getMessage());
            return new ArrayList<>();
        }
        List<SysServiceModule> result = new ArrayList<>();
        for (SysServiceModule module : modules)
        {
            SysUserModule record = openedMap.get(module.getModuleId());
            boolean opened = isAdmin || record != null;
            module.setOpened(opened);
            if (record != null)
            {
                module.setOpenTime(record.getOpenTime());
                module.setOpenType(record.getOpenType());
            }
            result.add(module);
        }
        return result;
    }

    @Override
    @Transactional
    public int openModule(Long userId, String moduleKey, boolean byAdmin)
    {
        SysServiceModule module = requireEnabledModule(moduleKey);
        if (!byAdmin && !FLAG_YES.equals(module.getSelfOpen()))
        {
            throw new ServiceException("模块「" + module.getModuleName() + "」不支持自助开通，请联系管理员授权");
        }
        Set<String> opened = new HashSet<>(userModuleMapper.selectModuleKeysByUserId(userId));
        if (opened.contains(moduleKey))
        {
            return 0;
        }
        SysUserModule record = new SysUserModule();
        record.setUserId(userId);
        record.setModuleId(module.getModuleId());
        record.setOpenType(byAdmin ? OPEN_TYPE_ADMIN : "1");
        return userModuleMapper.batchUserModule(List.of(record));
    }

    @Override
    @Transactional
    public int closeModule(Long userId, String moduleKey, boolean byAdmin)
    {
        SysServiceModule module = requireEnabledModule(moduleKey);
        if (FLAG_YES.equals(module.getIsBase()))
        {
            throw new ServiceException("基础功能为全账号保障能力，不可取消");
        }
        if (!byAdmin && !FLAG_YES.equals(module.getSelfOpen()))
        {
            throw new ServiceException("模块「" + module.getModuleName() + "」不支持自助取消，请联系管理员处理");
        }
        return userModuleMapper.deleteUserModule(userId, module.getModuleId());
    }

    @Override
    @Transactional
    public void insertUserAuthModules(Long userId, Long[] moduleIds)
    {
        userModuleMapper.deleteUserModuleByUserId(userId);
        if (moduleIds == null || moduleIds.length == 0)
        {
            return;
        }
        List<SysUserModule> records = new ArrayList<>();
        for (Long moduleId : moduleIds)
        {
            SysUserModule record = new SysUserModule();
            record.setUserId(userId);
            record.setModuleId(moduleId);
            record.setOpenType(OPEN_TYPE_ADMIN);
            records.add(record);
        }
        userModuleMapper.batchUserModule(records);
    }

    @Override
    public int checkMenuExistModule(Long menuId)
    {
        return moduleMenuMapper.checkMenuExistModule(menuId);
    }

    /**
     * 深度优先收集绑定菜单子树的全部权限字符
     */
    private void collectSubtreePerms(Long rootMenuId, Map<Long, List<SysMenu>> childrenMap,
            Map<Long, SysMenu> menuMap, Set<String> perms)
    {
        Deque<Long> stack = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        stack.push(rootMenuId);
        while (!stack.isEmpty())
        {
            Long menuId = stack.pop();
            if (!visited.add(menuId))
            {
                continue;
            }
            SysMenu menu = menuMap.get(menuId);
            if (menu != null && StringUtils.isNotEmpty(menu.getPerms()))
            {
                perms.add(menu.getPerms());
            }
            List<SysMenu> children = childrenMap.get(menuId);
            if (children != null)
            {
                for (SysMenu child : children)
                {
                    stack.push(child.getMenuId());
                }
            }
        }
    }

    /**
     * 最近祖先绑定原则标注模块键：绑定节点覆盖继承值，未绑定节点继承祖先值（无绑定则为 null）
     */
    private void annotateChildren(List<SysMenu> menus, String inheritedKey, Map<Long, String> bindingKeys)
    {
        for (SysMenu menu : menus)
        {
            String key = bindingKeys.getOrDefault(menu.getMenuId(), inheritedKey);
            menu.setModuleKey(key);
            if (menu.getChildren() != null && !menu.getChildren().isEmpty())
            {
                annotateChildren(menu.getChildren(), key, bindingKeys);
            }
        }
    }

    private SysServiceModule requireEnabledModule(String moduleKey)
    {
        SysServiceModule module = moduleMapper.selectModuleByKey(moduleKey);
        if (module == null || !STATUS_NORMAL.equals(module.getStatus()))
        {
            throw new ServiceException("服务模块不存在或已停用：" + moduleKey);
        }
        return module;
    }

    /**
     * 校验 api_prefix 格式（分号分隔，每段以 / 开头）
     */
    private void validateModule(SysServiceModule module)
    {
        String prefix = module.getApiPrefix();
        if (StringUtils.isEmpty(prefix))
        {
            return;
        }
        for (String part : prefix.split(";"))
        {
            String seg = part.trim();
            if (seg.isEmpty())
            {
                continue;
            }
            if (!seg.startsWith("/") || seg.contains(";") || seg.length() > 200)
            {
                throw new ServiceException("API前缀必须以 / 开头、以分号分隔，且单段不超过200字符：" + seg);
            }
        }
        if (prefix.length() > 500)
        {
            throw new ServiceException("API前缀总长不能超过500字符");
        }
    }

    /**
     * 保证基础模块唯一：is_base=1 的模块全系统仅一条
     */
    private void ensureBaseUnique(SysServiceModule module, boolean insert)
    {
        if (!FLAG_YES.equals(module.getIsBase()))
        {
            return;
        }
        SysServiceModule query = new SysServiceModule();
        query.setIsBase(FLAG_YES);
        for (SysServiceModule base : moduleMapper.selectModuleList(query))
        {
            if (insert || base.getModuleId().longValue() != module.getModuleId().longValue())
            {
                throw new ServiceException("基础模块已存在（" + base.getModuleName() + "），系统仅允许一条基础模块");
            }
        }
    }

    /**
     * 新增/保存模块的菜单绑定
     */
    private void insertModuleMenus(SysServiceModule module)
    {
        Long[] menuIds = module.getMenuIds();
        if (menuIds == null || menuIds.length == 0)
        {
            return;
        }
        List<SysModuleMenu> list = new ArrayList<>();
        for (Long menuId : menuIds)
        {
            SysModuleMenu mm = new SysModuleMenu();
            mm.setModuleId(module.getModuleId());
            mm.setMenuId(menuId);
            list.add(mm);
        }
        if (!list.isEmpty())
        {
            moduleMenuMapper.batchModuleMenu(list);
        }
    }
}
