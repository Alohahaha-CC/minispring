package edu.course.library.event;

/**
 * 事件监听器（观察者）。通知、审计等具体观察者实现本接口，
 * 由业务装配阶段注册到 {@link EventPublisher}；发布方不认识任何具体监听器。
 */
@FunctionalInterface
public interface LibraryEventListener {

    void onEvent(LibraryEvent event);
}
