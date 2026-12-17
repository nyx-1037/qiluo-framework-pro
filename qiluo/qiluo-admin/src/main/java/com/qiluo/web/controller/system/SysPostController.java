package com.qiluo.web.controller.system;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.qiluo.common.annotation.Log;
import com.qiluo.common.core.controller.BaseController;
import com.qiluo.common.core.domain.AjaxResult;
import com.qiluo.common.core.domain.vo.OptionItem;
import com.qiluo.common.core.page.TableDataInfo;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.system.domain.SysPost;
import com.qiluo.system.service.ISysPostService;

/**
 * 岗位管理（平铺分页，02 契约 §5.3 P1-P7）
 *
 * 安全语义（§5.7 防伪造总则）：非超管的 query/body tenantId 一律忽略并以会话租户覆盖；
 * 单条资源归属守卫在 Service 层（TenantGuard），跨租户 → 404。
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/system/post")
public class SysPostController extends BaseController
{
    @Autowired
    private ISysPostService postService;

    /**
     * P1 查询岗位列表（分页）
     */
    @PreAuthorize("@ss.hasPermi('system:post:list')")
    @GetMapping("/list")
    public TableDataInfo list(SysPost post)
    {
        applyTenantScope(post);
        startPage();
        List<SysPost> list = postService.selectPostList(post);
        return getDataTable(list);
    }

    /**
     * P2 获取岗位详情（跨租户 → 404，ADR-08）
     */
    @PreAuthorize("@ss.hasPermi('system:post:query')")
    @GetMapping(value = "/{postId}")
    public AjaxResult getInfo(@PathVariable("postId") Long postId)
    {
        SysPost post = postService.selectPostById(postId);
        if (StringUtils.isNull(post))
        {
            throw new TenantNotFoundException("资源不存在");
        }
        return success(post);
    }

    /**
     * P3 新增岗位
     */
    @PreAuthorize("@ss.hasPermi('system:post:add')")
    @Log(title = "岗位管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysPost post)
    {
        applyTenantScope(post);
        post.setCreateBy(getUsername());
        return toAjax(postService.insertPost(post));
    }

    /**
     * P4 编辑岗位（服务端锁定归属租户）
     */
    @PreAuthorize("@ss.hasPermi('system:post:edit')")
    @Log(title = "岗位管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SysPost post)
    {
        applyTenantScope(post);
        post.setUpdateBy(getUsername());
        return toAjax(postService.updatePost(post));
    }

    /**
     * P5 岗位状态修改
     */
    @PreAuthorize("@ss.hasPermi('system:post:changeStatus')")
    @Log(title = "岗位管理", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysPost post)
    {
        post.setUpdateBy(getUsername());
        return toAjax(postService.changePostStatus(post));
    }

    /**
     * P6 删除岗位（批量，已分配用户禁删）
     */
    @PreAuthorize("@ss.hasPermi('system:post:remove')")
    @Log(title = "岗位管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{postIds}")
    public AjaxResult remove(@PathVariable Long[] postIds)
    {
        return toAjax(postService.deletePostByIds(postIds));
    }

    /**
     * P7 岗位多选下拉数据源（extra=岗位编码）
     */
    @PreAuthorize("@ss.hasPermi('system:post:query')")
    @GetMapping("/optionselect")
    public AjaxResult optionselect(SysPost post)
    {
        applyTenantScope(post);
        List<SysPost> posts = postService.selectPostList(post);
        List<OptionItem> options = new ArrayList<OptionItem>(posts.size());
        for (SysPost p : posts)
        {
            options.add(new OptionItem(p.getPostId(), p.getPostName(), p.getPostCode()));
        }
        return success(options);
    }

    /**
     * 防伪造（§5.7-1）：非超管的 tenantId 参数一律忽略，以会话租户覆盖
     */
    private void applyTenantScope(SysPost post)
    {
        if (!SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            post.setTenantId(SecurityUtils.getLoginUser().getTenantId());
        }
    }
}
