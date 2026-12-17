package com.qiluo.system.service.impl;

import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.qiluo.system.domain.SysScheduledTaskLog;
import com.qiluo.system.mapper.SysScheduledTaskLogMapper;
import com.qiluo.system.service.ISysScheduledTaskLogService;

/**
 * 定时任务执行日志 服务层实现
 *
 * @author qiluo
 */
@Service
public class SysScheduledTaskLogServiceImpl implements ISysScheduledTaskLogService
{
    @Autowired
    private SysScheduledTaskLogMapper taskLogMapper;

    @Override
    public int insertTaskLog(SysScheduledTaskLog log)
    {
        return taskLogMapper.insertTaskLog(log);
    }

    @Override
    public List<SysScheduledTaskLog> selectTaskLogList(SysScheduledTaskLog log)
    {
        return taskLogMapper.selectTaskLogList(log);
    }

    @Override
    public int cleanTaskLog()
    {
        return taskLogMapper.cleanTaskLog();
    }

    @Override
    public int deleteTaskLogBefore(Date cutoff)
    {
        return taskLogMapper.deleteTaskLogBefore(cutoff);
    }
}
