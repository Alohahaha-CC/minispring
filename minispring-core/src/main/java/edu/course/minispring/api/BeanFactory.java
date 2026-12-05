package edu.course.minispring.api;

/** 对外获取接口；默认工厂和统计装饰器均实现本接口。 */
public interface BeanFactory {
    Object getBean(String name);

    <T> T getBean(Class<T> type);
}
