package com.foodsupply.module.settlement.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 月结里按商品汇总的一行。
 * 商品名称和单位取子单明细里的快照，不查商品表——历史月份显示的是当时成交的样子。
 */
@Data
public class ProductSettlementVO {

    private Long productId;

    private String productName;

    private String unit;

    /** 当月总数量 */
    private BigDecimal totalQuantity;

    /** 当月总金额 */
    private BigDecimal totalAmount;

    /** 涉及的单数 */
    private Integer orderCount;
}
