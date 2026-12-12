package edu.course.minispring.context;

import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class DefaultBeanFactoryTest {

    @Test
    void defaultFactoryDelegatesToContextWithoutAddingMetrics() {
        try (MiniApplicationContext context =
                     new MiniApplicationContext(message -> { })) {

            context.register(
                    "greeting",
                    GreetingService.class,
                    ScopeType.SINGLETON
            );

            context.start();

            DefaultBeanFactory factory = new DefaultBeanFactory(context);

            Greeting first = (Greeting) factory.getBean("greeting");
            Greeting second = factory.getBean(Greeting.class);

            assertSame(first, second);
            assertEquals("hello", first.greet());

            // DefaultBeanFactory 是被 MetricsBeanFactory 包装的原始工厂；
            // 自身调用不应记为 ApplicationContext 的外部访问。
            assertEquals(
                    new BeanAccessStats(0, 0, 0),
                    context.getBeanAccessStats()
            );
        }
    }

    interface Greeting {
        String greet();
    }

    public static class GreetingService implements Greeting {

        public GreetingService() {
        }

        @Override
        public String greet() {
            return "hello";
        }
    }
}