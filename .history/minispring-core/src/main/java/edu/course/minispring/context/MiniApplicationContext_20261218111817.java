package edu.course.minispring.context;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.api.ApplicationContext;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.aop.ProxyFactory;
import edu.course.minispring.beans.BeanCreationException;
import edu.course.minispring.beans.BeanDefinition;
import edu.course.minispring.metrics.MetricsBeanFactory;
import edu.course.minispring.scope.PrototypeScope;
import edu.course.minispring.scope.Scope;
import edu.course.minispring.scope.SingletonScope;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * MiniSpring 的统一入口。
 *
 * 对外请求路径：
 * MiniApplicationContext -> MetricsBeanFactory -> DefaultBeanFactory -> lookup。
 */
public final class MiniApplicationContext implements ApplicationContext {

    private enum State {
        NEW, RUNNING, CLOSED
    }

    private final Map<String, BeanDefinition> definitions = new LinkedHashMap<>();
    private final SingletonScope singletonScope = new SingletonScope();
    private final Scope prototypeScope = new PrototypeScope();
    private final Deque<String> creationPath = new ArrayDeque<>();
    private final List<String> initializedSingletons = new ArrayList<>();
    private final Map<String, Object> singletonTargets = new LinkedHashMap<>();

    private final Consumer<String> output;
    private final DefaultBeanFactory defaultBeanFactory;
    private final MetricsBeanFactory metrics;

    private State state = State.NEW;

    public MiniApplicationContext() {
        this(System.out::println);
    }

    /**
     * 可注入日志输出，方便演示及测试，不参与 Bean 依赖解析。
     */
    public MiniApplicationContext(Consumer<String> output) {
        this.output = Objects.requireNonNull(output);
        this.defaultBeanFactory = new DefaultBeanFactory(this);
        this.metrics = new MetricsBeanFactory(defaultBeanFactory);
    }

    @Override
    public synchronized void register(
            String name,
            Class<?> beanClass,
            ScopeType scope
    ) {
        requireState(State.NEW, "register beans");

        BeanDefinition definition = new BeanDefinition(name, beanClass, scope);

        if (definitions.containsKey(name)) {
            throw new IllegalArgumentException("Duplicate bean name: " + name);
        }

        definitions.put(name, definition);
    }

    @Override
    public synchronized void start() {
        requireState(State.NEW, "start context");
        state = State.RUNNING;
    }

    /**
     * 对外请求经 MetricsBeanFactory 统计。
     */
    @Override
    public synchronized Object getBean(String name) {
        return metrics.getBean(name);
    }

    /**
     * 供 DefaultBeanFactory 调用的原始按名称查找逻辑。
     * 包级可见，避免 DefaultBeanFactory 需要匿名委托或反射。
     */
    synchronized Object lookup(String name) {
        requireRunning();

        BeanDefinition definition = definitions.get(name);

        if (definition == null) {
            throw new BeanCreationException("No bean named '" + name + "'");
        }

        return getOrCreate(definition);
    }

    /**
     * 对外请求经 MetricsBeanFactory 统计。
     */
    @Override
    public synchronized <T> T getBean(Class<T> type) {
        return metrics.getBean(type);
    }

    /**
     * 供 DefaultBeanFactory 调用的原始按类型查找逻辑。
     */
    synchronized <T> T lookup(Class<T> type) {
        requireRunning();

        if (type == null) {
            throw new IllegalArgumentException("Bean type is required");
        }

        BeanDefinition definition = findDefinitionByType(type, "type lookup");

        return requireExposedType(
                getOrCreate(definition),
                type,
                definition.name()
        );
    }

    @Override
    public BeanAccessStats getBeanAccessStats() {
        return metrics.getBeanAccessStats();
    }

    @Override
    public synchronized void close() {
        if (state == State.CLOSED) {
            return;
        }

        RuntimeException firstFailure = null;

        for (int index = initializedSingletons.size() - 1; index >= 0; index--) {
            String name = initializedSingletons.get(index);

            singletonScope.remove(name);
            Object bean = singletonTargets.remove(name);

            if (bean == null) {
                continue;
            }

            try {
                invokeLifecycleMethods(bean, Destroy.class, "destroy");
            } catch (RuntimeException exception) {
                if (firstFailure == null) {
                    firstFailure = exception;
                }
            }
        }

        initializedSingletons.clear();
        state = State.CLOSED;

        if (firstFailure != null) {
            throw firstFailure;
        }
    }

    private Object getOrCreate(BeanDefinition definition) {
        Scope scope = definition.scope() == ScopeType.SINGLETON
                ? singletonScope
                : prototypeScope;

        return scope.get(
                definition.name(),
                () -> createBean(definition)
        );
    }

