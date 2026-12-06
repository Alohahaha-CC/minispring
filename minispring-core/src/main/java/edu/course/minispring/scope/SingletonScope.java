package edu.course.minispring.scope;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 单例作用域：成功创建后缓存同一个对象。
 */
public final class SingletonScope implements Scope {

    private final Map<String, Object> instances = new LinkedHashMap<>();

    @Override
    public synchronized Object get(String beanName, Supplier<Object> creator) {
        Object instance = instances.get(beanName);
        if (instance != null) {
            return instance;
        }

        Object created = creator.get();
        instances.put(beanName, created);
        return created;
    }

    public synchronized Object remove(String beanName) {
        return instances.remove(beanName);
    }
}