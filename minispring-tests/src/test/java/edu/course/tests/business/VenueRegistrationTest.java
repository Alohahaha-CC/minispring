package edu.course.tests.business;

import edu.course.venue.notification.CampusNoticeSender;
import edu.course.venue.notification.EmailNoticeSender;
import edu.course.venue.notification.NoticeDelivery;
import edu.course.venue.service.VenueService;
import edu.course.venue.store.InMemoryVenueStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V01 / 场地登记业务单元测试：手动装配对象，不依赖容器，因此可以在 A、B 完成之前独立运行。
 *
 * <p>覆盖任务书 6.1 的回执格式、记录内容、通知接收者与内容、登记总数。
 * 容器装配与 {@code @Monitored} 增强属于 T14，等 A 的容器与 B 的代理合并后再补集成测试。</p>
 */
@DisplayName("V01 场地登记：回执、记录、邮件通知与总数")
class VenueRegistrationTest {

    private static final String ACTIVITY = "A-801";
    private static final String ROOM = "教学楼201";
    private static final String LEADER = "小林";
    private static final String EXPECTED_RECEIPT = "场地已登记:A-801:教学楼201";

    private InMemoryVenueStore store;
    private EmailNoticeSender email;
    private CampusNoticeSender campus;
    private VenueService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryVenueStore();
        email = new EmailNoticeSender();
        campus = new CampusNoticeSender();
        service = new VenueService(store, email);
    }

    @Test
    @DisplayName("登记成功：回执格式正确、记录已保存、邮件通知内容与回执完全一致")
    void reserveProducesReceiptRecordAndNotice() {
        String receipt = service.reserve(ACTIVITY, ROOM, LEADER);

        assertEquals(EXPECTED_RECEIPT, receipt);
        assertEquals(List.of("A-801:教学楼201"), store.records());
        assertEquals(1, email.count());
        NoticeDelivery delivery = email.last();
        assertEquals(LEADER, delivery.recipient());
        assertEquals(receipt, delivery.message());
        assertEquals(1, service.getRegisteredCount());
    }

    @Test
    @DisplayName("构造器上的 @Qualifier(\"emailNotice\") 选中邮件渠道，校内公告一次都没发")
    void noticeGoesToQualifiedChannelOnly() {
        service.reserve(ACTIVITY, ROOM, LEADER);

        assertEquals(1, email.count());
        assertEquals(0, campus.count());
        assertTrue(service.noticeSender() == email, "VenueService 应注入邮件渠道");
    }

    @Test
    @DisplayName("两次登记：总数累加，记录按先后顺序保存，每次都发一条通知")
    void secondReservationAccumulates() {
        service.reserve("A-801", "教学楼201", "小林");
        service.reserve("A-802", "体育馆", "小周");

        assertEquals(2, service.getRegisteredCount());
        assertEquals(List.of("A-801:教学楼201", "A-802:体育馆"), store.records());
        assertEquals(2, email.count());
        assertEquals("场地已登记:A-802:体育馆", email.last().message());
        assertEquals("小周", email.last().recipient());
    }

    @Test
    @DisplayName("参数为空时在写记录之前失败：记录数与通知次数都不变")
    void blankInputFailsBeforeSaving() {
        assertThrows(IllegalArgumentException.class, () -> service.reserve(" ", ROOM, LEADER));
        assertThrows(IllegalArgumentException.class, () -> service.reserve(ACTIVITY, null, LEADER));
        assertThrows(IllegalArgumentException.class, () -> service.reserve(ACTIVITY, ROOM, ""));

        assertEquals(0, service.getRegisteredCount());
        assertEquals(0, email.count());
    }
}