    private Object createBean(BeanDefinition definition) {
        if (creationPath.contains(definition.name())) {
            throw new BeanCreationException(
                    "Circular dependency: " + dependencyPath(definition.name())
            );
        }

        creationPath.addLast(definition.name());

        try {
            Constructor<?> constructor = onlyPublicConstructor(definition);
            Object[] arguments = resolveArguments(constructor);


            
            Object target = constructor.newInstance(arguments);
            invokeLifecycleMethods(target, Init.class, "init");

            Object exposed;

            try {
                exposed = ProxyFactory.wrapIfNeeded(target, output);
            } catch (RuntimeException failure) {
                try {
                    invokeLifecycleMethods(target, Destroy.class, "destroy");
                } catch (RuntimeException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }

                throw new BeanCreationException(
                        "Failed to proxy bean '" + definition.name() + "'",
                        failure
                );
            }

            if (definition.scope() == ScopeType.SINGLETON) {
                // target 用于 Destroy；exposed 由 SingletonScope 缓存并对外返回。
                singletonTargets.put(definition.name(), target);
                initializedSingletons.add(definition.name());
            }

            return exposed;
        } catch (BeanCreationException exception) {
            throw exception;
        } catch (InstantiationException
                 | IllegalAccessException
                 | InvocationTargetException exception) {

            Throwable cause = exception instanceof InvocationTargetException invocation
                    ? invocation.getTargetException()
                    : exception;

            throw new BeanCreationException(
                    "Failed to create bean '" + definition.name() + "'",
                    cause
            );
        } finally {
            creationPath.removeLast();
        }
    }

    private Constructor<?> onlyPublicConstructor(BeanDefinition definition) {
        Constructor<?>[] constructors = definition.beanClass().getConstructors();

        if (constructors.length != 1) {
            throw new BeanCreationException(
                    "Bean '" + definition.name()
                            + "' must declare exactly one public constructor"
            );
        }

        return constructors[0];
    }

    private Object[] resolveArguments(Constructor<?> constructor) {
        Parameter[] parameters = constructor.getParameters();
        Object[] arguments = new Object[parameters.length];

        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            Qualifier qualifier = parameter.getAnnotation(Qualifier.class);

            BeanDefinition dependency = qualifier == null
                    ? findDefinitionByType(
                    parameter.getType(),
                    "constructor dependency"
            )
                    : findDefinitionByNameAndType(
                    qualifier.value(),
                    parameter.getType()
            );

            arguments[index] = requireExposedType(
                    getOrCreate(dependency),
                    parameter.getType(),
                    dependency.name()
            );
        }

        return arguments;
    }

    private <T> T requireExposedType(
            Object bean,
            Class<T> expectedType,
            String name
    ) {
        if (!expectedType.isInstance(bean)) {
            throw new BeanCreationException(
                    "Bean '" + name
                            + "' is a JDK proxy; get or inject it through an interface, not "
                            + expectedType.getName()
            );
        }

        return expectedType.cast(bean);
    }

    private BeanDefinition findDefinitionByNameAndType(
            String name,
            Class<?> expectedType
    ) {
        BeanDefinition definition = definitions.get(name);

        if (definition == null) {
            throw new BeanCreationException(
                    "No bean named '" + name + "' for " + expectedType.getName()
            );
        }

        if (!expectedType.isAssignableFrom(definition.beanClass())) {
            throw new BeanCreationException(
                    "Bean '" + name + "' is " + definition.beanClass().getName()
                            + ", not " + expectedType.getName()
            );
        }

        return definition;
    }

    private BeanDefinition findDefinitionByType(
            Class<?> type,
            String purpose
    ) {
        List<BeanDefinition> candidates = definitions.values()
                .stream()
                .filter(definition -> type.isAssignableFrom(definition.beanClass()))
                .toList();

        if (candidates.isEmpty()) {
            throw new BeanCreationException(
                    "No bean of type " + type.getName() + " for " + purpose
            );
        }

        if (candidates.size() > 1) {
            String names = candidates.stream()
                    .map(BeanDefinition::name)
                    .reduce((first, second) -> first + ", " + second)
                    .orElse("");

            throw new BeanCreationException(
                    "Ambiguous beans of type " + type.getName() + ": " + names
            );
        }

        return candidates.getFirst();
    }

    private void invokeLifecycleMethods(
            Object bean,
            Class<? extends java.lang.annotation.Annotation> annotation,
            String phase
    ) {
        for (Method method : bean.getClass().getDeclaredMethods()) {
            if (!method.isAnnotationPresent(annotation)) {
                continue;
            }

            if (!Modifier.isPublic(method.getModifiers())
                    || method.getParameterCount() != 0
                    || method.getReturnType() != Void.TYPE) {

                throw new BeanCreationException(
                        "@" + annotation.getSimpleName()
                                + " method " + method.getName()
                                + " must be public, no-argument, and void"
                );
            }

            try {
                method.invoke(bean);
            } catch (IllegalAccessException | InvocationTargetException exception) {
                Throwable cause = exception instanceof InvocationTargetException invocation
                        ? invocation.getTargetException()
                        : exception;

                throw new BeanCreationException(
                        "Failed to " + phase + " bean "
                                + bean.getClass().getName(),
                        cause
                );
            }
        }
    }

    private String dependencyPath(String repeatedBean) {
        List<String> path = new ArrayList<>(creationPath);
        path.add(repeatedBean);
        return String.join(" -> ", path);
    }

    private void requireRunning() {
        requireState(State.RUNNING, "get beans");
    }

    private void requireState(State expected, String operation) {
        if (state != expected) {
            throw new IllegalStateException(
                    "Cannot " + operation + " while context is " + state
            );
        }
    }
}