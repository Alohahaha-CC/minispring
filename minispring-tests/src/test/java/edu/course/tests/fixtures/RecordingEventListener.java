package edu.course.tests.fixtures;

import edu.course.library.event.LibraryEvent;
import edu.course.library.event.LibraryEventListener;
import edu.course.library.event.LibraryEventType;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** 测试用观察者：记录收到的事件，替代 D 负责的真实通知/审计监听器。 */
public final class RecordingEventListener implements LibraryEventListener {

    private final List<LibraryEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public void onEvent(LibraryEvent event) {
        events.add(event);
    }

    public List<LibraryEvent> events() {
        return List.copyOf(events);
    }

    public int count() {
        return events.size();
    }

    public int countOf(LibraryEventType type) {
        return (int) events.stream().filter(event -> event.type() == type).count();
    }

    public LibraryEvent last() {
        if (events.isEmpty()) {
            throw new IllegalStateException("没有收到任何事件");
        }
        return events.get(events.size() - 1);
    }
}
