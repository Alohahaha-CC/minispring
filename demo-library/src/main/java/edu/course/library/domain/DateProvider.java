package edu.course.library.domain;

import java.time.LocalDate;

/**
 * 业务日期来源。借期与逾期都依赖"今天"，抽成接口后测试可用固定日期，
 * 生产实现见 {@link SystemDateProvider}。
 */
@FunctionalInterface
public interface DateProvider {

    LocalDate today();
}
