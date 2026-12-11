package edu.course.minispring.beans;

import edu.course.minispring.api.ScopeType;

/**
 * Bean 的注册定义。
 * register 只保存这些元数据，不在注册阶段创建对象。
 */
public record BeanDefinition(String name, Class<?> beanClass, ScopeType scope) {

    public BeanDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Bean name must not be blank");
        }
        if (beanClass == null || scope == null) {
            throw new IllegalArgumentException("Bean class and scope are required");
        }
    }
}