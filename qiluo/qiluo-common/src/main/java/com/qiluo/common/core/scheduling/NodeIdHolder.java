package com.qiluo.common.core.scheduling;

import java.net.InetAddress;
import java.lang.management.ManagementFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 节点标识：一节点一 ID（主机名 + 进程号 + 启动UUID尾巴）：
 * 调度日志用它标记「哪台机器跑的」；集群锁、执行互斥不依赖它（Redis 原子性保证），
 * 它只解决「出问题时找谁」的观测问题。
 *
 * @author qiluo
 */
public final class NodeIdHolder
{
    private static final Logger log = LoggerFactory.getLogger(NodeIdHolder.class);

    private static final String NODE_ID = resolve();

    private NodeIdHolder()
    {
    }

    public static String get()
    {
        return NODE_ID;
    }

    private static String resolve()
    {
        String name = ManagementFactory.getRuntimeMXBean().getName(); // pid@host
        String host;
        try
        {
            host = InetAddress.getLocalHost().getHostName();
        }
        catch (Exception e)
        {
            host = "unknown-host";
            log.debug("主机名解析失败，使用占位主机名：{}", e.getMessage());
        }
        String pid = name.contains("@") ? name.substring(0, name.indexOf('@')) : name;
        String bootMark = Long.toHexString(System.currentTimeMillis()).substring(6);
        return host + "-" + pid + "-" + bootMark;
    }
}
