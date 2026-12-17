package com.qiluo.system.mapper;

import java.util.List;
import com.qiluo.system.domain.SysScheduledTask;

/**
 * 定时任务 数据层
 *
 * @author qiluo
 */
public interface SysScheduledTaskMapper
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
     * 根据任务ID查询定时任务
     *
     * @param taskId 任务ID
     * @return 定时任务
     */
    public SysScheduledTask selectTaskById(Long taskId);

    /**
     * 新增定时任务
     *
     * @param task 定时任务
     * @return 结果
     */
    public int insertTask(SysScheduledTask task);

    /**
     * 修改定时任务
     *
     * @param task 定时任务
     * @return 结果
     */
    public int updateTask(SysScheduledTask task);

    /**
     * 批量删除定时任务
     *
     * @param taskIds 任务ID
     * @return 结果
     */
    public int deleteTaskByIds(Long[] taskIds);

    /**
     * 更新任务启停状态
     *
     * @param taskId   任务ID
     * @param enabled  状态（0启用 1停用）
     * @param updateBy 更新者
     * @return 结果
     */
    public int updateTaskEnabled(Long taskId, String enabled, String updateBy);

    /**
     * 累计执行次数与最近执行结果（每次执行结束由监听器更新）
     *
     * @param taskKey 任务键
     * @param outcome 执行结果
     * @return 结果
     */
    public int updateRunStat(String taskKey, String outcome);
}
