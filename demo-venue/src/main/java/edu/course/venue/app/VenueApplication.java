package edu.course.venue.app;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.venue.notification.CampusNoticeSender;
import edu.course.venue.notification.EmailNoticeSender;
import edu.course.venue.service.VenueOperations;
import edu.course.venue.service.VenueService;
import edu.course.venue.store.InMemoryVenueStore;
import edu.course.venue.store.VenueStore;

/**
 * 场地登记的可运行演示（V01）。
 *
 * <p>它只做装配：把类交给容器注册，然后按接口取 Bean 调用业务。
 * 对象创建、构造器注入、{@code @Qualifier} 选渠道、singleton 复用都由容器完成。</p>
 *
 * <p>运行命令见 README；本类不依赖任何测试代码。</p>
 */
public final class VenueApplication {

    private VenueApplication() {
    }

    public static void main(String[] args) {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            // 注册只保存定义，此时并不会创建对象
            context.register("venueStore", InMemoryVenueStore.class, ScopeType.SINGLETON);
            context.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
            context.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
            context.register("venueService", VenueService.class, ScopeType.SINGLETON);

            context.start();

            VenueOperations operations = context.getBean(VenueOperations.class);
            String receipt = operations.reserve("A-801", "教学楼201", "小林");

            System.out.println("回执：" + receipt);
            System.out.println("登记总数：" + operations.getRegisteredCount());

            VenueStore store = context.getBean(VenueStore.class);
            System.out.println("内存记录：" + store.records());

            EmailNoticeSender email = context.getBean(EmailNoticeSender.class);
            System.out.println("邮件通知次数：" + email.count()
                    + "，收件人：" + email.last().recipient()
                    + "，内容：" + email.last().message());
            System.out.println("校内公告次数：" + context.getBean(CampusNoticeSender.class).count()
                    + "（应为 0，说明 Qualifier 选中了邮件渠道）");
        }
    }
}
