package com.qiluo.common.core.tenant;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 多租户 MyBatis 拦截器：对白名单隔离表的语句自动注入 tenant_id（02 契约 §4.2 / ADR-01）
 *
 * <p>机制：拦截 {@code StatementHandler.prepare}，仅处理首词为 SELECT/INSERT/UPDATE/DELETE 的语句；
 * 驱动表（SELECT 取顶层 from 后首个表名[别名]）或 INSERT 目标表 ∈ {@code qiluo.tenant.tables}
 * 白名单时做字符串级改写，注入值使用 Long 字面量内联（无引号、无拼接注入面）；
 * 上下文为空（超管全量/匿名/异步）不注入；解析产物按 statementId 缓存。</p>
 *
 * <p>fail-closed（仅隔离表）：UPDATE/DELETE 缺 where、INSERT 缺显式列清单、注入点异常 → 抛
 * {@link TenantException} 拒绝执行。歧义形态（WITH/CTE、FROM 派生表、SELECT 顶层 UNION、驱动表不可识别）
 * 单驱动表注入点无法安全定位 → 解析前先剥离注释，再对全语句做白名单表名词边界扫描兜底：
 * 命中任一隔离表即 fail-closed 拒绝，完全不涉及隔离表则放行（02 ADR-01 细化，P7）。
 * 共享驱动表语句放行前扫描子查询位置（括号内，仅租户上下文非空时执行，N-5 显式门控）：
 * 引用隔离表 → fail-closed（N-3，保守正确）；上下文为空不注入即无泄露面，扫描跳过直接放行；
 * 顶层 join/insert-select 来源等深度 0 引用维持放行（披露边界）。
 * 白名单外普通语句一律放行，不做运行时 ignore 判定（编排者裁决：正向白名单）。</p>
 *
 * <p>PageHelper 兼容：本拦截器注册在 Configuration 内层，PageInterceptor 最外层先执行；
 * PageHelper 生成的 count/limit SQL 复经 StatementHandler.prepare 进入本拦截器，
 * 注入后的最终 SQL 被 count 改写与 limit 包裹天然保留。对 distinct/group by 语句的包裹型
 * count（select count(0) from ( 原SQL ) table_count）先剥离外层包裹、对内层原语句语义
 * 注入后拼回，不落入派生表歧义 fail-closed（N-1）。</p>
 *
 * @author qiluo
 */
@Intercepts({@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class})})
@Component
@ConditionalOnProperty(name = "qiluo.tenant.enabled", havingValue = "true")
public class TenantStatementInterceptor implements Interceptor
{
    private static final Logger log = LoggerFactory.getLogger(TenantStatementInterceptor.class);

    /** 仅拦截四类 DML 语句（首词判定），其余（show/set/with 等）直接放行 */
    private static final Set<String> SUPPORTED_TYPES = new HashSet<>(Arrays.asList("select", "insert", "update", "delete"));

    /** 表别名位置若出现以下保留字则视为无别名 */
    private static final Set<String> NON_ALIAS_KEYWORDS = new HashSet<>(Arrays.asList("where", "on", "left", "right",
            "inner", "outer", "cross", "join", "group", "order", "limit", "having", "union", "window", "set",
            "values", "select", "from", "as", "using", "for", "into", "offset"));

    /** SELECT/UPDATE/DELETE 无 where 时终止 where 表达式的顶层子句关键字（均为 MySQL 保留字，不会作裸标识符） */
    private static final String[] CLAUSE_TERMINATORS = {"group", "order", "limit", "having", "union", "window", "offset", "for"};

    private static final Pattern FIRST_WORD = Pattern.compile("\\s*([a-zA-Z]+)");

    private static final Pattern SELECT_TABLE = Pattern.compile(
            "from\\s+([a-zA-Z0-9_$]+)(\\s+(?:as\\s+)?([a-zA-Z][a-zA-Z0-9_$]*))?", Pattern.CASE_INSENSITIVE);

    private static final Pattern UPDATE_TABLE = Pattern.compile(
            "update\\s+([a-zA-Z0-9_$]+)(\\s+(?:as\\s+)?([a-zA-Z][a-zA-Z0-9_$]*))?", Pattern.CASE_INSENSITIVE);

