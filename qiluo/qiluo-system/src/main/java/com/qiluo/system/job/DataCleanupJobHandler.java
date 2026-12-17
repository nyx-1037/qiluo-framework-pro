package com.qiluo.system.job;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.qiluo.common.core.scheduling.ScheduledTaskHandler;
import com.qiluo.common.core.scheduling.TaskExecutionContext;
import com.qiluo.system.service.IDataCleanupService;

/**
 * 数据清理任务执行器：对全部清理目标（保留天数 > 0）执行一次按时间截点清理。
 *
 * 本任务由调度引擎承载（种子数据：sys_scheduled_task，默认每日 04:00，集群单实例），
 * 取代早期的 @Scheduled 硬编码触发；保留天数仍在【系统监控-数据清理】页配置（sys.cleanup.*）。
 *
 * @author qiluo
 */
@Component("dataCleanupJobHandler")
public class DataCleanupJobHandler implements ScheduledTaskHandler
{
    private static final Logger log = LoggerFactory.getLogger(DataCleanupJobHandler.class);

    @Autowired
    private IDataCleanupService cleanupService;

    @Override
    public void run(TaskExecutionContext ctx)
    {
        // keys 传 null = 执行全部目标（保留天数 <= 0 的目标自动跳过）
        Map<String, Integer> result = cleanupService.runCleanup(null);
        log.info("数据清理任务执行完成：trigger={}，result={}", ctx.getTriggerSource(), result);
    }
}
