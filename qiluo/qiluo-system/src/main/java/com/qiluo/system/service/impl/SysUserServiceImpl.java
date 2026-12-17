package com.qiluo.system.service.impl;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import com.qiluo.common.constant.Constants;
import com.qiluo.common.constant.UserConstants;
import com.qiluo.common.core.domain.entity.SysRole;
import com.qiluo.common.core.domain.entity.SysUser;
import com.qiluo.common.core.tenant.TenantContext;
import com.qiluo.common.core.tenant.TenantGuard;
import com.qiluo.common.core.tenant.TenantNotFoundException;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.common.utils.StringUtils;
import com.qiluo.common.utils.bean.BeanValidators;
import com.qiluo.system.domain.SysDept;
import com.qiluo.system.domain.SysPost;
import com.qiluo.system.domain.SysServiceModule;
import com.qiluo.system.domain.SysUserModule;
import com.qiluo.system.domain.SysUserPost;
import com.qiluo.system.domain.SysUserRole;
import com.qiluo.system.mapper.SysDeptMapper;
import com.qiluo.system.mapper.SysPostMapper;
import com.qiluo.system.mapper.SysRoleMapper;
import com.qiluo.system.mapper.SysTenantMapper;
import com.qiluo.system.mapper.SysUserMapper;
import com.qiluo.system.mapper.SysUserModuleMapper;
import com.qiluo.system.mapper.SysUserPostMapper;
import com.qiluo.system.mapper.SysUserRoleMapper;
import com.qiluo.system.service.ISysConfigService;
import com.qiluo.system.service.ISysServiceModuleService;
import com.qiluo.system.service.ISysUserService;

/**
 * 用户 业务层处理
 * 
 * @author qiluo
 */
@Service
public class SysUserServiceImpl implements ISysUserService
{
    private static final Logger log = LoggerFactory.getLogger(SysUserServiceImpl.class);

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private SysRoleMapper roleMapper;

    @Autowired
    private SysUserRoleMapper userRoleMapper;

    @Autowired
    private SysUserModuleMapper userModuleMapper;

    @Autowired
    private SysDeptMapper deptMapper;

    @Autowired
    private SysPostMapper postMapper;

    @Autowired
    private SysUserPostMapper userPostMapper;

    @Autowired
    private SysTenantMapper tenantMapper;

    @Autowired
    private ISysServiceModuleService moduleService;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    protected Validator validator;

    /**
     * 根据条件分页查询用户列表
     * 
     * @param user 用户信息
     * @return 用户信息集合信息
     */
    @Override
    public List<SysUser> selectUserList(SysUser user)
    {
        return userMapper.selectUserList(user);
    }

    /**
     * 根据条件分页查询已分配用户角色列表
     * 
     * @param user 用户信息
     * @return 用户信息集合信息
     */
    @Override
    public List<SysUser> selectAllocatedList(SysUser user)
    {
        return userMapper.selectAllocatedList(user);
    }

    /**
     * 根据条件分页查询未分配用户角色列表
     * 
     * @param user 用户信息
     * @return 用户信息集合信息
     */
    @Override
    public List<SysUser> selectUnallocatedList(SysUser user)
    {
        return userMapper.selectUnallocatedList(user);
    }

    /**
     * 通过用户名查询用户
     * 
     * @param userName 用户名
     * @return 用户对象信息
     */
    @Override
    public SysUser selectUserByUserName(String userName)
    {
        return userMapper.selectUserByUserName(userName);
    }

    /**
     * 通过用户ID查询用户
     *
     * @param userId 用户ID
     * @return 用户对象信息
     */
    @Override
    public SysUser selectUserById(Long userId)
    {
        return userMapper.selectUserById(userId);
    }

    /**
     * 选择器查询用户候选（U6 用户下拉/T8 管理员候选共用；语句收敛于 SysTenantMapper——SysUserMapper 接口不在本任务写入范围）
     *
     * @param user 查询条件
     * @return 用户集合（仅含基础列）
     */
    @Override
    public List<SysUser> selectUserOptionList(SysUser user)
    {
        return tenantMapper.selectUserOptionList(user);
    }

