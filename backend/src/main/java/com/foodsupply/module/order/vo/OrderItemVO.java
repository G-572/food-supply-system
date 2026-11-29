package com.foodsupply.module.order.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 子单明细展示。这里读的是发送时的快照，跟商品表无关——
 * 供货商后来改价、改名都不会影响已经发出去的单。
 */
@Data
public class OrderItemVO {

    private Long id;

    private Long productId;

    private String productName;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal subtotal;
}
