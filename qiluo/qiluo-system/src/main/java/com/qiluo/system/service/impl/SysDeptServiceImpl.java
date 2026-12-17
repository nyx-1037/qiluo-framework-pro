package com.qiluo.system.service.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.qiluo.common.core.domain.entity.SysUser;
import com.qiluo.common.core.domain.vo.TreeOption;
import com.qiluo.common.core.tenant.TenantContext;
import com.qiluo.common.core.tenant.TenantGuard;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.domain.SysDept;
import com.qiluo.system.mapper.SysDeptMapper;
import com.qiluo.system.mapper.SysUserMapper;
import com.qiluo.system.service.ISysDeptService;

/**
 * 部门管理 业务层处理（树组装照抄 SysMenuServiceImpl 组树模式；ancestors 服务端维护）
 *
 * 安全语义：
 * 1. 单条资源查询后 {@link TenantGuard#assertOwned(Long)}（非超管跨租户 → 404，§5.7-3）；
 * 2. 写操作租户归属服务端写入：非超管强制会话租户；超管显式指定或视角租户；编辑锁定既有归属；
 * 3. 上级部门禁选自身/子孙（ancestors 判定 + 前端 D3 exclude 双保障）。
 *
 * @author qiluo
 */
@Service
public class SysDeptServiceImpl implements ISysDeptService
{
    @Autowired
    private SysDeptMapper deptMapper;

    @Autowired
    private SysUserMapper userMapper;

    /**
     * 查询部门列表
     */
    @Override
    public List<SysDept> selectDeptList(SysDept dept)
    {
        return deptMapper.selectDeptList(dept);
    }

    /**
     * 按ID查询部门（含归属守卫）
     */
    @Override
    public SysDept selectDeptById(Long deptId)
    {
        SysDept dept = deptMapper.selectDeptById(deptId);
        if (StringUtils.isNotNull(dept))
        {
            TenantGuard.assertOwned(dept.getTenantId());
        }
        return dept;
    }

    /**
     * 新增部门
     */
    @Override
    public int insertDept(SysDept dept)
    {
        Long tenantId = resolveWriteTenantId(dept.getTenantId());
        dept.setTenantId(tenantId);
        assertDeptNameAvailable(dept, tenantId);
        SysDept parent = validateParentForInsert(dept, tenantId);
        fillAncestors(dept, parent);
        validateLeader(dept.getLeaderUserId(), tenantId);
        normalizeDept(dept);
        return deptMapper.insertDept(dept);
    }

    /**
     * 编辑部门（禁改归属租户；上级禁选自身/子孙；父级变更时同步修正子孙祖级列表）
     */
    @Override
    public int updateDept(SysDept dept)
    {
        SysDept existing = deptMapper.selectDeptById(dept.getDeptId());
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        TenantGuard.assertOwned(existing.getTenantId());
        // 编辑禁改归属租户：服务端锁定既有归属（US-21 AC4），客户端传值一律忽略
        Long tenantId = existing.getTenantId();
        dept.setTenantId(tenantId);
        assertDeptNameAvailable(dept, tenantId);
        if (dept.getParentId() == null)
        {
            throw new ServiceException("上级部门不能为空");
        }
        if (dept.getParentId().equals(dept.getDeptId()))
        {
            throw new ServiceException("上级部门不能选择自身或下级");
        }
        if (dept.getParentId().longValue() != 0L)
        {
            SysDept newParent = deptMapper.selectDeptById(dept.getParentId());
            if (newParent == null || !tenantId.equals(newParent.getTenantId()))
            {
                throw new ServiceException("上级部门已失效，请刷新后重试");
            }
            if (isDescendant(newParent, dept.getDeptId()))
            {
                throw new ServiceException("上级部门不能选择自身或下级");
            }
            String parentAncestors = StringUtils.isNotEmpty(newParent.getAncestors()) ? newParent.getAncestors() : "0";
            String newAncestors = parentAncestors + "," + newParent.getDeptId();
            String oldAncestors = existing.getAncestors();
            dept.setAncestors(newAncestors);
            if (StringUtils.isNotEmpty(oldAncestors) && !oldAncestors.equals(newAncestors))
            {
                deptMapper.updateDeptChildren(dept.getDeptId(), newAncestors, oldAncestors);
            }
        }
        else
        {
            dept.setAncestors("0");
        }
        validateLeader(dept.getLeaderUserId(), tenantId);
        normalizeDept(dept);
        return deptMapper.updateDept(dept);
    }

