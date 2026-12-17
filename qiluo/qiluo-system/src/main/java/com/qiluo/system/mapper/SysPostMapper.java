package com.qiluo.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.qiluo.system.domain.SysPost;

/**
 * 岗位管理 数据层（sys_post：租户内平铺，租户隔离表）
 *
 * @author qiluo
 */
public interface SysPostMapper
{
    /**
     * 查询岗位列表（筛选 postName/postCode/status/tenantId）
     *
     * @param post 岗位筛选条件
     * @return 岗位集合
     */
    public List<SysPost> selectPostList(SysPost post);

    /**
     * 按ID查询岗位
     *
     * @param postId 岗位ID
     * @return 岗位（不存在返回 null）
     */
    public SysPost selectPostById(Long postId);

    /**
     * 校验岗位编码是否唯一（同租户内）
     *
     * @param postCode 岗位编码
     * @param tenantId 租户ID
     * @return 命中的岗位（唯一冲突判定：非空且 postId 不同）
     */
    public SysPost checkPostCodeUnique(@Param("postCode") String postCode, @Param("tenantId") Long tenantId);

    /**
     * 校验岗位名称是否唯一（同租户内）
     *
     * @param postName 岗位名称
     * @param tenantId 租户ID
     * @return 命中的岗位（唯一冲突判定：非空且 postId 不同）
     */
    public SysPost checkPostNameUnique(@Param("postName") String postName, @Param("tenantId") Long tenantId);

    /**
     * 统计岗位已分配用户数（del_flag='0' 口径，删除守卫 P6）
     *
     * @param postId 岗位ID
     * @return 用户数
     */
    public int countPostUsers(Long postId);

    /**
     * 新增岗位
     *
     * @param post 岗位
     * @return 影响行数
     */
    public int insertPost(SysPost post);

    /**
     * 编辑岗位
     *
     * @param post 岗位
     * @return 影响行数
     */
    public int updatePost(SysPost post);

    /**
     * 修改岗位状态（仅 status/update_by/update_time）
     *
     * @param post 携带 postId + status
     * @return 影响行数
     */
    public int updatePostStatus(SysPost post);

    /**
     * 批量删除岗位（物理删除）
     *
     * @param postIds 岗位ID组
     * @return 影响行数
     */
    public int deletePostByIds(Long[] postIds);
}
