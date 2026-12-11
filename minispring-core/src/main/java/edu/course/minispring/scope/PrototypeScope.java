package edu.course.minispring.scope;

import java.util.function.Supplier;

/**
 * 原型作用域：每次获取都创建一个新对象。
 */
public final class PrototypeScope implements Scope {

    @Override
    public Object get(String beanName, Supplier<Object> creator) {
        return creator.get();
    }
}