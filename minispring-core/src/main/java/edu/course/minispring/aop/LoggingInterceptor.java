package edu.course.minispring.aop;

import java.util.Objects;
import java.util.function.Consumer;

public final class LoggingInterceptor implements MethodInterceptor {
    private final Consumer<String> output;

    public LoggingInterceptor(Consumer<String> output) {
        this.output = Objects.requireNonNull(output);
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        String name = invocation.method().getName();
        output.accept("[LOG] start " + name);
        try {
            Object result = invocation.proceed();
            output.accept("[LOG] success " + name);
            return result;
        } catch (Throwable failure) {
            output.accept("[LOG] failed " + name + ": " + failure.getClass().getSimpleName());
            throw failure;
        } finally {
            output.accept("[LOG] end " + name);
        }
    }
}
