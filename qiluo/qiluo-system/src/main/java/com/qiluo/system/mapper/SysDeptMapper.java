package com.qiluo.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.qiluo.system.domain.SysDept;

/**
 * 部门管理 数据层（sys_dept：租户内 parent_id 树，租户隔离表）
 *
 * @author qiluo
 */
public interface SysDeptMapper
{
    /**
     * 查询部门列表（树平铺；筛选 deptName/status/tenantId）
     *
     * @param dept 部门筛选条件
     * @return 部门集合（行含 leaderName）
     */
    public List<SysDept> selectDeptList(SysDept dept);

    /**
     * 按ID查询部门
     *
     * @param deptId 部门ID
     * @return 部门（不存在返回 null）
     */
    public SysDept selectDeptById(Long deptId);

    /**
     * 校验部门名称是否唯一（同租户内）
     *
     * @param deptName 部门名称
     * @param tenantId 租户ID
     * @return 命中的部门（唯一冲突判定：非空且 deptId 不同）
     */
    public SysDept checkDeptNameUnique(@Param("deptName") String deptName, @Param("tenantId") Long tenantId);

    /**
     * 按名称精确查询本租户部门（用户导入解析用：US-31 AC3 部门名称 → deptId）
     *
     * @param deptName 部门名称（精确匹配）
     * @param tenantId 租户ID
     * @return 命中部门集合（重名返回全部行，唯一性判定由调用方完成）
     */
    public List<SysDept> selectDeptByName(@Param("deptName") String deptName, @Param("tenantId") Long tenantId);

    /**
     * 统计子部门数（删除守卫 D7-AC1）
     *
     * @param deptId 部门ID
     * @return 子部门数
     */
    public int hasChildByDeptId(Long deptId);

    /**
     * 统计部门下用户数（del_flag='0' 口径，删除守卫 D7-AC2）
     *
     * @param deptId 部门ID
     * @return 用户数
     */
    public int countDeptUsers(Long deptId);

    /**
     * 新增部门
     *
     * @param dept 部门
     * @return 影响行数
     */
    public int insertDept(SysDept dept);

    /**
     * 编辑部门
     *
     * @param dept 部门
     * @return 影响行数
     */
    public int updateDept(SysDept dept);

    /**
     * 修改部门状态（仅 status/update_by/update_time）
     *
     * @param dept 携带 deptId + status
     * @return 影响行数
     */
    public int updateDeptStatus(SysDept dept);

    /**
     * 同步修正子孙部门祖级列表（父级变更时，RuoYi replace+find_in_set 同款）
     *
     * @param deptId 部门ID
     * @param newAncestors 新祖级列表
     * @param oldAncestors 旧祖级列表
     * @return 影响行数
     */
    public int updateDeptChildren(@Param("deptId") Long deptId, @Param("newAncestors") String newAncestors, @Param("oldAncestors") String oldAncestors);

    /**
     * 删除部门（物理删除，sys_dept 无 del_flag 列）
     *
     * @param deptId 部门ID
     * @return 影响行数
     */
    public int deleteDeptById(Long deptId);
}
