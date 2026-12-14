package com.foodsupply.module.order.enums;

import java.util.Map;
import java.util.Set;

/**
 * 子单状态，以及允许的流转。
 *
 * <p>白名单单独收在这里，而不是在每个动作方法里各写一遍 if：
 * 加一个状态只改这一处，加错流转也能一眼看出来。
 *
 * <pre>
 * PENDING_CONFIRM --confirm--> CONFIRMED --deliver--> DELIVERED --receive--> RECEIVED
 *        |                          |                        |
 *        +--reject--> REJECTED       |                        +--not-delivered--> NOT_DELIVERED
 *        +--cancel--> CANCELLED      +--cancel--> CANCELLED
 *
 * 两个"回退"分支，都是为了让单子不用重新建：
 * REJECTED      --cancel--> CANCELLED         采购方作废（想接着买用"重新编辑"，明细回草稿）
 * NOT_DELIVERED --deliver--> DELIVERED        供货商补交
 * </pre>
 */
public enum OrderStatus {

    PENDING_CONFIRM("待确认"),
    CONFIRMED("已接单"),
    DELIVERED("已送达"),
    RECEIVED("已收货"),
    REJECTED("已驳回"),
    NOT_DELIVERED("未送达"),
    CANCELLED("已取消");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 当前状态能去哪些状态。终态给空集合，不是 null，省得调用处判空 */
    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            PENDING_CONFIRM, Set.of(CONFIRMED, REJECTED, CANCELLED),
            CONFIRMED, Set.of(DELIVERED, CANCELLED),
            DELIVERED, Set.of(RECEIVED, NOT_DELIVERED),
            // 未送达不是终态：供货商补货后可以重新送达，不用另建计划
            NOT_DELIVERED, Set.of(DELIVERED),
            RECEIVED, Set.of(),
            // 驳回后采购方可以作废；想接着买走"重新编辑"，明细会回到草稿计划
            REJECTED, Set.of(CANCELLED),
            CANCELLED, Set.of());

    public boolean canMoveTo(OrderStatus target) {
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }

    /** 库里存的是字符串，转不出来的说明数据被改坏过，按 409 处理 */
    public static OrderStatus of(String code) {
        for (OrderStatus status : values()) {
            if (status.name().equals(code)) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的订单状态: " + code);
    }
}
