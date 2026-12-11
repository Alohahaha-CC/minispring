package edu.course.venue.notification;

/**
 * 场地登记的通知渠道接口。
 *
 * <p>场地业务与图书业务各自定义一份同名接口，避免两个业务模块互相依赖，
 * 也不把业务接口塞进 minispring-core。</p>
 */
public interface NoticeSender {

    /** 把回执内容发送给负责人；本项目只做模拟，不接真实邮件或短信网关。 */
    void send(String recipient, String message);
}
