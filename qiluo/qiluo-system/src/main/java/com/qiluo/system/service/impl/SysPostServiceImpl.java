package com.qiluo.system.service.impl;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.qiluo.common.core.tenant.TenantContext;
import com.qiluo.common.core.tenant.TenantGuard;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.domain.SysPost;
import com.qiluo.system.mapper.SysPostMapper;
import com.qiluo.system.mapper.SysUserPostMapper;
import com.qiluo.system.service.ISysPostService;

/**
 * 岗位管理 业务层处理
 *
 * 安全语义：与 SysDeptServiceImpl 一致——单条查询 TenantGuard 守卫、写操作服务端写入租户归属、
 * 编辑锁定既有归属（客户端传值一律忽略）。
 *
 * @author qiluo
 */
@Service
public class SysPostServiceImpl implements ISysPostService
{
    /** 岗位编码格式：字母开头，仅含字母、数字、下划线 */
    private static final String POST_CODE_PATTERN = "^[a-zA-Z][a-zA-Z0-9_]*$";

    @Autowired
    private SysPostMapper postMapper;

    @Autowired
    private SysUserPostMapper userPostMapper;

    /**
     * 查询岗位列表
     */
    @Override
    public List<SysPost> selectPostList(SysPost post)
    {
        return postMapper.selectPostList(post);
    }

    /**
     * 按ID查询岗位（含归属守卫）
     */
    @Override
    public SysPost selectPostById(Long postId)
    {
        SysPost post = postMapper.selectPostById(postId);
        if (StringUtils.isNotNull(post))
        {
            TenantGuard.assertOwned(post.getTenantId());
        }
        return post;
    }

    /**
     * 新增岗位
     */
    @Override
    public int insertPost(SysPost post)
    {
        Long tenantId = resolveWriteTenantId(post.getTenantId());
        post.setTenantId(tenantId);
        validatePost(post);
        assertPostAvailable(post, tenantId);
        normalizePost(post);
        return postMapper.insertPost(post);
    }

    /**
     * 编辑岗位（禁改归属租户）
     */
    @Override
    public int updatePost(SysPost post)
    {
        SysPost existing = postMapper.selectPostById(post.getPostId());
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        TenantGuard.assertOwned(existing.getTenantId());
        // 编辑禁改归属租户：服务端锁定既有归属，客户端传值一律忽略
        Long tenantId = existing.getTenantId();
        post.setTenantId(tenantId);
        validatePost(post);
        assertPostAvailable(post, tenantId);
        normalizePost(post);
        return postMapper.updatePost(post);
    }

    /**
     * 修改岗位状态
     */
    @Override
    public int changePostStatus(SysPost post)
    {
        if (post.getPostId() == null)
        {
            throw new ServiceException("岗位ID不能为空");
        }
        SysPost existing = postMapper.selectPostById(post.getPostId());
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        TenantGuard.assertOwned(existing.getTenantId());
        return postMapper.updatePostStatus(post);
    }

    /**
     * 批量删除岗位（删除守卫：已分配用户禁删）
     */
    @Override
    public int deletePostByIds(Long[] postIds)
    {
        for (Long postId : postIds)
        {
            SysPost existing = postMapper.selectPostById(postId);
            if (existing == null)
            {
                continue;
            }
            TenantGuard.assertOwned(existing.getTenantId());
            int userCount = postMapper.countPostUsers(postId);
            if (userCount > 0)
            {
                throw new ServiceException("该岗位已分配给 " + userCount + " 个用户");
            }
        }
        return postMapper.deletePostByIds(postIds);
    }

    /**
     * 查询用户已绑定的岗位ID集合
     */
    @Override
    public List<Long> selectPostIdsByUserId(Long userId)
    {
        return userPostMapper.selectPostIdsByUserId(userId);
    }

    /**
     * 基础字段校验（§3.3：编码格式/名称，填则校验）
     */
    private void validatePost(SysPost post)
    {
        if (StringUtils.isEmpty(post.getPostCode()))
        {
            throw new ServiceException("岗位编码不能为空");
        }
        if (!post.getPostCode().matches(POST_CODE_PATTERN))
        {
            throw new ServiceException("岗位编码格式不正确，需字母开头且仅含字母、数字、下划线");
        }
        if (post.getPostCode().length() > 64)
        {
            throw new ServiceException("岗位编码长度不能超过64个字符");
        }
        if (StringUtils.isEmpty(post.getPostName()))
        {
            throw new ServiceException("岗位名称不能为空");
        }
        if (post.getPostName().length() > 50)
        {
            throw new ServiceException("岗位名称长度不能超过50个字符");
        }
    }

    /**
     * 编码/名称同租户唯一（新增/编辑共用：编辑按 postId 排除自身）
     */
    private void assertPostAvailable(SysPost post, Long tenantId)
    {
        SysPost codeInfo = postMapper.checkPostCodeUnique(post.getPostCode(), tenantId);
        if (StringUtils.isNotNull(codeInfo) && !codeInfo.getPostId().equals(post.getPostId()))
        {
            throw new ServiceException("岗位编码已存在");
        }
        SysPost nameInfo = postMapper.checkPostNameUnique(post.getPostName(), tenantId);
        if (StringUtils.isNotNull(nameInfo) && !nameInfo.getPostId().equals(post.getPostId()))
        {
            throw new ServiceException("岗位名称已存在");
        }
    }

    /**
     * 写操作租户归属解析（与 SysDeptServiceImpl 同款）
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
    private void normalizePost(SysPost post)
    {
        if (StringUtils.isEmpty(post.getStatus()))
        {
            post.setStatus("0");
        }
        if (post.getOrderNum() == null)
        {
            post.setOrderNum(0);
        }
    }
}
