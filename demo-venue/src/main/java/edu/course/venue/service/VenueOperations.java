package edu.course.venue.service;

/**
 * 场地登记对外接口。
 *
 * <p>单独抽出接口有两个原因：任务书要求业务通过接口调用被 {@code @Monitored} 增强的方法，
 * JDK 动态代理只能代理接口；同时装配入口按接口类型获取 Bean，调用方不需要知道实现类。</p>
 */
public interface VenueOperations {

    /**
     * 登记一次场地使用。
     *
     * @return 形如 {@code 场地已登记:A-801:教学楼201} 的回执
     */
    String reserve(String activityId, String room, String leader);

    /** 当前已保存的登记记录数量。 */
    int getRegisteredCount();
}
