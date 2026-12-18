package edu.course.minispring.aop;

import edu.course.minispring.annotation.Monitored;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** JDK 接口代理；独立调用和容器自动包装共用同一执行逻辑。 */
public final class ProxyFactory {
    private ProxyFactory() { }

    public static <T> T create(Class<T> serviceInterface, T target, Consumer<String> output) {
        Objects.requireNonNull(serviceInterface);
        Objects.requireNonNull(target);
        Objects.requireNonNull(output);
        if (!serviceInterface.isInterface() || !serviceInterface.isInstance(target)) {
            throw new IllegalArgumentException("Target must implement the supplied interface");
        }
        return serviceInterface.cast(createProxy(target, new Class<?>[]{serviceInterface}, output));
    }

    public static Object wrapIfNeeded(Object target, Consumer<String> output) {
        Objects.requireNonNull(target);
        Objects.requireNonNull(output);

        //先判断有没有要增强的方法
        //target:原始业务对象
        List<Method> monitored = Arrays.stream(target.getClass().getMethods())
                .filter(method -> method.isAnnotationPresent(Monitored.class)).toList();//筛选方法，只留下带有@Monitored的方法
        if (monitored.isEmpty()) {
            return target;
        }
        Set<Class<?>> interfaces = new LinkedHashSet<>();
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            for (Class<?> contract : type.getInterfaces()) {
                collectInterfaces(contract, interfaces);
            }
        }
        for (Method method : monitored) {
            boolean exposed = interfaces.stream().anyMatch(contract -> {
                try {
                    contract.getMethod(method.getName(), method.getParameterTypes());
                    return !java.lang.reflect.Modifier.isStatic(method.getModifiers());
                } catch (NoSuchMethodException ignored) {
                    return false;
                }
            });
            if (!exposed) {
                throw new IllegalArgumentException("@Monitored method must be exposed by an interface: " + method);
            }
        }
        return createProxy(target, interfaces.toArray(Class<?>[]::new), output);
    }

    private static void collectInterfaces(Class<?> contract, Set<Class<?>> interfaces) {
        if (interfaces.add(contract)) {
            for (Class<?> parent : contract.getInterfaces()) {
                collectInterfaces(parent, interfaces);
            }
        }
    }

    private static Object createProxy(Object target, Class<?>[] interfaces, Consumer<String> output) {

        //建立拦截器列表：第0个：日志拦截器，第1个：计时拦截器
        List<MethodInterceptor> chain = List.of(
                new LoggingInterceptor(output), new TimingInterceptor(output));

                //创建JDK代理
        return Proxy.newProxyInstance(target.getClass().getClassLoader(),
                interfaces, (instance, method, args) -> {
                    // Object 方法使用代理自身的身份，保证 equals/hashCode 的一致性。
                    //当有人调用代理时，Java 会把这次调用的信息交给这段代码。instance：当前代理对象，method:调用的是哪个接口方法。args:调用时传进来的参数
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> instance == args[0];
                            case "hashCode" -> System.identityHashCode(instance);
                            case "toString" -> "MiniSpringProxy[" + target.getClass().getName() + "]";
                            default -> throw new IllegalStateException(method.getName());
                        };
                    }
                    Method implementation = target.getClass().getMethod(method.getName(), method.getParameterTypes());
                    List<MethodInterceptor> selected = implementation.isAnnotationPresent(Monitored.class)
                            ? chain : List.of();
                    return new MethodInvocation(target, implementation, args, selected).proceed();
                });
    }
}
