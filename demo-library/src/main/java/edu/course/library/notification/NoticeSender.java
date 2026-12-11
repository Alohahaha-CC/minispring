package edu.course.library.notification;

/**
 * 图书借阅的通知渠道接口（图书业务自有版本，与场地业务那份互不依赖）。
 *
 * <p>借阅主流程只认识这个接口：邮件实现和短信适配器都实现它，因此换渠道不需要改
 * {@code BorrowWorkflow} 或 {@code NoticeListener}。</p>
 */
public interface NoticeSender {

    /** @param recipient 接收者（本项目用读者标识充当收件人/手机号，Reader 没有手机号字段） */
    void send(String recipient, String message);
}
