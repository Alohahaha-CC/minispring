package edu.course.library.domain;

import java.time.LocalDate;

/** 默认实现：取所在时区的系统日期，可作为容器中的单例 Bean 注册。 */
public final class SystemDateProvider implements DateProvider {

    @Override
    public LocalDate today() {
        return LocalDate.now();
    }
}
