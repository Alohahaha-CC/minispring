package edu.course.library.notification;

import java.util.Objects;

/** 一次模拟邮件通知的发送记录。 */
public record NoticeDelivery(String recipient, String message) {

    public NoticeDelivery {
        Objects.requireNonNull(recipient, "接收者不能为空");
        Objects.requireNonNull(message, "通知内容不能为空");
    }
}
