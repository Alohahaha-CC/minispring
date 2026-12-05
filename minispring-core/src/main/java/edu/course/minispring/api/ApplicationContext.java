package edu.course.minispring.api;

/** 公共契约。MiniApplicationContext 实现类由成员 A、B 后续协作完成。 */
public interface ApplicationContext extends BeanFactory, AutoCloseable {
    void register(String name, Class<?> beanClass, ScopeType scope);

    void start();

    BeanAccessStats getBeanAccessStats();

    @Override
    void close();
}