    /**
     * 查询某租户持有 company_admin 角色的用户ID集合
     *
     * @param tenantId 租户ID
     * @return 用户ID集合
     */
    @Override
    public List<Long> selectCompanyAdminUserIds(Long tenantId)
    {
        return tenantMapper.selectCompanyAdminUserIds(tenantId, Constants.COMPANY_ADMIN_ROLE_KEY);
    }

    /**
     * 查询用户所属角色组
     * 
     * @param userName 用户名
     * @return 结果
     */
    @Override
    public String selectUserRoleGroup(String userName)
    {
        List<SysRole> list = roleMapper.selectRolesByUserName(userName);
        if (CollectionUtils.isEmpty(list))
        {
            return StringUtils.EMPTY;
        }
        return list.stream().map(SysRole::getRoleName).collect(Collectors.joining(","));
    }

    /**
     * 校验用户名称是否唯一
     * 
     * @param user 用户信息
     * @return 结果
     */
    @Override
    public boolean checkUserNameUnique(SysUser user)
    {
        Long userId = StringUtils.isNull(user.getUserId()) ? -1L : user.getUserId();
        SysUser info = userMapper.checkUserNameUnique(user.getUserName());
        if (StringUtils.isNotNull(info) && info.getUserId().longValue() != userId.longValue())
        {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    /**
     * 校验手机号码是否唯一
     *
     * @param user 用户信息
     * @return
     */
    @Override
    public boolean checkPhoneUnique(SysUser user)
    {
        Long userId = StringUtils.isNull(user.getUserId()) ? -1L : user.getUserId();
        SysUser info = userMapper.checkPhoneUnique(user.getPhonenumber());
        if (StringUtils.isNotNull(info) && info.getUserId().longValue() != userId.longValue())
        {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    /**
     * 校验email是否唯一
     *
     * @param user 用户信息
     * @return
     */
    @Override
    public boolean checkEmailUnique(SysUser user)
    {
        Long userId = StringUtils.isNull(user.getUserId()) ? -1L : user.getUserId();
        SysUser info = userMapper.checkEmailUnique(user.getEmail());
        if (StringUtils.isNotNull(info) && info.getUserId().longValue() != userId.longValue())
        {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    /**
     * 校验用户是否允许操作
     * 
     * @param user 用户信息
     */
    @Override
    public void checkUserAllowed(SysUser user)
    {
        if (StringUtils.isNotNull(user.getUserId()) && user.isAdmin())
        {
            throw new ServiceException("不允许操作超级管理员用户");
        }
    }

    /**
     * 新增保存用户信息
     * 
     * @param user 用户信息
     * @return 结果
     */
    @Override
    @Transactional
    public int insertUser(SysUser user)
    {
        // 防提权（US-19 AC2）：非超管禁止绑定超管角色
        checkRoleAssignAllowed(user.getRoleIds());
        // 租户归属：非超管强制会话租户（US-19 AC3/US-21 AC2），超管可显式指定、视角租户兜底
        applyTenantScope(user);
        // 部门/岗位归属校验（与用户租户一致且状态正常，US-12 AC5）
        checkDeptPostAffiliation(user);
        // 新增用户信息
        int rows = userMapper.insertUser(user);
        // 新增用户与角色管理
        insertUserRole(user);
        // 新增用户与岗位关联（postIds 落 sys_user_post）
        insertUserPost(user);
        // 新增用户与服务模块开通记录（管理员预授权）
        insertUserModule(user);
        return rows;
    }

    /**
     * 注册用户信息（仅插入 sys_user 单表，不挂角色；角色由管理员后续分配）
     *
     * @param user 用户信息
     * @return 结果
     */
    @Override
    public int registerUser(SysUser user)
    {
        return userMapper.insertUser(user);
    }

    /**
     * 修改保存用户信息
     * 
     * @param user 用户信息
     * @return 结果
     */
    @Override
    @Transactional
    public int updateUser(SysUser user)
    {
        // 防提权（US-19 AC2）：非超管禁止绑定超管角色
        checkRoleAssignAllowed(user.getRoleIds());
        Long userId = user.getUserId();
        // 单条资源归属守卫（§5.7-3）：目标用户跨租户/不存在 → 404
        SysUser existing = userMapper.selectUserById(userId);
        if (existing == null)
        {
            throw new TenantNotFoundException("资源不存在");
        }
        TenantGuard.assertOwned(existing.getTenantId());
        // 编辑禁改 tenant_id：归属变更不在 V1 范围，服务端以既有归属覆盖请求值（U4/US-17）
        user.setTenantId(existing.getTenantId());
        // 部门/岗位归属校验（基于既有租户）
        checkDeptPostAffiliation(user);
        // 删除用户与角色关联
        userRoleMapper.deleteUserRoleByUserId(userId);
        // 新增用户与角色管理
        insertUserRole(user);
        // 同步服务模块开通记录（moduleIds 为 null 时保持既有授权不动）
        if (user.getModuleIds() != null)
        {
            userModuleMapper.deleteUserModuleByUserId(userId);
            insertUserModule(user);
        }
        // 同步岗位关联（postIds 为 null 时保持既有授权不动；非空即全量替换）
        if (user.getPostIds() != null)
        {
            userPostMapper.deleteUserPostByUserId(userId);
            insertUserPost(user);
        }
        return userMapper.updateUser(user);
    }

    /**
     * 用户授权角色
     * 
     * @param userId 用户ID
     * @param roleIds 角色组
     */
    @Override
    @Transactional
    public void insertUserAuth(Long userId, Long[] roleIds)
    {
        // 防提权（US-19 AC2）：Controller PUT /authRole 入口经本方法统一守卫
        checkRoleAssignAllowed(roleIds);
        userRoleMapper.deleteUserRoleByUserId(userId);
        insertUserRole(userId, roleIds);
    }

    /**
     * 用户授权服务模块（管理员操作，全量同步，开通方式记为管理员授权）
     * 
     * @param userId 用户ID
     * @param moduleIds 模块组（空数组表示清空授权）
     */
    @Override
    @Transactional
    public void insertUserAuthModules(Long userId, Long[] moduleIds)
    {
        userModuleMapper.deleteUserModuleByUserId(userId);
        if (StringUtils.isNotEmpty(moduleIds))
        {
            // 过滤不存在/已停用的模块，防止写入无效开通记录
            Set<Long> validIds = moduleService.selectEnabledModules().stream()
                    .map(SysServiceModule::getModuleId).collect(Collectors.toSet());
            List<SysUserModule> list = new ArrayList<SysUserModule>(moduleIds.length);
            for (Long moduleId : moduleIds)
            {
                if (!validIds.contains(moduleId))
                {
                    continue;
                }
                SysUserModule um = new SysUserModule();
                um.setUserId(userId);
                um.setModuleId(moduleId);
                um.setOpenType("2");
                list.add(um);
            }
            if (!list.isEmpty())
            {
                userModuleMapper.batchUserModule(list);
            }
        }
    }

    /**
     * 修改用户状态
     * 
     * @param user 用户信息
     * @return 结果
     */
    @Override
    public int updateUserStatus(SysUser user)
    {
        return userMapper.updateUserStatus(user.getUserId(), user.getStatus());
    }

    /**
     * 修改用户基本信息
     * 
     * @param user 用户信息
     * @return 结果
     */
    @Override
    public int updateUserProfile(SysUser user)
    {
        return userMapper.updateUser(user);
    }

    /**
     * 修改用户头像
     * 
     * @param userId 用户ID
     * @param avatar 头像地址
     * @return 结果
     */
    @Override
    public boolean updateUserAvatar(Long userId, String avatar)
    {
        return userMapper.updateUserAvatar(userId, avatar) > 0;
    }

    /**
     * 更新用户登录信息（IP和登录时间）
     * 
     * @param userId 用户ID
     * @param loginIp 登录IP地址
     * @param loginDate 登录时间
     * @return 结果
     */
    public void updateLoginInfo(Long userId, String loginIp, Date loginDate)
    {
        userMapper.updateLoginInfo(userId, loginIp, loginDate);
    }

    /**
     * 重置用户密码
     * 
     * @param user 用户信息
     * @return 结果
     */
    @Override
    public int resetPwd(SysUser user)
    {
        return userMapper.resetUserPwd(user.getUserId(), user.getPassword());
    }

    /**
     * 重置用户密码
     * 
     * @param userId 用户ID
     * @param password 密码
     * @return 结果
     */
    @Override
    public int resetUserPwd(Long userId, String password)
    {
        return userMapper.resetUserPwd(userId, password);
    }

    /**
     * 新增用户角色信息
     * 
     * @param user 用户对象
     */
    public void insertUserRole(SysUser user)
    {
        this.insertUserRole(user.getUserId(), user.getRoleIds());
    }

    /**
     * 新增用户服务模块开通记录（moduleIds 为空时跳过）
     * 
     * @param user 用户对象
     */
    public void insertUserModule(SysUser user)
    {
        Long[] moduleIds = user.getModuleIds();
        if (StringUtils.isNotEmpty(moduleIds))
        {
            // 过滤不存在/已停用的模块，防止写入无效开通记录
            Set<Long> validIds = moduleService.selectEnabledModules().stream()
                    .map(SysServiceModule::getModuleId).collect(Collectors.toSet());
            List<SysUserModule> list = new ArrayList<SysUserModule>(moduleIds.length);
            for (Long moduleId : moduleIds)
            {
                if (!validIds.contains(moduleId))
                {
                    continue;
                }
                SysUserModule um = new SysUserModule();
                um.setUserId(user.getUserId());
                um.setModuleId(moduleId);
                um.setOpenType("2");
                list.add(um);
            }
            if (!list.isEmpty())
            {
                userModuleMapper.batchUserModule(list);
            }
        }
    }

    /**
     * 新增用户角色信息
     * 
     * @param userId 用户ID
     * @param roleIds 角色组
     */
    public void insertUserRole(Long userId, Long[] roleIds)
    {
        if (StringUtils.isNotEmpty(roleIds))
        {
            // 新增用户与角色管理
            List<SysUserRole> list = new ArrayList<SysUserRole>(roleIds.length);
            for (Long roleId : roleIds)
            {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                list.add(ur);
            }
            userRoleMapper.batchUserRole(list);
        }
    }

    /**
     * 新增用户与岗位关联（postIds 为空时跳过；照抄 insertUserRole 模式）
     *
     * @param user 用户对象
     */
    public void insertUserPost(SysUser user)
    {
        Long[] postIds = user.getPostIds();
        if (StringUtils.isNotEmpty(postIds))
        {
            List<SysUserPost> list = new ArrayList<SysUserPost>(postIds.length);
            for (Long postId : postIds)
            {
                SysUserPost userPost = new SysUserPost();
                userPost.setUserId(user.getUserId());
                userPost.setPostId(postId);
                list.add(userPost);
            }
            userPostMapper.batchUserPost(list);
        }
    }

    /**
     * 防提权守卫（US-19 AC2）：非超管提交的 roleIds 含超管角色（roleId=1，Constants.SUPER_ADMIN_ID）→ 抛
     * ServiceException（GlobalExceptionHandler 出 AjaxResult 500「不允许分配该角色」），超管不受限。
     * 角色绑定三入口共用本私有方法：insertUser / updateUser / insertUserAuth（PUT /system/user/authRole 委托至此）。
     *
     * @param roleIds 待绑定角色组
     */
    private void checkRoleAssignAllowed(Long[] roleIds)
    {
        if (SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            return;
        }
        if (roleIds != null)
        {
            for (Long roleId : roleIds)
            {
                if (Constants.SUPER_ADMIN_ID.equals(roleId))
                {
                    throw new ServiceException("不允许分配该角色");
                }
            }
        }
    }

    /**
     * 导入行部门解析（US-31 AC3）：导入模板已无「部门编号」ID 列，按本租户内部门名称精确匹配解析 deptId。
     * 名称留空 → 返回 null（保持部门可空语义）；找不到/重名 → 抛「部门不存在」进该行失败清单
     * （正常维护路径 D4/D5 已强制同租户部门名称唯一，重名仅防御存量异常数据）。
     *
     * @param deptName 导入行部门名称
     * @param tenantId 导入归属租户
     * @return deptId（可空）
     */
    private Long resolveImportDeptId(String deptName, Long tenantId)
    {
        if (StringUtils.isEmpty(deptName))
        {
            return null;
        }
        List<SysDept> matchedDepts = deptMapper.selectDeptByName(deptName, tenantId);
        if (matchedDepts == null || matchedDepts.size() != 1)
        {
            throw new ServiceException("部门不存在");
        }
        return matchedDepts.get(0).getDeptId();
    }

    /**
     * 租户归属写入规则（§5.7-1 防伪造）：非超管强制会话租户，请求中的 tenantId 一律忽略；
     * 超管可显式指定，未指定且处于视角下时默认归属视角租户（全量视角保持空 = 拦截器不注入）
     *
     * @param user 用户对象
     */
    private void applyTenantScope(SysUser user)
    {
        if (!SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            user.setTenantId(SecurityUtils.getLoginUser().getTenantId());
        }
        else if (user.getTenantId() == null)
        {
            Long viewTenantId = TenantContext.getTenantId();
            if (viewTenantId != null)
            {
                user.setTenantId(viewTenantId);
            }
        }
    }

    /**
     * 部门/岗位归属校验（US-12 AC5）：与用户租户一致且状态正常，失败文案按 02 §5.4 U3
     *
     * @param user 用户对象（tenantId 已按归属规则确定）
     */
    private void checkDeptPostAffiliation(SysUser user)
    {
        if (user.getDeptId() != null && user.getDeptId() != 0)
        {
            SysDept dept = deptMapper.selectDeptById(user.getDeptId());
            if (dept == null || !Objects.equals(dept.getTenantId(), user.getTenantId()) || !"0".equals(dept.getStatus()))
            {
                throw new ServiceException("部门/岗位状态已变更，请重新选择");
            }
        }
        if (StringUtils.isNotEmpty(user.getPostIds()))
        {
            for (Long postId : user.getPostIds())
            {
                SysPost post = postMapper.selectPostById(postId);
                if (post == null || !Objects.equals(post.getTenantId(), user.getTenantId()) || !"0".equals(post.getStatus()))
                {
                    throw new ServiceException("部门/岗位状态已变更，请重新选择");
                }
            }
        }
    }

    /**
     * 单条用户资源归属守卫（删除路径兜底；selectUserById 亦被登录链/个人中心复用，故不在该方法内全局守卫）
     *
     * @param userId 用户ID
     */
    private void assertUserOwned(Long userId)
    {
        SysUser existing = userMapper.selectUserById(userId);
        if (existing != null)
        {
            TenantGuard.assertOwned(existing.getTenantId());
        }
    }

    /**
     * 通过用户ID删除用户
     * 
     * @param userId 用户ID
     * @return 结果
     */
    @Override
    @Transactional
    public int deleteUserById(Long userId)
    {
        // 单条资源归属守卫（§5.7-3）：跨租户删除 → 404
        assertUserOwned(userId);
        // 删除用户与角色关联
        userRoleMapper.deleteUserRoleByUserId(userId);
        // 删除用户与岗位关联
        userPostMapper.deleteUserPostByUserId(userId);
        // 删除用户与服务模块开通记录
        userModuleMapper.deleteUserModuleByUserId(userId);
        return userMapper.deleteUserById(userId);
    }

    /**
     * 批量删除用户信息
     * 
     * @param userIds 需要删除的用户ID
     * @return 结果
     */
    @Override
    @Transactional
    public int deleteUserByIds(Long[] userIds)
    {
        for (Long userId : userIds)
        {
            checkUserAllowed(new SysUser(userId));
            // 单条资源归属守卫（§5.7-3）：跨租户删除 → 404
            assertUserOwned(userId);
        }
        // 删除用户与角色关联
        userRoleMapper.deleteUserRole(userIds);
        // 删除用户与岗位/服务模块开通记录
        for (Long userId : userIds)
        {
            userPostMapper.deleteUserPostByUserId(userId);
            userModuleMapper.deleteUserModuleByUserId(userId);
        }
        return userMapper.deleteUserByIds(userIds);
    }

    /**
     * 导入用户数据
     * 
     * @param userList 用户数据列表
     * @param isUpdateSupport 是否更新支持，如果已存在，则进行更新数据
     * @param operName 操作用户
     * @return 结果
     */
    @Override
    public String importUser(List<SysUser> userList, Boolean isUpdateSupport, String operName)
    {
        if (StringUtils.isNull(userList) || userList.size() == 0)
        {
            throw new ServiceException("导入用户数据不能为空！");
        }
        // 导入租户作用域（S-2/US-21 AC4）：导入前先确定归属租户，逐行显式写入 tenant_id，杜绝 NULL 租户僵尸用户。
        // 非超管=会话租户（与 applyTenantScope 同源，取 LoginUser 归属）；超管仅视角模式允许导入，
        // 全量视角（上下文为空）直接拒绝且不落任何数据。
        Long importTenantId;
        if (SecurityUtils.isAdmin(SecurityUtils.getUserId()))
        {
            importTenantId = TenantContext.getTenantId();
            if (importTenantId == null)
            {
                throw new ServiceException("请先进入具体租户视角后再执行导入");
            }
        }
        else
        {
            importTenantId = SecurityUtils.getLoginUser().getTenantId();
            if (importTenantId == null)
            {
                // 会话租户缺失（异常数据态）fail-closed：绝不落 NULL 租户行
                throw new ServiceException("当前账号未归属租户，禁止执行导入");
            }
        }
        int successNum = 0;
        int failureNum = 0;
        StringBuilder successMsg = new StringBuilder();
        StringBuilder failureMsg = new StringBuilder();
        for (SysUser user : userList)
        {
            try
            {
                // 验证是否存在这个用户
                SysUser u = userMapper.selectUserByUserName(user.getUserName());
                if (StringUtils.isNull(u))
                {
                    BeanValidators.validateWithException(validator, user);
                    // 部门列按本租户内名称精确匹配解析为 deptId（US-31 AC3：模板无 ID 列），留空允许
                    user.setDeptId(resolveImportDeptId(user.getDeptName(), importTenantId));
                    String password = configService.selectConfigByKey("sys.user.initPassword");
                    user.setPassword(SecurityUtils.encryptPassword(password));
                    user.setCreateBy(operName);
                    // 显式写入租户归属：insertUser XML 的 tenant_id 条件列因此存在，拦截器幂等跳过（与内核 INSERT 修复兼容）
                    user.setTenantId(importTenantId);
                    userMapper.insertUser(user);
                    successNum++;
                    successMsg.append("<br/>" + successNum + "、账号 " + user.getUserName() + " 导入成功");
                }
                else if (isUpdateSupport)
                {
                    // 更新分支同受租户作用域约束（S-2）：跨租户同名账号一律进失败清单，不跨租户改写
                    if (!importTenantId.equals(u.getTenantId()))
                    {
                        throw new ServiceException("该账号不属于当前租户，无法更新");
                    }
                    BeanValidators.validateWithException(validator, user);
                    checkUserAllowed(u);
                    user.setUserId(u.getUserId());
                    user.setDeptId(u.getDeptId());
                    user.setUpdateBy(operName);
                    userMapper.updateUser(user);
                    successNum++;
                    successMsg.append("<br/>" + successNum + "、账号 " + user.getUserName() + " 更新成功");
                }
                else
                {
                    failureNum++;
                    failureMsg.append("<br/>" + failureNum + "、账号 " + user.getUserName() + " 已存在");
                }
            }
            catch (Exception e)
            {
                failureNum++;
                String msg = "<br/>" + failureNum + "、账号 " + user.getUserName() + " 导入失败：";
                failureMsg.append(msg + e.getMessage());
                log.error(msg, e);
            }
        }
        if (failureNum > 0)
        {
            failureMsg.insert(0, "很抱歉，导入失败！共 " + failureNum + " 条数据格式不正确，错误如下：");
            throw new ServiceException(failureMsg.toString());
        }
        else
        {
            successMsg.insert(0, "恭喜您，数据已全部导入成功！共 " + successNum + " 条，数据如下：");
        }
        return successMsg.toString();
    }
}
