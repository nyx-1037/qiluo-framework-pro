package com.qiluo.common.core.lock;

/**
 * 锁句柄：一次成功获取的凭证，释放时必须原样传回（防止误删他人持有的锁）
 *
 * @author qiluo
 */
public class LockKey
{
    /** 完整存储键（含前缀，如 qiluo:lock:order:1001） */
    private final String name;

    /** 持有者标识（UUID）；释放前校验值匹配，只删自己加的锁 */
    private final String value;

    public LockKey(String name, String value)
    {
        this.name = name;
        this.value = value;
    }

    public String getName()
    {
        return name;
    }

    public String getValue()
    {
        return value;
    }
}
