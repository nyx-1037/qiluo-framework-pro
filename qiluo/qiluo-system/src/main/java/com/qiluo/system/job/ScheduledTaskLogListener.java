package com.qiluo.system.job;

import java.util.Date;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.qiluo.common.core.scheduling.NodeIdHolder;
import com.qiluo.common.core.scheduling.ScheduledTask;
import com.qiluo.common.core.scheduling.ScheduledTaskListener;
import com.qiluo.common.core.scheduling.TaskExecutionContext;
import com.qiluo.common.core.scheduling.TaskOutcome;
import com.qiluo.common.core.scheduling.TaskRunRecord;
import com.qiluo.system.domain.SysScheduledTask;
import com.qiluo.system.domain.SysScheduledTaskLog;
import com.qiluo.system.mapper.SysScheduledTaskMapper;
import com.qiluo.system.mapper.SysScheduledTaskLogMapper;

/**
 * 任务执行日志监听器：把调度引擎的每次执行（含跳过）落库 sys_scheduled_task_log，
 * 并回写任务表的累计执行次数/最近执行结果。
 *
 * 写入异常只记日志不抛出（调度器已对本监听做隔离，但二次兜底保证记录失败不影响任务循环）。
 *
 * @author qiluo
 */
@Component
public class ScheduledTaskLogListener implements ScheduledTaskListener
{
    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskLogListener.class);

    private static final int MSG_MAX = 500;

    @Autowired
    private SysScheduledTaskLogMapper taskLogMapper;

    @Autowired
    private SysScheduledTaskMapper taskMapper;

    @Override
    public void onFinish(ScheduledTask task, TaskExecutionContext ctx, TaskRunRecord record)
    {
        try
        {
            SysScheduledTask dbTask = taskMapper.selectTaskByKey(task.getTaskKey());
            SysScheduledTaskLog logRow = new SysScheduledTaskLog();
            logRow.setTaskId(dbTask == null ? null : dbTask.getTaskId());
            logRow.setTaskKey(task.getTaskKey());
            logRow.setTaskName(dbTask == null ? task.getTaskName() : dbTask.getTaskName());
            logRow.setNodeId(NodeIdHolder.get());
            logRow.setRunId(ctx.getRunId());
            logRow.setTriggerSource(ctx.getTriggerSource().name());
            logRow.setFireTime(new Date(ctx.getFireTime()));
            logRow.setEndTime(record.getEndTime() > 0L ? new Date(record.getEndTime()) : new Date());
            logRow.setDurationMs(record.getDurationMs());
            logRow.setOutcome(record.getOutcome().name());
            logRow.setSkipCode(record.getSkipCode() == null ? null : record.getSkipCode().name());
            logRow.setMsg(truncate(record.getMessage()));
            taskLogMapper.insertTaskLog(logRow);

            // 任务已被删除时不再回写统计
            if (dbTask != null)
            {
                taskMapper.updateRunStat(task.getTaskKey(),
                        record.getOutcome() == TaskOutcome.SKIPPED ? "SKIPPED" : record.getOutcome().name());
            }
        }
        catch (RuntimeException e)
        {
            log.error("任务执行日志写入失败：{}", task.getTaskKey(), e);
        }
    }

    private String truncate(String msg)
    {
        if (msg == null || msg.isEmpty())
        {
            return "";
        }
        return msg.length() > MSG_MAX ? msg.substring(0, MSG_MAX) : msg;
    }
}
