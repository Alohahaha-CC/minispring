package edu.course.venue.store;

import java.util.List;

/**
 * 场地登记记录存储器。
 *
 * <p>业务只依赖这个接口，因此换成别的内存实现或以后换持久化实现都不需要改 {@code VenueService}。
 * 记录格式由业务层决定（{@code 活动编号:场地名称}），存储器只负责按顺序保存。</p>
 */
public interface VenueStore {

    /** 保存一条已格式化的登记记录。 */
    void save(String record);

    /** 当前记录数量。 */
    int count();

    /** 只读快照，按登记先后顺序返回。 */
    List<String> records();
}