    private static final Pattern DELETE_TABLE = Pattern.compile(
            "delete\\s+from\\s+([a-zA-Z0-9_$]+)(\\s+(?:as\\s+)?([a-zA-Z][a-zA-Z0-9_$]*))?", Pattern.CASE_INSENSITIVE);

    private static final Pattern INSERT_TABLE = Pattern.compile(
            "insert\\s+(?:ignore\\s+)?into\\s+([a-zA-Z0-9_$]+)\\s*\\(", Pattern.CASE_INSENSITIVE);

    /** 宽松版 INSERT 目标表识别（无显式列清单形态也取到表名，用于 fail-closed 判定） */
    private static final Pattern INSERT_TARGET = Pattern.compile(
            "insert\\s+(?:ignore\\s+)?into\\s+([a-zA-Z0-9_$]+)", Pattern.CASE_INSENSITIVE);

    private static final Pattern TENANT_ID_COLUMN = Pattern.compile("\\btenant_id\\b", Pattern.CASE_INSENSITIVE);

    /** PageHelper 包裹型 count 识别（N-1）：外层 select count(0|*) from ( 内层SQL ) */
    private static final Pattern COUNT_WRAPPER = Pattern.compile(
            "select\\s+count\\s*\\(\\s*(?:0|\\*)\\s*\\)\\s+from\\s*\\(", Pattern.CASE_INSENSITIVE);

    @Autowired
    private TenantProperties tenantProperties;

    /** 解析产物缓存（statementId -> 计划）；命中后仅做轻量形状校验，防动态 SQL 同 ID 不同形误注入 */
    private final ConcurrentMap<String, ParsedPlan> planCache = new ConcurrentHashMap<>();

    @Override
    public Object intercept(Invocation invocation) throws Throwable
    {
        StatementHandler handler = (StatementHandler) invocation.getTarget();
        BoundSql boundSql = handler.getBoundSql();
        String sql = boundSql.getSql();
        if (sql == null || sql.trim().isEmpty())
        {
            return invocation.proceed();
        }
        // 上下文为空（超管全量视角/匿名路径/异步线程）不注入 = 全量
        if (TenantContext.getTenantId() == null)
        {
            return invocation.proceed();
        }
        // 解析前剥离注释（/* */ 与 --）：前导注释会致 firstWord 判空放行、注释内 where/from 词形会致误定位（P7）；
        // 剥离副本仅用于分析与改写，未命中改写的语句仍以原文执行
        String trimmed = stripComments(sql.trim());
        String type = firstWord(trimmed);
        // 非四类语句放行；with（CTE）例外——路由到歧义形态 fail-closed 扫描（P7）
        if (!SUPPORTED_TYPES.contains(type) && !"with".equals(type))
        {
            return invocation.proceed();
        }
        String statementId = resolveStatementId(handler, trimmed);
        String finalSql = rewrite(statementId, trimmed, TenantContext.getTenantId());
        if (!finalSql.equals(trimmed))
        {
            applySql(boundSql, finalSql);
            if (tenantProperties.isDebugSql())
            {
                log.debug("[tenant] {} -> {}", statementId, finalSql);
            }
        }
        return invocation.proceed();
    }

