package edu.course.minispring.aop;

import java.util.Objects;
import java.util.function.Consumer;

public final class TimingInterceptor implements MethodInterceptor {
    private final Consumer<String> output;

    public TimingInterceptor(Consumer<String> output) {
        this.output = Objects.requireNonNull(output);
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        output.accept("[TIME] start " + invocation.method().getName());
        long start = System.nanoTime();
        try {
            return invocation.proceed();
        } finally {
            output.accept("[TIME] " + invocation.method().getName() + " elapsedNs="
                    + (System.nanoTime() - start));
        }
    }
}
