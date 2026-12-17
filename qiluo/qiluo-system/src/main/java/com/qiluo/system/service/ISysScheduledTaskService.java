package com.qiluo.system.service;

import java.util.List;
import com.qiluo.common.core.scheduling.TaskRunRecord;
import com.qiluo.system.domain.SysScheduledTask;

/**
 * 定时任务 服务层（任务定义维护 + 调度引擎注册同步 + 手动触发）
 *
 * @author qiluo
 */
public interface ISysScheduledTaskService
{
    /**
     * 查询定时任务列表
     *
     * @param task 查询条件
     * @return 定时任务集合
     */
    public List<SysScheduledTask> selectTaskList(SysScheduledTask task);

    /**
     * 根据任务键查询定时任务
     *
     * @param taskKey 任务键
     * @return 定时任务
     */
    public SysScheduledTask selectTaskByKey(String taskKey);

    /**
     * 新增定时任务（校验通过后写入并即时注册到调度引擎）
     *
     * @param task 定时任务
     * @return 结果
     */
    public int insertTask(SysScheduledTask task);

    /**
     * 修改定时任务（校验通过后更新并即时重建调度触发器）
     *
     * @param task 定时任务
     * @return 结果
     */
    public int updateTask(SysScheduledTask task);

    /**
     * 批量删除定时任务（注销调度）
     *
     * @param taskIds 任务ID
     * @return 结果
     */
    public int deleteTaskByIds(Long[] taskIds);

    /**
     * 修改任务启停状态（即时生效）
     *
     * @param taskId   任务ID
     * @param enabled  状态（0启用 1停用）
     * @param operName 操作人
     * @return 结果
     */
    public int changeEnabled(Long taskId, String enabled, String operName);

    /**
     * 手动执行一次（与定时触发同一套并发/集群准入控制）
     *
     * @param taskKey 任务键
     * @return 本次执行记录
     */
    public TaskRunRecord triggerTask(String taskKey);

    /**
     * 查询容器内可用的任务执行器 Bean 名（新增/编辑任务时的执行器下拉）
     *
     * @return Bean 名集合
     */
    public List<String> selectHandlerNames();
}