    /**
     * 语句改写主入口：取缓存解析计划，白名单内按语句类型分派注入；
     * PageHelper 包裹型 count 先剥离外层包裹、对内层（原 MappedStatement 语义）递归注入再拼回（N-1）；
     * 歧义形态（CTE/派生表/顶层 UNION/驱动表不可识别）先做全语句 fail-closed 扫描（P7）
     */
    private String rewrite(String statementId, String sql, Long tenantId)
    {
        // N-1：PageHelper 对含 distinct/group by 的分页查询将原 SQL 包裹为
        // 「select count(0) from ( 原SQL ) table_count」复经本拦截器，外层 from 后为派生表括号，
        // 直接解析会误判歧义形态并 fail-closed（上轮回归）。此处剥离外层包裹，对内层递归走
        // 正常解析与注入（内层即原语句语义），再拼回包裹；内层自身若为歧义/不可注入形态仍 fail-closed
        CountWrapper wrapper = matchCountWrapper(sql);
        if (wrapper != null)
        {
            String innerRewritten = rewrite(statementId + "#count", wrapper.innerSql, tenantId);
            if (innerRewritten.equals(wrapper.innerSql))
            {
                return sql;
            }
            return sql.substring(0, wrapper.innerOpen + 1) + innerRewritten + sql.substring(wrapper.innerClose);
        }
        ParsedPlan plan = plan(statementId, sql);
        if (plan.ambiguous)
        {
            // 单驱动表注入点无法安全定位：全语句词边界扫描兜底——
            // 命中任一白名单隔离表 → fail-closed 拒绝；完全不涉及隔离表 → 放行（02 ADR-01 细化）
            if (referencesIsolationTable(sql))
            {
                throw fail(statementId, "语句为无法安全注入的形态（CTE/派生表/UNION/驱动表不可识别）且涉及隔离表，已拒绝执行（fail-closed）");
            }
            return sql;
        }
        if (!plan.isolated)
        {
            // N-3/N-5：共享驱动表放行前，扫描括号内（IN/EXISTS/标量子查询，深度>0）是否引用隔离表——
            // 仅在租户隔离激活（TenantContext.getTenantId() != null）时执行：上下文为空 = 全量语义，
            // 不注入即无泄露面，跳过扫描直接放行，不 fail-closed 误杀合法查询（超管全量视角下
            // 租户列表等共享表语句由此放行）。本方法现有调用链（intercept 入口空上下文早退、count
            // 包裹递归传递非空值）下该条件恒真，此处显式化为纵深防御，杜绝未来调用路径绕过入口门控。
            // 驱动表不在白名单才会进入本分支，命中必位于子查询等非驱动表位置且不受注入 → fail-closed
            // （保守正确，34 号 N-3 口径）；顶层 join/逗号关联/insert-select 来源（深度 0）维持放行（披露边界）
            if (TenantContext.getTenantId() != null && referencesIsolationTableInSubquery(sql))
            {
                throw fail(statementId, "共享表语句的子查询引用了隔离表，子查询无法注入租户条件，已拒绝执行（fail-closed）");
            }
            return sql;
        }
        String literal = tenantLiteral(tenantId);
        switch (plan.type)
        {
            case "select":
                return rewriteSelect(statementId, sql, plan, literal);
            case "update":
            case "delete":
                return rewriteUpdateOrDelete(statementId, sql, plan, literal);
            case "insert":
                return rewriteInsert(statementId, sql, plan, literal);
            default:
                return sql;
        }
    }

    /**
     * 识别 PageHelper 包裹型 count（N-1）：{@code select count(0|*) from ( 内层SQL ) [as] [别名]}，
     * 且闭括号后仅允许空白与单个别名（PageHelper 恒为 table_count）——其后出现其他顶层子句
     * 不视为包裹形态，回落正常解析（歧义 fail-closed 扫描兜底）；括号不配对同样不视为包裹
     */
    private static CountWrapper matchCountWrapper(String sql)
    {
        Matcher m = COUNT_WRAPPER.matcher(sql);
        if (!m.lookingAt())
        {
            return null;
        }
        int innerOpen = m.end() - 1;
        int innerClose = findMatchingParen(sql, innerOpen);
        if (innerClose < 0)
        {
            return null;
        }
        String tail = sql.substring(innerClose + 1);
        if (!tail.matches("\\s*(?:(?:as\\s+)?[a-zA-Z][a-zA-Z0-9_$]*)?\\s*"))
        {
            return null;
        }
        return new CountWrapper(innerOpen, innerClose, sql.substring(innerOpen + 1, innerClose));
    }

    /**
     * PageHelper 包裹型 count 的剥离信息：内层括号位置与内层原 SQL（即原 MappedStatement 语义）
     */
    private static final class CountWrapper
    {
        private final int innerOpen;
        private final int innerClose;
        private final String innerSql;

