package edu.course.minispring.aop;

import edu.course.minispring.annotation.Monitored;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** 独立代理入口；容器自动装配留待 A/B 联调接入。 */
public final class ProxyFactory {
    private ProxyFactory() { }

    public static <T> T create(Class<T> serviceInterface, T target, Consumer<String> output) {
        Objects.requireNonNull(serviceInterface);
        Objects.requireNonNull(target);
        Objects.requireNonNull(output);
        if (!serviceInterface.isInterface() || !serviceInterface.isInstance(target)) {
            throw new IllegalArgumentException("Target must implement the supplied interface");
        }
        List<MethodInterceptor> chain = List.of(
                new LoggingInterceptor(output), new TimingInterceptor(output));
        Object proxy = Proxy.newProxyInstance(serviceInterface.getClassLoader(),
                new Class<?>[]{serviceInterface}, (instance, method, args) -> {
                    // Object 方法使用代理自身的身份，保证 equals/hashCode 的一致性。
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> instance == args[0];
                            case "hashCode" -> System.identityHashCode(instance);
                            case "toString" -> "MiniSpringProxy[" + serviceInterface.getName() + "]";
                            default -> throw new IllegalStateException(method.getName());
                        };
                    }
                    Method implementation = target.getClass().getMethod(method.getName(), method.getParameterTypes());
                    List<MethodInterceptor> selected = implementation.isAnnotationPresent(Monitored.class)
                            ? chain : List.of();
                    return new MethodInvocation(target, implementation, args, selected).proceed();
                });
        return serviceInterface.cast(proxy);
    }
}
