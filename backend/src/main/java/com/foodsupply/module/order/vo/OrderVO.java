package com.foodsupply.module.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class OrderVO {

    private Long id;

    private String orderNo;

    private Long planId;

    /** 由 planId 带出来，列表上显示"哪个计划拆的" */
    private String planNo;

    private Long supplierId;

    private String supplierName;

    /** PENDING_CONFIRM / CONFIRMED / DELIVERED / RECEIVED / REJECTED / NOT_DELIVERED / CANCELLED */
    private String status;

    private BigDecimal totalAmount;

    private String notDeliveredReason;

    private LocalDateTime confirmedAt;

    private LocalDateTime deliveredAt;

    /** 月结按这个时间归月 */
    private LocalDateTime receivedAt;

    private LocalDateTime createdAt;

    /** 列表页不带明细，详情才填 */
    private List<OrderItemVO> items;
}