        private CountWrapper(int innerOpen, int innerClose, String innerSql)
        {
            this.innerOpen = innerOpen;
            this.innerClose = innerClose;
            this.innerSql = innerSql;
        }
    }

    /**
     * SELECT：有 where → 「where cond and (原条件)」；无 where → 在首个顶层子句关键字前或语句末尾插「 where cond」
     */
    private String rewriteSelect(String statementId, String sql, ParsedPlan plan, String literal)
    {
        String cond = tenantCondition(plan, literal);
        int wherePos = findTopLevelWord(sql, 0, "where");
        if (wherePos >= 0)
        {
            int whereEnd = findWhereEnd(sql, wherePos + "where".length());
            String origin = sql.substring(wherePos + "where".length(), whereEnd).trim();
            if (origin.isEmpty())
            {
                throw fail(statementId, "where 子句内容为空，无法定位注入点");
            }
            return sql.substring(0, wherePos) + "where " + cond + " and (" + origin + ")" + sql.substring(whereEnd);
        }
        int end = findWhereEnd(sql, 0);
        return sql.substring(0, end) + " where " + cond + sql.substring(end);
    }

    /**
     * UPDATE/DELETE：有 where 同 SELECT 注入；无 where → fail-closed 拒绝（防全表跨租户改删）
     */
    private String rewriteUpdateOrDelete(String statementId, String sql, ParsedPlan plan, String literal)
    {
        int wherePos = findTopLevelWord(sql, 0, "where");
        if (wherePos < 0)
        {
            throw fail(statementId, plan.type + " 隔离表语句缺少 where 子句，已拒绝执行（fail-closed）");
        }
        int whereEnd = findWhereEnd(sql, wherePos + "where".length());
        String origin = sql.substring(wherePos + "where".length(), whereEnd).trim();
        if (origin.isEmpty())
        {
            throw fail(statementId, "where 子句内容为空，无法定位注入点");
        }
        String cond = tenantCondition(plan, literal);
        return sql.substring(0, wherePos) + "where " + cond + " and (" + origin + ")" + sql.substring(whereEnd);
    }

    /**
     * INSERT：列清单尾插 tenant_id、<b>每个</b> values 元组在闭括号前尾插同一 Long 字面量
     * （列尾插 ↔ 值尾插对称，逐元组列值对齐；多行 VALUES 每个元组都注入，P1/P8）；
     * 列清单已含 tenant_id 则跳过（幂等）；缺显式列清单 → fail-closed 拒绝（项目 XML 全部显式列清单）
     */
    private String rewriteInsert(String statementId, String sql, ParsedPlan plan, String literal)
    {
        if (!plan.explicitColumns)
        {
            throw fail(statementId, "insert 隔离表语句[" + plan.table + "]缺少显式列清单，已拒绝执行（fail-closed）");
        }
        Matcher m = INSERT_TABLE.matcher(sql);
        if (!m.lookingAt())
        {
            throw fail(statementId, "insert 列清单定位失败");
        }
        int colOpen = m.end() - 1;
        int colClose = findMatchingParen(sql, colOpen);
        if (colClose < 0)
        {
            throw fail(statementId, "insert 列清单括号不配对");
        }
        String columns = sql.substring(colOpen + 1, colClose);
        if (columns.trim().isEmpty())
        {
            throw fail(statementId, "insert 列清单为空，已拒绝执行（fail-closed）");
        }
        if (TENANT_ID_COLUMN.matcher(columns).find())
        {
            return sql;
        }
        int valuesPos = findTopLevelWord(sql, colClose, "values");
        if (valuesPos < 0)
        {
            // 兼容 MySQL VALUE 单数形态
            valuesPos = findTopLevelWord(sql, colClose, "value");
        }
        if (valuesPos < 0)
        {
            throw fail(statementId, "insert 语句未找到 values 子句，已拒绝执行");
        }
        // 列清单尾插 tenant_id，再逐元组在各自闭括号前尾插字面量（findMatchingParen 感知嵌套括号与字符串字面量：
        // 'a(b,' 与 sysdate() 均不干扰元组配对），两处插入位置对称 → 列值逐列对齐
        StringBuilder sb = new StringBuilder(sql.length() + 16).append(sql, 0, colClose).append(", tenant_id");
        int appended = colClose;
        int searchFrom = valuesPos + "values".length();
        int tuples = 0;
        while (true)
        {
            int tupleOpen = findNextParen(sql, searchFrom);
            if (tupleOpen < 0)
            {
                if (tuples == 0)
                {
                    throw fail(statementId, "insert 语句未找到 values 值清单，已拒绝执行");
                }
                break;
            }
            int tupleClose = findMatchingParen(sql, tupleOpen);
            if (tupleClose < 0)
            {
                throw fail(statementId, "insert values 元组括号不配对");
            }
            sb.append(sql, appended, tupleClose).append(", ").append(literal).append(')');
            appended = tupleClose + 1;
            tuples++;
            // 仅当元组闭括号后的首个顶层非空白字符为 ','（多行 VALUES 同行元组）才继续；其余（语句尾/ON DUPLICATE 等）终止
            int next = nextContentPos(sql, appended);
            if (next < 0 || sql.charAt(next) != ',')
            {
                break;
            }
            searchFrom = next + 1;
        }
        sb.append(sql, appended, sql.length());
        return sb.toString();
    }

