package com.qiluo.common.constant;

/**
 * 缓存的key 常量
 * 
 * @author qiluo
 */
public class CacheConstants
{
    /**
     * 登录用户 redis key
     */
    public static final String LOGIN_TOKEN_KEY = "login_tokens:";

    /**
     * 滑块验证码校验凭证 redis key
     */
    public static final String CAPTCHA_TICKET_KEY = "captcha:ticket:";

    /**
     * 参数管理 cache key
     */
    public static final String SYS_CONFIG_KEY = "sys_config:";

    /**
     * 字典管理 cache key
     */
    public static final String SYS_DICT_KEY = "sys_dict:";

    /**
     * 限流 redis key
     */
    public static final String RATE_LIMIT_KEY = "rate_limit:";

    /**
     * 分层限流窗口计数 redis key（rate_limit:win:u:{userId}:{yyyyMMddHHmm} / rate_limit:win:ip:{ip}:{yyyyMMddHHmm} /
     * rate_limit:win:mod:{moduleKey}:{userId}:{yyyyMMddHHmm} 服务模块维度）
     */
    public static final String RATE_LIMIT_WIN_KEY = "rate_limit:win:";

    /**
     * 分层限流临时封禁 redis key（rate_limit:ban:u:{userId} / rate_limit:ban:ip:{ip} /
     * rate_limit:ban:mod:{moduleKey}:{userId} 服务模块维度，封禁仅锁该模块）
     */
    public static final String RATE_LIMIT_BAN_KEY = "rate_limit:ban:";

    /**
     * 分层限流验证码信任期 redis key（rate_limit:pass:u:{userId} / rate_limit:pass:ip:{ip}）
     */
    public static final String RATE_LIMIT_PASS_KEY = "rate_limit:pass:";

    /**
     * 登录账户密码错误次数 redis key
     */
    public static final String PWD_ERR_CNT_KEY = "pwd_err_cnt:";

    /**
     * 分布式锁 redis key 前缀（qiluo:lock:&lt;业务名&gt;:&lt;锁值&gt;，锁值为 UUID，保证释放只删自己加的锁）
     */
    public static final String LOCK_KEY = "qiluo:lock:";
}
