package edu.course.library.event;

/** 事件发布端（观察者模式中的主题接口）。 */
public interface EventPublisher {

    void subscribe(LibraryEventListener listener);

    /** @return 是否真的移除了该监听器。 */
    boolean unsubscribe(LibraryEventListener listener);

    void publish(LibraryEvent event);

    int listenerCount();
}