    private String tenantCondition(ParsedPlan plan, String literal)
    {
        return (plan.alias != null ? plan.alias + "." : "") + "tenant_id = " + literal;
    }

    /**
     * Long 强校验后内联十进制字面量（来源虽为 Long 类型，仍按契约校验，杜绝拼接注入面）
     */
    private String tenantLiteral(Long tenantId)
    {
        String literal = String.valueOf(tenantId.longValue());
        Long.parseLong(literal);
        return literal;
    }

    /**
     * 取解析计划：statementId 缓存命中且形状校验一致则复用，否则重新解析并回写缓存
     */
    private ParsedPlan plan(String statementId, String sql)
    {
        ParsedPlan cached = planCache.get(statementId);
        if (cached != null && cached.sameShape(sql))
        {
            return cached;
        }
        ParsedPlan plan = parsePlan(sql);
        planCache.put(statementId, plan);
        return plan;
    }

    private ParsedPlan parsePlan(String sql)
    {
        String type = firstWord(sql);
        TableRef ref = TableRef.extract(sql, type);
        if (ref == null)
        {
            // 驱动表无法识别（WITH/CTE、FROM 派生表 (select、别名前置 DELETE、顶层无 from 等形态，
            // SELECT_TABLE 均不匹配）：单驱动表注入点不可定位 → 标记歧义形态，由 rewrite 做 fail-closed 扫描（P7）
            return new ParsedPlan(type, "", null, false, false, true);
        }
        boolean isolated = isIsolationTable(ref.table);
        // SELECT 含顶层 UNION：注入仅覆盖首分支，第二分支的隔离表会漏隔离 → 同样走 fail-closed 扫描（P7）
        boolean ambiguous = hasTopLevelUnion(sql, type);
        return new ParsedPlan(type, ref.table, ref.alias, isolated, ref.explicitColumns, ambiguous);
    }

