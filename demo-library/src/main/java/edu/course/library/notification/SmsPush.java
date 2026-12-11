package edu.course.library.notification;

import java.util.Objects;

/** 第三方模拟短信网关的一次调用记录。 */
public record SmsPush(String phone, String text) {

    public SmsPush {
        Objects.requireNonNull(phone, "手机号不能为空");
        Objects.requireNonNull(text, "短信内容不能为空");
    }
}
