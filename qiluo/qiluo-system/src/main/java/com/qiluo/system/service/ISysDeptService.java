package com.qiluo.system.service;

import java.util.List;
import com.qiluo.common.core.domain.vo.TreeOption;
import com.qiluo.system.domain.SysDept;

/**
 * 部门管理 服务层（02 契约 §5.2 D1-D9）
 *
 * 安全语义：单条资源查询内置 {@link TenantGuard}（TenantGuard.assertOwned）归属守卫；
 * 写操作租户归属由服务端写入（非超管强制会话租户，超管编辑锁定既有归属），客户端传值一律忽略。
 *
 * @author qiluo
 */
public interface ISysDeptService
{
    /**
     * 查询部门列表（树平铺；筛选 deptName/status/tenantId，租户面由隔离拦截器与显式条件共同收敛）
     *
     * @param dept 部门筛选条件
     * @return 部门集合（行含 leaderName）
     */
    public List<SysDept> selectDeptList(SysDept dept);

    /**
     * 按ID查询部门（内置归属守卫：非超管跨租户 → TenantNotFoundException → 404）
     *
     * @param deptId 部门ID
     * @return 部门（不存在返回 null）
     */
    public SysDept selectDeptById(Long deptId);

    /**
     * 新增部门（同租户名称唯一："部门名称已存在"；父部门失效："上级部门已失效，请刷新后重试"）
     *
     * @param dept 部门
     * @return 影响行数
     */
    public int insertDept(SysDept dept);

    /**
     * 编辑部门（禁改归属租户；上级禁选自身/子孙："上级部门不能选择自身或下级"；同步修正子孙祖级列表）
     *
     * @param dept 部门
     * @return 影响行数
     */
    public int updateDept(SysDept dept);

    /**
     * 修改部门状态（内置归属守卫）
     *
     * @param dept 携带 deptId + status
     * @return 影响行数
     */
    public int changeDeptStatus(SysDept dept);

    /**
     * 删除部门（删除守卫：存在子部门 → "存在 N 个子部门，请先处理"；存在用户 → "该部门下存在 N 个用户，请先转移用户"）
     *
     * @param deptId 部门ID
     * @return 影响行数
     */
    public int deleteDeptById(Long deptId);

    /**
     * 构建前端下拉树（泛化 TreeOption{id,label,status,children}，02 §3.6）
     *
     * @param depts 部门平铺集合
     * @return 树选择集合
     */
    public List<TreeOption> buildDeptTreeSelect(List<SysDept> depts);
}
