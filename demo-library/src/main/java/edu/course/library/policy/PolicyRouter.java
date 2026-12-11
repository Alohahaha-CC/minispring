package edu.course.library.policy;

import edu.course.library.domain.LibraryException;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderType;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 策略路由：按读者类型选出策略。
 * 注册时校验"一种类型只能有一个策略"，查询时把"没有策略"变成明确的业务错误，
 * 避免返回 null 让调用方猜。
 */
public final class PolicyRouter {

    private final Map<ReaderType, BorrowPolicy> policies;

    public PolicyRouter(Collection<? extends BorrowPolicy> policies) {
        Objects.requireNonNull(policies, "策略集合不能为空");
        EnumMap<ReaderType, BorrowPolicy> registered = new EnumMap<>(ReaderType.class);
        for (BorrowPolicy policy : policies) {
            Objects.requireNonNull(policy, "策略不能为空");
            BorrowPolicy previous = registered.putIfAbsent(policy.readerType(), policy);
            if (previous != null) {
                throw new IllegalArgumentException("读者类型[" + policy.readerType().label() + "]配置了重复策略");
            }
        }
        if (registered.isEmpty()) {
            throw new IllegalArgumentException("至少需要配置一个借阅策略");
        }
        this.policies = Collections.unmodifiableMap(registered);
    }

    /** 业务默认配置：学生 14 天、教师 30 天。 */
    public static PolicyRouter defaults() {
        return new PolicyRouter(List.of(new StudentPolicy(), new TeacherPolicy()));
    }

    public BorrowPolicy policyFor(Reader reader) {
        Objects.requireNonNull(reader, "读者不能为空");
        return policyFor(reader.type());
    }

    public BorrowPolicy policyFor(ReaderType type) {
        Objects.requireNonNull(type, "读者类型不能为空");
        BorrowPolicy policy = policies.get(type);
        if (policy == null) {
            throw new LibraryException("没有为读者类型[" + type.label() + "]配置借阅策略");
        }
        return policy;
    }

    public int loanDaysFor(Reader reader) {
        return policyFor(reader).loanDays();
    }
}
