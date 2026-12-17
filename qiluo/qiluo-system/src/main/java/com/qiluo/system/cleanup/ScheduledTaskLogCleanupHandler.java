package com.qiluo.system.cleanup;

import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.qiluo.common.core.cleanup.CleanupHandler;
import com.qiluo.system.mapper.SysScheduledTaskLogMapper;

/**
 * 定时任务执行日志清理处理器（sys_scheduled_task_log，按 log_time）
 *
 * @author qiluo
 */
@Component
public class ScheduledTaskLogCleanupHandler implements CleanupHandler
{
    @Autowired
    private SysScheduledTaskLogMapper taskLogMapper;

    @Override
    public String getKey()
    {
        return "jobLog";
    }

    @Override
    public String getTableName()
    {
        return "sys_scheduled_task_log";
    }

    @Override
    public String getDescription()
    {
        return "定时任务执行日志（每次触发的执行结果台账）";
    }

    @Override
    public int getDefaultRetainDays()
    {
        return 30;
    }

    @Override
    public int cleanup(Date cutoff)
    {
        return taskLogMapper.deleteTaskLogBefore(cutoff);
    }
}
