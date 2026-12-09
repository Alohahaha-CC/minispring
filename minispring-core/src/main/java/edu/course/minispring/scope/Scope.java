package edu.course.minispring.scope;

import java.util.function.Supplier;

/**
 * 作用域策略：决定创建结果是否需要复用。
 */
public interface Scope {

    Object get(String beanName, Supplier<Object> creator);
}