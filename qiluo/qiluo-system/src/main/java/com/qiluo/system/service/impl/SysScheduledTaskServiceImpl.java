package com.qiluo.system.service.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import com.qiluo.common.core.scheduling.ScheduledTask;
import com.qiluo.common.core.scheduling.ScheduledTaskDispatcher;
import com.qiluo.common.core.scheduling.ScheduledTaskHandler;
import com.qiluo.common.core.scheduling.ScheduledTaskRegistry;
import com.qiluo.common.core.scheduling.ScheduledTriggerType;
import com.qiluo.common.core.scheduling.TaskConcurrency;
import com.qiluo.common.core.scheduling.TaskRunRecord;
import com.qiluo.common.core.scheduling.TaskScope;
import com.qiluo.common.exception.ServiceException;
import com.qiluo.system.domain.SysScheduledTask;
import com.qiluo.system.mapper.SysScheduledTaskMapper;
import com.qiluo.system.service.ISysScheduledTaskService;

/**
 * 定时任务 服务层实现
 *
 * 职责边界：本服务负责「定义维护 + 校验 + 调度引擎注册同步」，
 * 执行期的并发/集群互斥/线程池/日志由 {@link ScheduledTaskDispatcher} 承担。
 * 任何写操作（增/改/删/启停）都会即时同步注册表，做到「保存即生效，无需重启」。
 *
 * @author qiluo
 */
@Service
public class SysScheduledTaskServiceImpl implements ISysScheduledTaskService
{
    /** 任务键命名：字母开头，仅含字母/数字/下划线（同时作为集群锁键与日志聚合键） */
    private static final String TASK_KEY_PATTERN = "^[A-Za-z][A-Za-z0-9_]*$";

    /** 消息截断长度（与 sys_scheduled_task_log.msg 列宽对齐） */
    private static final int MSG_MAX = 500;

    @Autowired
    private SysScheduledTaskMapper taskMapper;

    @Autowired
    private ScheduledTaskRegistry taskRegistry;

    @Autowired
    private ScheduledTaskDispatcher taskDispatcher;

    @Autowired
    private ApplicationContext applicationContext;

    @Override
    public List<SysScheduledTask> selectTaskList(SysScheduledTask task)
    {
        return taskMapper.selectTaskList(task);
    }

    @Override
    public SysScheduledTask selectTaskByKey(String taskKey)
    {
        return taskMapper.selectTaskByKey(taskKey);
    }

    @Override
    public int insertTask(SysScheduledTask task)
    {
        validate(task, null);
        int rows = taskMapper.insertTask(task);
        if (rows > 0)
        {
            syncToRegistry(task.getTaskKey());
        }
        return rows;
    }

    @Override
    public int updateTask(SysScheduledTask task)
    {
        validate(task, task.getTaskId());
        int rows = taskMapper.updateTask(task);
        if (rows > 0)
        {
            // 定义可能已变（含启停），整体重注册由调度器重建触发器
            syncToRegistry(task.getTaskKey());
        }
        return rows;
    }

    @Override
    public int deleteTaskByIds(Long[] taskIds)
    {
        if (taskIds == null || taskIds.length == 0)
        {
            return 0;
        }
        List<SysScheduledTask> all = taskMapper.selectTaskList(new SysScheduledTask());
        List<Long> ids = Arrays.asList(taskIds);
        List<String> keys = new ArrayList<>();
        for (SysScheduledTask item : all)
        {
            if (item.getTaskId() != null && ids.contains(item.getTaskId()))
            {
                keys.add(item.getTaskKey());
            }
        }
        int rows = taskMapper.deleteTaskByIds(taskIds);
        for (String key : keys)
        {
            taskRegistry.unregister(key);
        }
        return rows;
    }

    @Override
    public int changeEnabled(Long taskId, String enabled, String operName)
    {
        if (!"0".equals(enabled) && !"1".equals(enabled))
        {
            throw new ServiceException("非法任务状态：" + enabled);
        }
        SysScheduledTask task = taskMapper.selectTaskById(taskId);
        if (task == null)
        {
            throw new ServiceException("任务不存在：" + taskId);
        }
        int rows = taskMapper.updateTaskEnabled(taskId, enabled, operName);
        if (rows > 0)
        {
            task.setEnabled(enabled);
            taskRegistry.register(convert(task));
        }
        return rows;
    }

    @Override
    public TaskRunRecord triggerTask(String taskKey)
    {
        return taskDispatcher.triggerNow(taskKey);
    }

