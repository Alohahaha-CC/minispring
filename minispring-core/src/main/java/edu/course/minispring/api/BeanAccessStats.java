package edu.course.minispring.api;

/** 只读快照，仅统计外部获取请求。 */
public record BeanAccessStats(long totalRequests, long successfulRequests, long failedRequests) {
}
