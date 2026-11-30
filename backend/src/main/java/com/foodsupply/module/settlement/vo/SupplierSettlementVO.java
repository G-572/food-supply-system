package com.foodsupply.module.settlement.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 月结里按供货商汇总的一行 */
@Data
public class SupplierSettlementVO {

    private Long supplierId;

    private String supplierName;

    /** 该供货商当月已收货的单数 */
    private Integer orderCount;

    /** 该供货商当月已收货的金额合计 */
    private BigDecimal totalAmount;
}
