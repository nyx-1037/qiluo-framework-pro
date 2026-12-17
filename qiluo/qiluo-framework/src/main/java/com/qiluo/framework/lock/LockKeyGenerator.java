package com.qiluo.framework.lock;

import java.lang.reflect.Method;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import com.qiluo.common.core.lock.LockException;

/**
 * 锁键生成器：按 SpEL 表达式从方法入参求值锁键业务部分（如 "'order:' + #orderId"），
 * 支持 #root.methodName、#参数名，与 Spring 缓存键生成同源语义。
 *
 * @author qiluo
 */
public class LockKeyGenerator
{
    private static final ExpressionParser PARSER = new SpelExpressionParser();

    private static final ParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    /**
     * 生成完整锁键
     *
     * @param prefix    前缀
     * @param keyExpr   SpEL 业务键表达式
     * @param separator 前缀与业务键的分隔符
     */
    public String generate(String prefix, String keyExpr, String separator, Method method, Object[] args, Object target)
    {
        Expression expression = PARSER.parseExpression(keyExpr);
        EvaluationContext context = new MethodBasedEvaluationContext(target, method, args, NAME_DISCOVERER);
        Object value;
        try
        {
            value = expression.getValue(context);
        }
        catch (RuntimeException e)
        {
            throw new LockException("分布式锁键表达式求值失败：" + keyExpr + "，" + e.getMessage(), e);
        }
        if (value == null)
        {
            throw new LockException("分布式锁键表达式求值为 null：" + keyExpr);
        }
        return prefix + separator + value;
    }
}
