package edu.course.tests.framework;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.beans.BeanCreationException;
import edu.course.minispring.context.MiniApplicationContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MiniApplicationContextTest {

    @AfterEach
    void resetFixtures() {
        CountingService.constructorCalls = 0;
        CountingService.initCalls = 0;
        LifecycleEvents.events.clear();
    }

    @Test
    void t01_registeredBeanCanBeFoundByNameAndInterface() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("greeting", GreetingService.class, ScopeType.SINGLETON);
            context.start();

            assertEquals("hello", ((Greeting) context.getBean("greeting")).message());
            assertEquals("hello", context.getBean(Greeting.class).message());
        }
    }

    @Test
    void t02_singletonIsLazyAndInitialisedOnce() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("counting", CountingService.class, ScopeType.SINGLETON);
            context.start();

            assertEquals(0, CountingService.constructorCalls);

            Object first = context.getBean("counting");
            Object second = context.getBean("counting");

            assertSame(first, second);
            assertEquals(1, CountingService.constructorCalls);
            assertEquals(1, CountingService.initCalls);
        }
    }

    @Test
    void t03_prototypeCreatesAndInitialisesEachInstance() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("counting", CountingService.class, ScopeType.PROTOTYPE);
            context.start();

            assertNotSame(context.getBean("counting"), context.getBean("counting"));
            assertEquals(2, CountingService.constructorCalls);
            assertEquals(2, CountingService.initCalls);
        }
    }

    @Test
    void t04_constructorDependencyIsResolvedAndSingletonDependencyIsReused() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("repository", Repository.class, ScopeType.SINGLETON);
            context.register("firstService", Service.class, ScopeType.PROTOTYPE);
            context.register("secondService", OtherService.class, ScopeType.PROTOTYPE);
            context.start();

            Service first = (Service) context.getBean("firstService");
            OtherService second = (OtherService) context.getBean("secondService");

            assertSame(first.repository, second.repository);
        }
    }

    @Test
    void t05_multipleCandidatesWithoutQualifierAreRejected() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("first", FirstGateway.class, ScopeType.SINGLETON);
            context.register("second", SecondGateway.class, ScopeType.SINGLETON);
            context.register("usesGateway", UsesGateway.class, ScopeType.SINGLETON);
            context.start();

            BeanCreationException error = assertThrows(
                    BeanCreationException.class,
                    () -> context.getBean("usesGateway")
            );

            assertTrue(error.getMessage().contains("Ambiguous"));
        }
    }

    @Test
    void t06_qualifierSelectsExactCandidateAndReportsInvalidNameOrType() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("first", FirstGateway.class, ScopeType.SINGLETON);
            context.register("second", SecondGateway.class, ScopeType.SINGLETON);
            context.register("qualified", QualifiedGatewayUser.class, ScopeType.SINGLETON);
            context.register("wrongType", Repository.class, ScopeType.SINGLETON);
            context.register("badName", MissingQualifiedGatewayUser.class, ScopeType.SINGLETON);
            context.register("badType", WrongQualifiedGatewayUser.class, ScopeType.SINGLETON);
            context.start();

            QualifiedGatewayUser user =
                    (QualifiedGatewayUser) context.getBean("qualified");

            assertEquals("second", user.gateway.id());

            assertTrue(assertThrows(
                    BeanCreationException.class,
                    () -> context.getBean("badName")
            ).getMessage().contains("No bean named"));

            assertTrue(assertThrows(
                    BeanCreationException.class,
                    () -> context.getBean("badType")
            ).getMessage().contains("not"));
        }
    }

    @Test
    void t07_circularDependencyReportsPathAndDoesNotPoisonLaterCreation() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("a", CircularA.class, ScopeType.SINGLETON);
            context.register("b", CircularB.class, ScopeType.SINGLETON);
            context.register("healthy", GreetingService.class, ScopeType.SINGLETON);
            context.start();

            BeanCreationException error = assertThrows(
                    BeanCreationException.class,
                    () -> context.getBean("a")
            );

            assertTrue(error.getMessage().contains("a -> b -> a"));
            assertEquals("hello", ((Greeting) context.getBean("healthy")).message());
        }
    }

    @Test
    void t08_lifecycleRunsInitAndReverseSingletonDestroyOnlyOnce() {
        MiniApplicationContext context = new MiniApplicationContext();

        context.register("first", FirstLifecycle.class, ScopeType.SINGLETON);
        context.register("second", SecondLifecycle.class, ScopeType.SINGLETON);
        context.register("prototype", PrototypeLifecycle.class, ScopeType.PROTOTYPE);
        context.start();

        context.getBean("first");
        context.getBean("second");
        context.getBean("prototype");

        context.close();
        context.close();

        assertEquals(
                List.of(
                        "init-first",
                        "init-second",
                        "init-prototype",
                        "destroy-second",
                        "destroy-first"
                ),
                LifecycleEvents.events
        );

        assertThrows(IllegalStateException.class, () -> context.getBean("first"));
    }

    @Test
    void extra_duplicateRegistrationIsRejectedImmediately() {
        MiniApplicationContext context = new MiniApplicationContext();

        context.register("one", GreetingService.class, ScopeType.SINGLETON);

        assertThrows(
                IllegalArgumentException.class,
                () -> context.register("one", GreetingService.class, ScopeType.SINGLETON)
        );

        context.close();
    }

    interface Greeting {
        String message();
    }

    interface Gateway {
        String id();
    }

    public static class GreetingService implements Greeting {
        public GreetingService() {
        }

        @Override
        public String message() {
            return "hello";
        }
    }

    public static class CountingService {
        static int constructorCalls;
        static int initCalls;

        public CountingService() {
            constructorCalls++;
        }

        @Init
        public void initialise() {
            initCalls++;
        }
    }

    public static class Repository {
        public Repository() {
        }
    }

    public static class Service {
        final Repository repository;

        public Service(Repository repository) {
            this.repository = repository;
        }
    }

    public static class OtherService {
        final Repository repository;

        public OtherService(Repository repository) {
            this.repository = repository;
        }
    }

    public static class FirstGateway implements Gateway {
        public FirstGateway() {
        }

        @Override
        public String id() {
            return "first";
        }
    }

    public static class SecondGateway implements Gateway {
        public SecondGateway() {
        }

        @Override
        public String id() {
            return "second";
        }
    }

    public static class UsesGateway {
        public UsesGateway(Gateway gateway) {
        }
    }

    public static class QualifiedGatewayUser {
        final Gateway gateway;

        public QualifiedGatewayUser(@Qualifier("second") Gateway gateway) {
            this.gateway = gateway;
        }
    }

    public static class MissingQualifiedGatewayUser {
        public MissingQualifiedGatewayUser(@Qualifier("missing") Gateway gateway) {
        }
    }

    public static class WrongQualifiedGatewayUser {
        public WrongQualifiedGatewayUser(@Qualifier("wrongType") Gateway gateway) {
        }
    }

    public static class CircularA {
        public CircularA(CircularB dependency) {
        }
    }

    public static class CircularB {
        public CircularB(CircularA dependency) {
        }
    }

    static final class LifecycleEvents {
        static final List<String> events = new ArrayList<>();
    }

    public static class FirstLifecycle {
        public FirstLifecycle() {
        }

        @Init
        public void init() {
            LifecycleEvents.events.add("init-first");
        }

        @Destroy
        public void destroy() {
            LifecycleEvents.events.add("destroy-first");
        }
    }

    public static class SecondLifecycle {
        public SecondLifecycle() {
        }

        @Init
        public void init() {
            LifecycleEvents.events.add("init-second");
        }

        @Destroy
        public void destroy() {
            LifecycleEvents.events.add("destroy-second");
        }
    }

    public static class PrototypeLifecycle {
        public PrototypeLifecycle() {
        }

        @Init
        public void init() {
            LifecycleEvents.events.add("init-prototype");
        }

        @Destroy
        public void destroy() {
            LifecycleEvents.events.add("destroy-prototype");
        }
    }
}