package edu.course.minispring.aop;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/** 每次方法调用独享一个责任链游标，不在调用之间共享状态。 */
public final class MethodInvocation {
    private final Object target;//	这次调用哪个原始对象
    private final Method method;//调用这个对象的哪个方法
    private final Object[] arguments;//方法参数
    private final List<MethodInterceptor> interceptors;//需要经过哪些拦截器
    private int index;//下一步应该进入哪个拦截器
    private boolean invoked;//目标方法是否已经执行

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
            return method.invoke(target, arguments);//反射调用：方法信息已经保存在 method 中，运行时让它在 target 对象上执行，使用arguments 作为参数。
        } catch (InvocationTargetException exception) {
            throw exception.getCause();
        }
    }
}
