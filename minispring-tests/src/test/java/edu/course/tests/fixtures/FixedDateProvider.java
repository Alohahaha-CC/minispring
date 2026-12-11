package edu.course.tests.fixtures;

import edu.course.library.domain.DateProvider;

import java.time.LocalDate;

/**
 * 固定日期来源，供需要"由容器反射创建"的集成测试使用。
 *
 * <p>{@link DateProvider} 是只有一个方法的接口，lambda 不能被容器实例化；
 * 容器要求恰好一个 public 构造器，所以这里提供一个无参 public 构造器的具体类。
 * 用固定日期而不是 {@code LocalDate.now()}，借期断言就不会随运行日期变化。</p>
 */
public final class FixedDateProvider implements DateProvider {

    /** 业务"今天"，与 C 的业务测试保持一致。 */
    public static final LocalDate TODAY = LocalDate.of(2026, 3, 2);

    @Override
    public LocalDate today() {
        return TODAY;
    }
}
