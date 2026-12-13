package edu.course.tests.framework;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.beans.BeanCreationException;
import edu.course.minispring.context.MiniApplicationContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Callable;
import static org.junit.jupiter.api.Assertions.*;

class ContextAopMetricsTest {
    private static final List<String> lifecycle = new ArrayList<>();
    private static int attempts;

    public interface Greeting { String greet(); }
    public interface Extra { String extra(); }
    public static class Service implements Greeting, Extra {
        boolean ready;
        public Service() { }
        @Init public void init() { ready = true; lifecycle.add("init"); }
        @Destroy public void destroy() { lifecycle.add("destroy"); }
        @Monitored public String greet() {
            assertTrue(ready, "Target must be initialized before invocation");
            return "hello";
        }
        public String extra() { return "extra"; }
    }
    public static class ChildService extends Service {
        public ChildService() { }
        @Init public void init() { super.init(); }
        @Destroy public void destroy() { super.destroy(); }
    }
    public static class Consumer {
        final Greeting service;
        public Consumer(@Qualifier("service") Greeting service) { this.service = service; }
        @Destroy public void destroy() { lifecycle.add("consumer-destroy"); }
    }
    public static class ConcreteConsumer {
        public ConcreteConsumer(Service service) { }
    }
    public static class NoInterface {
        public NoInterface() { }
        @Monitored public void run() { }
    }
    public static class FlakyService implements Greeting {
        public FlakyService() { }
        @Init public void init() { if (++attempts == 1) throw new IllegalStateException("retry"); }
        @Monitored public String greet() { return "recovered"; }
    }
    public static class BrokenDestroy {
        public BrokenDestroy() { }
        @Destroy public void destroy() { throw new IllegalStateException("cleanup failed"); }
    }

    @BeforeEach
    void reset() { lifecycle.clear(); attempts = 0; }

    private MiniApplicationContext context(ScopeType scope, List<String> logs) {
        var context = new MiniApplicationContext(logs::add);
        context.register("service", Service.class, scope);
        context.start();
        return context;
    }

    @Test
    void contextAutomaticallyReturnsSameProxyAcrossNamesAndInterfaces() {
        var logs = new ArrayList<String>();
        try (var context = context(ScopeType.SINGLETON, logs)) {
            Greeting service = context.getBean(Greeting.class);
            assertTrue(Proxy.isProxyClass(service.getClass()));
            assertSame(service, context.getBean("service"));
            assertSame(service, context.getBean(Extra.class));
            assertEquals("hello", service.greet());
            assertEquals(5, logs.size());
            assertEquals("extra", context.getBean(Extra.class).extra());
            assertEquals(5, logs.size(), "Unannotated methods must not be enhanced");
            assertEquals(new BeanAccessStats(4, 4, 0), context.getBeanAccessStats());
        }
        assertEquals(List.of("init", "destroy"), lifecycle);
    }

    @Test
    void t13_constructorInjectionUsesProxyAndDoesNotIncreaseExternalCount() {
        var logs = new ArrayList<String>();
        try (var context = new MiniApplicationContext(logs::add)) {
            context.register("service", Service.class, ScopeType.SINGLETON);
            context.register("consumer", Consumer.class, ScopeType.SINGLETON);
            context.start();
            Consumer consumer = context.getBean(Consumer.class);
            assertTrue(Proxy.isProxyClass(consumer.service.getClass()));
            assertEquals("hello", consumer.service.greet());
            assertEquals(new BeanAccessStats(1, 1, 0), context.getBeanAccessStats());
            assertEquals(5, logs.size());
        }
        assertEquals(List.of("init", "consumer-destroy", "destroy"), lifecycle);
    }

    @Test
    void prototypesHaveSeparateProxiesAndAreNotAutomaticallyDestroyed() {
        try (var context = context(ScopeType.PROTOTYPE, new ArrayList<>())) {
            var first = context.getBean(Greeting.class);
            var second = context.getBean(Greeting.class);
            assertNotSame(first, second);
            assertEquals("hello", first.greet());
            assertEquals("hello", second.greet());
        }
        assertEquals(List.of("init", "init"), lifecycle);
    }

    @Test
    void t12_defaultFactoryIntegrationCountsTwoSuccessesAndOneFailureOnly() {
        var logs = new ArrayList<String>();
        try (var context = new MiniApplicationContext(logs::add)) {
            context.register("service", Service.class, ScopeType.SINGLETON);
            context.register("consumer", Consumer.class, ScopeType.SINGLETON);
            context.start();
            assertEquals(new BeanAccessStats(0, 0, 0), context.getBeanAccessStats());

            // 第一次对外获取会递归创建 service，但只计一个请求。
            Consumer consumer = context.getBean(Consumer.class);
            assertEquals(new BeanAccessStats(1, 1, 0), context.getBeanAccessStats());
            Greeting service = (Greeting) context.getBean("service");
            assertSame(consumer.service, service);
            assertTrue(Proxy.isProxyClass(service.getClass()));
            var failure = assertThrows(BeanCreationException.class, () -> context.getBean("missing"));
            assertTrue(failure.getMessage().contains("missing"));
            assertEquals(new BeanAccessStats(3, 2, 1), context.getBeanAccessStats());

            // 业务方法执行不会被误算为 Bean 获取请求，代理仍正常增强。
            assertEquals("hello", consumer.service.greet());
            assertEquals("hello", service.greet());
            assertEquals(10, logs.size());
            assertEquals(new BeanAccessStats(3, 2, 1), context.getBeanAccessStats());
        }
        assertEquals(List.of("init", "consumer-destroy", "destroy"), lifecycle);
    }