    @Override
    public List<String> selectHandlerNames()
    {
        String[] names = applicationContext.getBeanNamesForType(ScheduledTaskHandler.class);
        List<String> result = new ArrayList<>(Arrays.asList(names));
        result.sort(String::compareTo);
        return result;
    }

    /**
     * 定义变更后按最新库记录重注册（触发未知/被删时静默跳过）
     */
    private void syncToRegistry(String taskKey)
    {
        SysScheduledTask latest = taskMapper.selectTaskByKey(taskKey);
        if (latest == null)
        {
            taskRegistry.unregister(taskKey);
            return;
        }
        taskRegistry.register(convert(latest));
    }

    /**
     * 库记录 → 引擎任务定义（枚举非法在此收敛为业务异常）
     */
    private ScheduledTask convert(SysScheduledTask task)
    {
        try
        {
            return ScheduledTask.builder()
                    .taskKey(task.getTaskKey())
                    .taskName(task.getTaskName())
                    .handlerBean(task.getHandlerBean())
                    .triggerType(ScheduledTriggerType.valueOf(task.getTriggerType()))
                    .cronExpr(task.getCronExpr())
                    .fixedSeconds(task.getFixedSeconds() == null ? 0L : task.getFixedSeconds())
                    .concurrency(TaskConcurrency.valueOf(task.getConcurrency()))
                    .scope(TaskScope.valueOf(task.getScope()))
                    .timeoutMs(task.getTimeoutMs() == null ? 0L : task.getTimeoutMs())
                    .enabled("0".equals(task.getEnabled()))
                    .description(task.getRemark())
                    .build();
        }
        catch (IllegalArgumentException e)
        {
            throw new ServiceException("任务[" + task.getTaskKey() + "]配置非法：" + e.getMessage());
        }
    }

    /**
     * 保存前校验：键格式/唯一性、触发器组合、枚举合法、执行器 Bean 存在
     *
     * @param task    待保存任务
     * @param taskId  修改时的任务ID（新增传 null，唯一性校验排除自身）
     */
    private void validate(SysScheduledTask task, Long taskId)
    {
        if (task.getTaskKey() == null || !task.getTaskKey().matches(TASK_KEY_PATTERN))
        {
            throw new ServiceException("任务键必须为字母开头、仅含字母数字下划线的字符串");
        }
        if (task.getTaskName() == null || task.getTaskName().isEmpty())
        {
            throw new ServiceException("任务名称不能为空");
        }
        SysScheduledTask exists = taskMapper.selectTaskByKey(task.getTaskKey());
        if (exists != null && !exists.getTaskId().equals(taskId))
        {
            throw new ServiceException("任务键已存在：" + task.getTaskKey());
        }
        ScheduledTriggerType triggerType;
        try
        {
            triggerType = ScheduledTriggerType.valueOf(task.getTriggerType());
        }
        catch (IllegalArgumentException e)
        {
            throw new ServiceException("非法触发类型：" + task.getTriggerType());
        }
        if (triggerType == ScheduledTriggerType.CRON)
        {
            if (task.getCronExpr() == null || task.getCronExpr().isEmpty())
            {
                throw new ServiceException("CRON 任务必须填写 Cron 表达式");
            }
            try
            {
                CronExpression.parse(task.getCronExpr());
            }
            catch (IllegalArgumentException e)
            {
                throw new ServiceException("Cron 表达式非法：" + task.getCronExpr());
            }
        }
        else if (task.getFixedSeconds() == null || task.getFixedSeconds() <= 0L)
        {
            throw new ServiceException("固定周期任务必须填写大于 0 的周期秒数");
        }
        requireEnum(task.getConcurrency(), TaskConcurrency.class, "并发策略");
        requireEnum(task.getScope(), TaskScope.class, "执行域");
        if (task.getTimeoutMs() != null && task.getTimeoutMs() < 0L)
        {
            throw new ServiceException("超时时间不能为负");
        }
        if (!selectHandlerNames().contains(task.getHandlerBean()))
        {
            throw new ServiceException("任务执行器 Bean 不存在：" + task.getHandlerBean());
        }
        if (task.getRemark() != null && task.getRemark().length() > MSG_MAX)
        {
            task.setRemark(task.getRemark().substring(0, MSG_MAX));
        }
    }

    private void requireEnum(String value, Class<? extends Enum<?>> enumType, String label)
    {
        for (Enum<?> constant : enumType.getEnumConstants())
        {
            if (constant.name().equals(value))
            {
                return;
            }
        }
        throw new ServiceException("非法" + label + "：" + value);
    }
}
