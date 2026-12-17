package com.qiluo.system.service;

import java.util.List;
import com.qiluo.system.domain.SysPost;

/**
 * 岗位管理 服务层（02 契约 §5.3 P1-P7）
 *
 * 安全语义：单条资源查询内置 TenantGuard 归属守卫；写操作租户归属由服务端写入，客户端传值一律忽略。
 *
 * @author qiluo
 */
public interface ISysPostService
{
    /**
     * 查询岗位列表（筛选 postName/postCode/status/tenantId）
     *
     * @param post 岗位筛选条件
     * @return 岗位集合
     */
    public List<SysPost> selectPostList(SysPost post);

    /**
     * 按ID查询岗位（内置归属守卫：非超管跨租户 → TenantNotFoundException → 404）
     *
     * @param postId 岗位ID
     * @return 岗位（不存在返回 null）
     */
    public SysPost selectPostById(Long postId);

    /**
     * 新增岗位（同租户编码唯一："岗位编码已存在"；名称唯一："岗位名称已存在"）
     *
     * @param post 岗位
     * @return 影响行数
     */
    public int insertPost(SysPost post);

    /**
     * 编辑岗位（禁改归属租户）
     *
     * @param post 岗位
     * @return 影响行数
     */
    public int updatePost(SysPost post);

    /**
     * 修改岗位状态（内置归属守卫）
     *
     * @param post 携带 postId + status
     * @return 影响行数
     */
    public int changePostStatus(SysPost post);

    /**
     * 批量删除岗位（删除守卫：已分配用户 → "该岗位已分配给 N 个用户"）
     *
     * @param postIds 岗位ID组
     * @return 影响行数
     */
    public int deletePostByIds(Long[] postIds);

    /**
     * 查询用户已绑定的岗位ID集合（U2 详情回显 postIds）
     *
     * @param userId 用户ID
     * @return 岗位ID集合
     */
    public List<Long> selectPostIdsByUserId(Long userId);
}