    @Test
    void successAndFailureAreCountedOnceIncludingInvalidState() {
        var context = new MiniApplicationContext(message -> { });
        context.register("service", Service.class, ScopeType.SINGLETON);
        assertThrows(IllegalStateException.class, () -> context.getBean("service"));
        context.start();
        context.getBean(Greeting.class);
        assertThrows(BeanCreationException.class, () -> context.getBean("missing"));
        assertThrows(IllegalArgumentException.class, () -> context.getBean((Class<?>) null));
        context.close();
        assertThrows(IllegalStateException.class, () -> context.getBean(Greeting.class));
        assertEquals(new BeanAccessStats(5, 1, 4), context.getBeanAccessStats());
        assertEquals(new BeanAccessStats(5, 1, 4), context.getBeanAccessStats());
    }

    @Test
    void failedInitializationIsNotCachedAndCanBeRetried() {
        try (var context = new MiniApplicationContext(message -> { })) {
            context.register("flaky", FlakyService.class, ScopeType.SINGLETON);
            context.start();
            assertThrows(BeanCreationException.class, () -> context.getBean(Greeting.class));
            assertEquals("recovered", context.getBean(Greeting.class).greet());
            assertEquals(2, attempts);
            assertEquals(new BeanAccessStats(2, 1, 1), context.getBeanAccessStats());
        }
    }

    @Test
    void t11_concreteLookupAndInjectionReportInterfaceRequirement() {
        try (var context = new MiniApplicationContext(message -> { })) {
            context.register("service", Service.class, ScopeType.SINGLETON);
            context.register("consumer", ConcreteConsumer.class, ScopeType.SINGLETON);
            context.start();
            assertTrue(assertThrows(BeanCreationException.class,
                    () -> context.getBean(Service.class)).getMessage().contains("interface"));
            assertTrue(assertThrows(BeanCreationException.class,
                    () -> context.getBean(ConcreteConsumer.class)).getMessage().contains("interface"));
            assertEquals(new BeanAccessStats(2, 0, 2), context.getBeanAccessStats());
        }
    }

    @Test
    void annotatedMethodWithoutInterfaceIsRejectedClearly() {
        try (var context = new MiniApplicationContext(message -> { })) {
            context.register("invalid", NoInterface.class, ScopeType.SINGLETON);
            context.start();
            var failure = assertThrows(BeanCreationException.class, () -> context.getBean("invalid"));
            assertTrue(failure.getCause().getMessage().contains("interface"));
            assertThrows(BeanCreationException.class, () -> context.getBean("invalid"));
            assertEquals(new BeanAccessStats(2, 0, 2), context.getBeanAccessStats());
        }
    }

    @Test
    void inheritedInterfacesAndMonitoredMethodsAreProxied() {
        try (var context = new MiniApplicationContext(message -> { })) {
            context.register("child", ChildService.class, ScopeType.SINGLETON);
            context.start();
            assertEquals("hello", context.getBean(Greeting.class).greet());
            assertTrue(context.getBean("child") instanceof Extra);
        }
    }

    @Test
    void destroyFailureStillCleansUpOtherTargetsAndCloseIsIdempotent() {
        var context = new MiniApplicationContext(message -> { });
        context.register("service", Service.class, ScopeType.SINGLETON);
        context.register("broken", BrokenDestroy.class, ScopeType.SINGLETON);
        context.start();
        context.getBean(Greeting.class);
        context.getBean("broken");
        assertThrows(BeanCreationException.class, context::close);
        context.close();
        assertEquals(List.of("init", "destroy"), lifecycle);
    }

    @Test
    void concurrentLookupsKeepSingletonIdentityAndConsistentCounts() throws Exception {
        try (var context = context(ScopeType.SINGLETON, new ArrayList<>());
             var executor = Executors.newFixedThreadPool(4)) {
            List<Callable<Object>> requests = new ArrayList<>();
            for (int i = 0; i < 40; i++) requests.add(() -> context.getBean("service"));
            var results = executor.invokeAll(requests);
            Object first = results.getFirst().get();
            for (var result : results) assertSame(first, result.get());
            assertEquals(new BeanAccessStats(40, 40, 0), context.getBeanAccessStats());
        }
    }
}