    private boolean isIsolationTable(String table)
    {
        for (String configured : tenantProperties.getTables())
        {
            if (configured != null && configured.trim().equalsIgnoreCase(table))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * 解析 statementId（RoutingStatementHandler 经 delegate 取 MappedStatement）；
     * 取不到时回退 SQL 指纹（仅影响缓存粒度与排障日志，不影响注入正确性）
     */
    private String resolveStatementId(StatementHandler handler, String sql)
    {
        try
        {
            MetaObject meta = SystemMetaObject.forObject(handler);
            if (meta.hasGetter("delegate"))
            {
                meta = SystemMetaObject.forObject(meta.getValue("delegate"));
            }
            Object ms = meta.getValue("mappedStatement");
            if (ms instanceof MappedStatement)
            {
                return ((MappedStatement) ms).getId();
            }
        }
        catch (Exception e)
        {
            // 降级到 SQL 指纹
        }
        return "sql@" + Integer.toHexString(sql.hashCode());
    }

    /**
     * 反射回写 BoundSql.sql（MyBatis BoundSql 仅暴露 getSql；改写发生在 PageHelper 包裹之后，两者互不干扰）
     */
    private void applySql(BoundSql boundSql, String finalSql)
    {
        try
        {
            Field sqlField = BoundSql.class.getDeclaredField("sql");
            sqlField.setAccessible(true);
            sqlField.set(boundSql, finalSql);
        }
        catch (Exception e)
        {
            log.error("[tenant] BoundSql.sql 回写失败，语句拒绝执行（fail-closed）", e);
            throw new TenantException("租户隔离注入失败：无法回写 BoundSql.sql", e);
        }
    }

    private TenantException fail(String statementId, String reason)
    {
        log.error("[tenant] 语句拒绝执行（fail-closed）{}: {}", statementId, reason);
        return new TenantException("租户隔离注入失败[" + statementId + "]：" + reason);
    }

    private static String firstWord(String sql)
    {
        Matcher m = FIRST_WORD.matcher(sql);
        return m.lookingAt() ? m.group(1).toLowerCase(Locale.ROOT) : "";
    }

    /**
     * 驱动表/目标表解析结果
     */
    private static final class TableRef
    {
        private final String table;
        private final String alias;
        /** 仅 INSERT 有意义：是否存在显式列清单 */
        private final boolean explicitColumns;

        private TableRef(String table, String alias, boolean explicitColumns)
        {
            this.table = table;
            this.alias = alias;
            this.explicitColumns = explicitColumns;
        }

        /**
         * 按语句类型提取表名[别名]：SELECT 取顶层 from（括号感知，规避 select 列表内子查询误判）
         */
        private static TableRef extract(String sql, String type)
        {
            switch (type)
            {
                case "select":
                {
                    int fromPos = findTopLevelWord(sql, 0, "from");
                    if (fromPos < 0)
                    {
                        return null;
                    }
                    Matcher m = SELECT_TABLE.matcher(sql);
                    m.region(fromPos, sql.length());
                    if (!m.lookingAt())
                    {
                        return null;
                    }
                    return new TableRef(m.group(1).toLowerCase(Locale.ROOT), normalizeAlias(m.group(3)), true);
                }
                case "update":
                {
                    Matcher m = UPDATE_TABLE.matcher(sql);
                    if (!m.lookingAt())
                    {
                        return null;
                    }
                    return new TableRef(m.group(1).toLowerCase(Locale.ROOT), normalizeAlias(m.group(3)), true);
                }
                case "delete":
                {
                    Matcher m = DELETE_TABLE.matcher(sql);
                    if (!m.lookingAt())
                    {
                        return null;
                    }
                    return new TableRef(m.group(1).toLowerCase(Locale.ROOT), normalizeAlias(m.group(3)), true);
                }
                case "insert":
                {
                    Matcher m = INSERT_TABLE.matcher(sql);
                    if (m.lookingAt())
                    {
                        return new TableRef(m.group(1).toLowerCase(Locale.ROOT), null, true);
                    }
                    m = INSERT_TARGET.matcher(sql);
                    if (m.lookingAt())
                    {
                        return new TableRef(m.group(1).toLowerCase(Locale.ROOT), null, false);
                    }
                    return null;
                }
                default:
                    return null;
            }
        }

        private static String normalizeAlias(String alias)
        {
            if (alias == null)
            {
                return null;
            }
            String lower = alias.toLowerCase(Locale.ROOT);
            return NON_ALIAS_KEYWORDS.contains(lower) ? null : lower;
        }
    }

    /**
     * 解析计划（缓存值；sameShape 对动态 SQL 同 ID 不同形做守卫，形状漂移即重解析）
     */
    private static final class ParsedPlan
    {
        private final String type;
        private final String table;
        private final String alias;
        private final boolean isolated;
        private final boolean explicitColumns;
        /** 歧义形态（CTE/派生表/顶层 UNION/驱动表不可识别）：无法安全定位注入点，需 fail-closed 词边界扫描兜底 */
        private final boolean ambiguous;

        private ParsedPlan(String type, String table, String alias, boolean isolated, boolean explicitColumns,
                boolean ambiguous)
        {
            this.type = type;
            this.table = table;
            this.alias = alias;
            this.isolated = isolated;
            this.explicitColumns = explicitColumns;
            this.ambiguous = ambiguous;
        }

        private boolean sameShape(String sql)
        {
            if (!type.equals(firstWord(sql)))
            {
                return false;
            }
            TableRef ref = TableRef.extract(sql, type);
            if (ref == null || !ref.table.equals(table) || !Objects.equals(ref.alias, alias)
                    || ref.explicitColumns != explicitColumns)
            {
                return false;
            }
            // 歧义标记（顶层 UNION 有无）参与形状比对：动态 SQL 同 ID 在两形态间漂移时重解析，防误复用
            return ambiguous == hasTopLevelUnion(sql, type);
        }
    }

    /**
     * 在 [from, len) 内定位首个处于顶层（括号深度 0、跳过字符串/反引号字面量）的独立单词
     */
    private static int findTopLevelWord(String sql, int from, String word)
    {
        int depth = 0;
        for (int i = 0; i < sql.length(); i++)
        {
            char c = sql.charAt(i);
            if (c == '\'' || c == '`')
            {
                i = skipLiteral(sql, i, c);
                continue;
            }
            if (c == '(')
            {
                depth++;
                continue;
            }
            if (c == ')')
            {
                depth--;
                continue;
            }
            if (depth == 0 && i >= from && matchesWordAt(sql, i, word))
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * 定位 where 表达式结束位置：首个顶层子句关键字处，无则语句末尾
     */
    private static int findWhereEnd(String sql, int from)
    {
        int end = sql.length();
        for (String terminator : CLAUSE_TERMINATORS)
        {
            int pos = findTopLevelWord(sql, from, terminator);
            if (pos >= 0 && pos < end)
            {
                end = pos;
            }
        }
        return end;
    }

    /**
     * 定位与 open 配对的右括号（括号深度 + 字符串/反引号字面量感知）
     */
    private static int findMatchingParen(String sql, int open)
    {
        int depth = 0;
        for (int i = open; i < sql.length(); i++)
        {
            char c = sql.charAt(i);
            if (c == '\'' || c == '`')
            {
                i = skipLiteral(sql, i, c);
                continue;
            }
            if (c == '(')
            {
                depth++;
            }
            else if (c == ')')
            {
                depth--;
                if (depth == 0)
                {
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * 定位 [from, len) 内首个左括号（跳过字符串/反引号字面量；values 与首元组间无其他顶层括号）
     */
    private static int findNextParen(String sql, int from)
    {
        for (int i = 0; i < sql.length(); i++)
        {
            char c = sql.charAt(i);
            if (c == '\'' || c == '`')
            {
                i = skipLiteral(sql, i, c);
                continue;
            }
            if (c == '(' && i >= from)
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * 定位 [from, len) 内首个非空白字符下标（注释已在解析前剥离），无则 -1；
     * 用于多行 VALUES 判定：元组闭括号后首个内容字符为 ',' 才继续下一元组
     */
    private static int nextContentPos(String sql, int from)
    {
        for (int i = from; i < sql.length(); i++)
        {
            if (!Character.isWhitespace(sql.charAt(i)))
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * SELECT 是否含顶层 UNION（括号内子查询的 union 深度 > 0 不计入）
     */
    private static boolean hasTopLevelUnion(String sql, String type)
    {
        return "select".equals(type) && findTopLevelWord(sql, 0, "union") >= 0;
    }

    /**
     * 剥离 SQL 注释（块注释与 -- 行注释，各以一个空格占位保持分词）。
     * 字符串/反引号字面量内容原样保留（字面量内的注释词形不是注释）；
     * 未闭合块注释按注释到串尾处理。对应审查意见 P7/M3-#5 的前导注释与注释词形误定位缺口。
     */
    private static String stripComments(String sql)
    {
        if (sql.indexOf("/*") < 0 && sql.indexOf("--") < 0)
        {
            return sql;
        }
        StringBuilder sb = new StringBuilder(sql.length());
        int i = 0;
        while (i < sql.length())
        {
            char c = sql.charAt(i);
            if (c == '\'' || c == '`')
            {
                int close = skipLiteral(sql, i, c);
                sb.append(sql, i, close + 1);
                i = close + 1;
                continue;
            }
            if (c == '/' && i + 1 < sql.length() && sql.charAt(i + 1) == '*')
            {
                int end = sql.indexOf("*/", i + 2);
                sb.append(' ');
                i = end < 0 ? sql.length() : end + 2;
                continue;
            }
            if (c == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-')
            {
                int end = sql.indexOf('\n', i + 2);
                sb.append(' ');
                i = end < 0 ? sql.length() : end;
                continue;
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    /**
     * 全语句词边界扫描隔离表白名单（歧义形态 fail-closed 兜底，P7/M3）：
     * 跳过单引号字符串字面量（值内容不算表引用，避免 LIKE 值误伤共享表语句）；
     * 反引号为标识符引用不跳过——反引号包裹的隔离表名必须命中（堵反引号表名逃逸形态）
     */
    private boolean referencesIsolationTable(String sql)
    {
        for (String table : tenantProperties.getTables())
        {
            if (table == null || table.trim().isEmpty())
            {
                continue;
            }
            if (containsTableWord(sql, table.trim()))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean containsTableWord(String sql, String word)
    {
        for (int i = 0; i < sql.length(); i++)
        {
            char c = sql.charAt(i);
            if (c == '\'')
            {
                i = skipLiteral(sql, i, c);
                continue;
            }
            if (matchesWordAt(sql, i, word))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * 子查询位置隔离表扫描（共享驱动表放行前兜底，N-3）：仅命中括号内（IN/EXISTS/标量子查询、
     * 派生表内容，深度>0）的隔离表引用。跳过单引号字符串字面量（值内容不算表引用）；
     * 反引号内容不跳过（反引号包裹的隔离表名必须命中）。驱动表不在白名单才会走到此路径，
     * 故命中即位于非驱动表位置；顶层 join/逗号关联/insert-select 来源（深度 0）不在扫描范围，
     * 维持既有放行行为（披露边界，避免误杀 selectRoleList 等合法 join 语句）
     */
    private boolean referencesIsolationTableInSubquery(String sql)
    {
        for (String table : tenantProperties.getTables())
        {
            if (table == null || table.trim().isEmpty())
            {
                continue;
            }
            if (containsTableWordInSubquery(sql, table.trim()))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean containsTableWordInSubquery(String sql, String word)
    {
        int depth = 0;
        for (int i = 0; i < sql.length(); i++)
        {
            char c = sql.charAt(i);
            if (c == '\'')
            {
                i = skipLiteral(sql, i, c);
                continue;
            }
            if (c == '(')
            {
                depth++;
                continue;
            }
            if (c == ')')
            {
                depth--;
                continue;
            }
            if (depth > 0 && matchesWordAt(sql, i, word))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * 跳过引号字面量：返回闭引号下标（'' 与 \' 转义感知；未闭合则回串尾）
     */
    private static int skipLiteral(String sql, int open, char quote)
    {
        for (int i = open + 1; i < sql.length(); i++)
        {
            char c = sql.charAt(i);
            if (c == '\\' && quote == '\'')
            {
                i++;
                continue;
            }
            if (c == quote)
            {
                if (quote == '\'' && i + 1 < sql.length() && sql.charAt(i + 1) == '\'')
                {
                    i++;
                    continue;
                }
                return i;
            }
        }
        return sql.length() - 1;
    }

    private static boolean matchesWordAt(String sql, int pos, String word)
    {
        int len = word.length();
        if (pos + len > sql.length())
        {
            return false;
        }
        if (pos > 0 && isWordChar(sql.charAt(pos - 1)))
        {
            return false;
        }
        if (pos + len < sql.length() && isWordChar(sql.charAt(pos + len)))
        {
            return false;
        }
        return sql.regionMatches(true, pos, word, 0, len);
    }

    private static boolean isWordChar(char c)
    {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '$';
    }
}
