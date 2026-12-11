package edu.course.tests.framework;

import edu.course.minispring.api.BeanFactory;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.metrics.MetricsBeanFactory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MetricsBeanFactoryTest {
    @Test
    void decoratesBothLookupFormsAndKeepsOriginalFailureAndImmutableSnapshot() {
        Object bean = new Object();
        var failure = new IllegalArgumentException("missing");
        var factory = new MetricsBeanFactory(new BeanFactory() {
            public Object getBean(String name) {
                if ("ok".equals(name)) return bean;
                throw failure;
            }
            public <T> T getBean(Class<T> type) { return type.cast(bean); }
        });
        var before = factory.getBeanAccessStats();
        assertSame(bean, factory.getBean("ok"));
        assertSame(bean, factory.getBean(Object.class));
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> factory.getBean("missing")));
        assertEquals(new BeanAccessStats(0, 0, 0), before);
        assertEquals(new BeanAccessStats(3, 2, 1), factory.getBeanAccessStats());
    }
}
