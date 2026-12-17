package com.qiluo.web.controller.monitor;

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
import com.qiluo.common.core.page.TableDataInfo;
import com.qiluo.common.enums.BusinessType;
import com.qiluo.common.utils.SecurityUtils;
import com.qiluo.system.domain.SysScheduledTask;
import com.qiluo.system.domain.SysScheduledTaskLog;
import com.qiluo.system.service.ISysScheduledTaskLogService;
import com.qiluo.system.service.ISysScheduledTaskService;

/**
 * 定时任务管理（并发调度引擎：任务定义 CRUD / 启停 / 手动执行 / 执行日志）
 *
 * @author qiluo
 */
@RestController
@RequestMapping("/monitor/job")
public class SysJobController extends BaseController
{
    @Autowired
    private ISysScheduledTaskService taskService;

    @Autowired
    private ISysScheduledTaskLogService taskLogService;

    /**
     * 查询定时任务列表
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:list')")
    @GetMapping("/list")
    public TableDataInfo list(SysScheduledTask query)
    {
        startPage();
        List<SysScheduledTask> list = taskService.selectTaskList(query);
        return getDataTable(list);
    }

    /**
     * 查询定时任务详情
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:query')")
    @GetMapping("/{taskKey}")
    public AjaxResult getInfo(@PathVariable String taskKey)
    {
        return success(taskService.selectTaskByKey(taskKey));
    }

    /**
     * 查询可用的任务执行器 Bean 名（新增/编辑任务时的执行器下拉）
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:list')")
    @GetMapping("/handlers")
    public AjaxResult handlers()
    {
        return success(taskService.selectHandlerNames());
    }

    /**
     * 新增定时任务（保存即注册调度，即时生效）
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:add')")
    @Log(title = "定时任务", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysScheduledTask task)
    {
        task.setCreateBy(SecurityUtils.getUsername());
        return toAjax(taskService.insertTask(task));
    }

    /**
     * 修改定时任务（保存即重建触发器，即时生效）
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:edit')")
    @Log(title = "定时任务", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SysScheduledTask task)
    {
        task.setUpdateBy(SecurityUtils.getUsername());
        return toAjax(taskService.updateTask(task));
    }

    /**
     * 批量删除定时任务（注销调度）
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:remove')")
    @Log(title = "定时任务", businessType = BusinessType.DELETE)
    @DeleteMapping("/{taskIds}")
    public AjaxResult remove(@PathVariable Long[] taskIds)
    {
        return toAjax(taskService.deleteTaskByIds(taskIds));
    }

    /**
     * 修改任务启停状态
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:changeStatus')")
    @Log(title = "定时任务", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysScheduledTask task)
    {
        return toAjax(taskService.changeEnabled(task.getTaskId(), task.getEnabled(), SecurityUtils.getUsername()));
    }

    /**
     * 手动执行一次（与定时触发同一套并发/集群准入控制，同步返回本次执行结果）
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:run')")
    @Log(title = "定时任务", businessType = BusinessType.OTHER)
    @PostMapping("/run/{taskKey}")
    public AjaxResult run(@PathVariable String taskKey)
    {
        return success(taskService.triggerTask(taskKey));
    }

    /**
     * 查询任务执行日志列表（按时间倒序分页，可按任务键/结果/触发来源过滤）
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:queryLog')")
    @GetMapping("/log/list")
    public TableDataInfo logList(SysScheduledTaskLog query)
    {
        startPage();
        List<SysScheduledTaskLog> list = taskLogService.selectTaskLogList(query);
        return getDataTable(list);
    }

    /**
     * 清空任务执行日志
     */
    @PreAuthorize("@ss.hasPermi('monitor:job:removeLog')")
    @Log(title = "任务日志", businessType = BusinessType.CLEAN)
    @DeleteMapping("/log/clean")
    public AjaxResult cleanLog()
    {
        return toAjax(taskLogService.cleanTaskLog());
    }
}
