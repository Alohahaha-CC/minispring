package edu.course.library.notification;

/**
 * 通知发送失败。
 *
 * <p>短信网关返回 {@code false} 时由适配器翻译成本异常，让调用方看到的是"通知失败"
 * 这一业务语义，而不是一个布尔返回值。继承 {@link RuntimeException} 是为了不强迫
 * 上层为通知补一堆受检异常声明。</p>
 */
public class NotificationFailedException extends RuntimeException {

    public NotificationFailedException(String message) {
        super(message);
    }

    public NotificationFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