    /**
     * 修改部门状态
     */
    @Override
    public int changeDeptStatus(SysDept dept)
    {
        if (dept.getDeptId() == null)
        {
            throw new ServiceException("部门ID不能为空");
        }
        SysDept existing = deptMapper.selectDeptById(dept.getDeptId());
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        TenantGuard.assertOwned(existing.getTenantId());
        return deptMapper.updateDeptStatus(dept);
    }

    /**
     * 删除部门（删除守卫齐全）
     */
    @Override
    public int deleteDeptById(Long deptId)
    {
        SysDept existing = deptMapper.selectDeptById(deptId);
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        TenantGuard.assertOwned(existing.getTenantId());
        int childCount = deptMapper.hasChildByDeptId(deptId);
        if (childCount > 0)
        {
            throw new ServiceException("存在 " + childCount + " 个子部门，请先处理");
        }
        int userCount = deptMapper.countDeptUsers(deptId);
        if (userCount > 0)
        {
            throw new ServiceException("该部门下存在 " + userCount + " 个用户，请先转移用户");
        }
        return deptMapper.deleteDeptById(deptId);
    }

    /**
     * 构建前端下拉树（泛化 TreeOption）
     */
    @Override
    public List<TreeOption> buildDeptTreeSelect(List<SysDept> depts)
    {
        List<SysDept> deptTrees = buildDeptTree(depts);
        List<TreeOption> options = new ArrayList<TreeOption>(deptTrees.size());
        for (SysDept dept : deptTrees)
        {
            options.add(toTreeOption(dept));
        }
        return options;
    }

    /**
     * 组树（SysMenuServiceImpl.buildMenuTree 同款： parentId 不在集合内的节点为顶级）
     */
    private List<SysDept> buildDeptTree(List<SysDept> depts)
    {
        List<SysDept> returnList = new ArrayList<SysDept>();
        List<Long> tempList = depts.stream().map(SysDept::getDeptId).collect(Collectors.toList());
        for (SysDept dept : depts)
        {
            if (!tempList.contains(dept.getParentId()))
            {
                recursionFn(depts, dept);
                returnList.add(dept);
            }
        }
        if (returnList.isEmpty())
        {
            returnList = depts;
        }
        return returnList;
    }

    /**
     * 递归列表（SysMenuServiceImpl.recursionFn 同款）
     */
    private void recursionFn(List<SysDept> list, SysDept t)
    {
        List<SysDept> childList = getChildList(list, t);
        t.setChildren(childList);
        for (SysDept tChild : childList)
        {
            if (hasChild(list, tChild))
            {
                recursionFn(list, tChild);
            }
        }
    }

    /**
     * 得到子节点列表
     */
    private List<SysDept> getChildList(List<SysDept> list, SysDept t)
    {
        List<SysDept> tlist = new ArrayList<SysDept>();
        for (SysDept n : list)
        {
            if (n.getParentId() != null && t.getDeptId() != null && n.getParentId().longValue() == t.getDeptId().longValue())
            {
                tlist.add(n);
            }
        }
        return tlist;
    }

    /**
     * 判断是否有子节点
     */
    private boolean hasChild(List<SysDept> list, SysDept t)
    {
        return !getChildList(list, t).isEmpty();
    }

