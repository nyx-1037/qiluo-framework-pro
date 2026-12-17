package com.qiluo.system.service;

import java.util.Date;
import java.util.List;
import com.qiluo.system.domain.SysScheduledTaskLog;

/**
 * 定时任务执行日志 服务层
 *
 * @author qiluo
 */
public interface ISysScheduledTaskLogService
{
    /**
     * 新增任务执行日志（调度引擎监听回调写入）
     *
     * @param log 执行日志
     * @return 结果
     */
    public int insertTaskLog(SysScheduledTaskLog log);

    /**
     * 查询任务执行日志列表
     *
     * @param log 查询条件
     * @return 执行日志集合
     */
    public List<SysScheduledTaskLog> selectTaskLogList(SysScheduledTaskLog log);

    /**
     * 清空任务执行日志
     *
     * @return 结果
     */
    public int cleanTaskLog();

    /**
     * 删除早于时间截点的任务执行日志（数据清理）
     *
     * @param cutoff 时间截点
     * @return 删除行数
     */
    public int deleteTaskLogBefore(Date cutoff);
}
