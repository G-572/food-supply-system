package com.foodsupply.module.settlement.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 按商品分类汇总的金额，给月结页的环形图用 */
@Data
public class CategorySettlementVO {

    private String category;

    private BigDecimal totalAmount;

    private Integer orderCount;
}
