package edu.course.minispring.context;

import edu.course.minispring.api.BeanFactory;

import java.util.Objects;

/**
 * 默认 BeanFactory：负责原始 Bean 查找与创建入口。
 *
 * 它不统计请求；对外统计由 MetricsBeanFactory 包装本类完成。
 * 包级可见，避免应用绕过 MiniApplicationContext 直接访问。
 */
final class DefaultBeanFactory implements BeanFactory {

    private final MiniApplicationContext context;

    DefaultBeanFactory(MiniApplicationContext context) {
        this.context = Objects.requireNonNull(context);
    }

    @Override
    public Object getBean(String name) {
        return context.lookup(name);
    }

    @Override
    public <T> T getBean(Class<T> type) {
        return context.lookup(type);
    }
}