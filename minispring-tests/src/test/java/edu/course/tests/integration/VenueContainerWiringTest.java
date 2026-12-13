package edu.course.tests.integration;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.venue.notification.CampusNoticeSender;
import edu.course.venue.notification.EmailNoticeSender;
import edu.course.venue.service.VenueOperations;
import edu.course.venue.service.VenueService;
import edu.course.venue.store.InMemoryVenueStore;
import edu.course.venue.store.VenueStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.ArrayList;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T14 / V02（容器装配部分）：场地登记由 MiniSpring 创建、注入并通过接口获取。
 *
 * <p>覆盖三项真实装配约束，任一条不满足都会在启动或首次取 Bean 时暴露：</p>
 * <ol>
 *   <li>{@code VenueService} 只有一个 public 构造器，参数按类型注入；</li>
 *   <li>同时注册邮件与校内公告两个 {@code NoticeSender} 时，{@code @Qualifier("emailNotice")} 必须精确选中邮件渠道，
 *       不能报歧义、也不能随机挑一个；</li>
 *   <li>singleton 两次获取必须是同一实例，且取出的仓储就是业务使用的那个。</li>
 * </ol>
 *
 * <p>同时断言代理身份和 reserve 的日志/计时顺序，覆盖 V02 的监控增强。</p>
 */
@DisplayName("T14：场地登记在容器中的装配与执行")
class VenueContainerWiringTest {
    private final List<String> logs = new ArrayList<>();

    private static final String ACTIVITY = "A-801";
    private static final String ROOM = "教学楼201";
    private static final String LEADER = "小林";
    private static final String EXPECTED_RECEIPT = "场地已登记:A-801:教学楼201";

    @Test
    @DisplayName("容器装配出可用的场地服务：回执、记录、通知内容与总数全部正确")
    void containerAssemblesVenueService() {
        try (MiniApplicationContext context = startContext()) {
            VenueOperations operations = context.getBean(VenueOperations.class);

            String receipt = operations.reserve(ACTIVITY, ROOM, LEADER);

            assertTrue(Proxy.isProxyClass(operations.getClass()));
            assertEquals(5, logs.size());
            assertEquals("[LOG] start reserve", logs.get(0));
            assertEquals("[TIME] start reserve", logs.get(1));
            assertTrue(logs.get(2).startsWith("[TIME] reserve elapsedNs="));
            assertEquals("[LOG] success reserve", logs.get(3));
            assertEquals("[LOG] end reserve", logs.get(4));

            assertEquals(EXPECTED_RECEIPT, receipt);

            VenueStore store = context.getBean(VenueStore.class);
            assertEquals(List.of("A-801:教学楼201"), store.records(),
                    "记录内容应为活动编号:场地名称");
            assertEquals(1, operations.getRegisteredCount());

            EmailNoticeSender email = context.getBean(EmailNoticeSender.class);
            assertEquals(1, email.count());
            assertEquals(LEADER, email.last().recipient());
            assertEquals(receipt, email.last().message(),
                    "发给负责人的内容必须与回执完全一致");
        }
    }

    @Test
    @DisplayName("Qualifier 在有两个通知渠道时精确选中邮件渠道")
    void qualifierSelectsEmailAmongTwoSenders() {
        try (MiniApplicationContext context = startContext()) {
            VenueOperations operations = context.getBean(VenueOperations.class);
            operations.reserve(ACTIVITY, ROOM, LEADER);

            assertEquals(1, context.getBean(EmailNoticeSender.class).count());
            assertEquals(0, context.getBean(CampusNoticeSender.class).count(),
                    "校内公告渠道不应被注入");
        }
    }

    @Test
    @DisplayName("singleton：接口按类型取与按名称取拿到的是同一个实例")
    void venueServiceIsSingletonAcrossLookups() {
        try (MiniApplicationContext context = startContext()) {
            VenueOperations byType = context.getBean(VenueOperations.class);
            Object byName = context.getBean("venueService");

            assertSame(byType, byName);

            byType.reserve(ACTIVITY, ROOM, LEADER);
            byType.reserve("A-802", "体育馆", "小周");

            assertSame(byType, context.getBean(VenueOperations.class));
            assertEquals(2, byType.getRegisteredCount(),
                    "两次登记应落在同一个仓储中");
            assertEquals(2, context.getBean(VenueStore.class).records().size());
        }
    }

    @Test
    @DisplayName("业务取出的仓储与容器中的仓储是同一实例，注入确实生效")
    void injectedStoreIsTheContainerStore() {
        try (MiniApplicationContext context = startContext()) {
            VenueOperations operations = context.getBean(VenueOperations.class);
            VenueStore store = context.getBean(VenueStore.class);

            operations.reserve(ACTIVITY, ROOM, LEADER);

            assertEquals(List.of("A-801:教学楼201"), store.records(),
                    "若注入了另一个仓储实例，这里会是空列表");
        }
    }

    /** 启动容器：三个业务 Bean 加业务实现，全部单例。 */
    private MiniApplicationContext startContext() {
        MiniApplicationContext context = new MiniApplicationContext(logs::add);
        context.register("venueStore", InMemoryVenueStore.class, ScopeType.SINGLETON);
        context.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
        context.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
        context.register("venueService", VenueService.class, ScopeType.SINGLETON);
        context.start();
        return context;
    }
}