    /**
     * SysDept → TreeOption 递归转换
     */
    private TreeOption toTreeOption(SysDept dept)
    {
        TreeOption option = new TreeOption(dept.getDeptId(), dept.getDeptName(), dept.getStatus());
        List<SysDept> children = dept.getChildren();
        if (children != null && !children.isEmpty())
        {
            List<TreeOption> childOptions = new ArrayList<TreeOption>(children.size());
            for (SysDept child : children)
            {
                childOptions.add(toTreeOption(child));
            }
            option.setChildren(childOptions);
        }
        return option;
    }

    /**
     * 新增时的父部门校验（父不存在/跨租户/停用 → 统一失效提示，防并发删除与跨租户伪造）
     */
    private SysDept validateParentForInsert(SysDept dept, Long tenantId)
    {
        if (dept.getParentId() == null)
        {
            throw new ServiceException("上级部门不能为空");
        }
        if (dept.getParentId().longValue() == 0L)
        {
            return null;
        }
        SysDept parent = deptMapper.selectDeptById(dept.getParentId());
        if (parent == null || !tenantId.equals(parent.getTenantId()) || !"0".equals(parent.getStatus()))
        {
            throw new ServiceException("上级部门已失效，请刷新后重试");
        }
        return parent;
    }

    /**
     * 依据父部门计算祖级列表
     */
    private void fillAncestors(SysDept dept, SysDept parent)
    {
        if (parent == null)
        {
            dept.setAncestors("0");
        }
        else
        {
            String parentAncestors = StringUtils.isNotEmpty(parent.getAncestors()) ? parent.getAncestors() : "0";
            dept.setAncestors(parentAncestors + "," + parent.getDeptId());
        }
    }

    /**
     * 目标父部门是否为自身子孙（ancestors 祖级链判定）
     */
    private boolean isDescendant(SysDept newParent, Long deptId)
    {
        String ancestors = newParent.getAncestors();
        if (StringUtils.isEmpty(ancestors))
        {
            return false;
        }
        return Arrays.asList(ancestors.split(",")).contains(String.valueOf(deptId));
    }

    /**
     * 部门名称同租户唯一（新增/编辑共用：编辑按 deptId 排除自身）
     */
    private void assertDeptNameAvailable(SysDept dept, Long tenantId)
    {
        if (StringUtils.isEmpty(dept.getDeptName()))
        {
            throw new ServiceException("部门名称不能为空");
        }
        if (dept.getDeptName().length() > 50)
        {
            throw new ServiceException("部门名称长度不能超过50个字符");
        }
        SysDept info = deptMapper.checkDeptNameUnique(dept.getDeptName(), tenantId);
        if (StringUtils.isNotNull(info) && !info.getDeptId().equals(dept.getDeptId()))
        {
            throw new ServiceException("部门名称已存在");
        }
    }

    /**
     * 负责人归属校验（选择器候选为本租户用户，防跨租户伪造）
     */
    private void validateLeader(Long leaderUserId, Long tenantId)
    {
        if (leaderUserId == null)
        {
            return;
        }
        SysUser leader = userMapper.selectUserById(leaderUserId);
        if (leader == null || !"0".equals(leader.getStatus()) || !"0".equals(leader.getDelFlag())
                || !tenantId.equals(leader.getTenantId()))
        {
            throw new ServiceException("负责人状态已变更，请重新选择");
        }
    }

    /**
     * 写操作租户归属解析：非超管强制会话租户；超管显式指定优先，未指定取视角租户（全量视角 fail-closed）
     */
    private Long resolveWriteTenantId(Long requestTenantId)
    {
        if (!SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            return SecurityUtils.getLoginUser().getTenantId();
        }
        if (requestTenantId != null)
        {
            return requestTenantId;
        }
        return TenantContext.getRequiredTenantId();
    }

    /**
     * 状态/排序默认值
     */
    private void normalizeDept(SysDept dept)
    {
        if (StringUtils.isEmpty(dept.getStatus()))
        {
            dept.setStatus("0");
        }
        if (dept.getOrderNum() == null)
        {
            dept.setOrderNum(0);
        }
    }
}
