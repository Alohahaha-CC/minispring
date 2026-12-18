package edu.course.minispring.aop;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/** 每次方法调用独享一个责任链游标，不在调用之间共享状态。 */
public final class MethodInvocation {
    private final Object target;
    private final Method method;
    private final Object[] arguments;
    private final List<MethodInterceptor> interceptors;
    private int index;
    private boolean invoked;

    MethodInvocation(Object target, Method method, Object[] arguments,
                     List<MethodInterceptor> interceptors) {
        this.target = target;
        this.method = method;
        this.arguments = arguments;
        this.interceptors = interceptors;
    }

    public Method method() {
        return method;
    }

    public Object proceed() throws Throwable {
        if (index < interceptors.size()) {
            return interceptors.get(index++).invoke(this);
        }
        if (invoked) {
            throw new IllegalStateException("Target method already invoked");
        }
        invoked = true;
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException exception) {
            throw exception.getCause();
        }
    }
}
