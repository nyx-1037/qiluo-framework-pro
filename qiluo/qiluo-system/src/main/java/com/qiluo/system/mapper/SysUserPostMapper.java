package com.qiluo.system.mapper;

import java.util.List;
import com.qiluo.system.domain.SysUserPost;

/**
 * 用户和岗位关联 数据层（sys_user_post：联合主键，非隔离表，按 user_id/post_id 全局唯一键关联）
 *
 * @author qiluo
 */
public interface SysUserPostMapper
{
    /**
     * 通过用户ID删除用户与岗位关联（全量替换授权的前置清理）
     *
     * @param userId 用户ID
     * @return 影响行数
     */
    public int deleteUserPostByUserId(Long userId);

    /**
     * 批量新增用户与岗位关联
     *
     * @param list 关联集合
     * @return 影响行数
     */
    public int batchUserPost(List<SysUserPost> list);

    /**
     * 查询用户已绑定的岗位ID集合（U2 详情回显 postIds）
     *
     * @param userId 用户ID
     * @return 岗位ID集合
     */
    public List<Long> selectPostIdsByUserId(Long userId);
}
