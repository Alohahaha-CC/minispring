package edu.course.minispring.metrics;

import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.BeanFactory;
import java.util.Objects;
import java.util.function.Supplier;

/** 装饰 BeanFactory，统计请求结果；内部依赖解析应直接使用被装饰工厂。 */
public final class MetricsBeanFactory implements BeanFactory {
    private final BeanFactory delegate;
    private long successful;
    private long failed;

    public MetricsBeanFactory(BeanFactory delegate) {
        this.delegate = Objects.requireNonNull(delegate);
    }

    @Override
    public Object getBean(String name) {
        return measure(() -> delegate.getBean(name));
    }

    @Override
    public <T> T getBean(Class<T> type) {
        return measure(() -> delegate.getBean(type));
    }

    private synchronized <T> T measure(Supplier<T> request) {
        try {
            T result = request.get();
            successful++;
            return result;
        } catch (RuntimeException | Error failure) {
            failed++;
            throw failure;
        }
    }

    public synchronized BeanAccessStats getBeanAccessStats() {
        return new BeanAccessStats(successful + failed, successful, failed);
    }
}
