package com.foodsupply.module.settlement.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 一个月结的结果。总额和单数由按供货商的明细累加得出，
 * 没有再单独查一次，避免两条 SQL 口径跑偏。
 */
@Data
public class SettlementVO {

    /** 统计月份，yyyy-MM；按日查询时为空 */
    private String month;

    /** 统计日期，yyyy-MM-dd；按月查询时为空 */
    private String date;

    private Integer orderCount;

    private BigDecimal totalAmount;

    private List<SupplierSettlementVO> bySupplier;

    private List<ProductSettlementVO> byProduct;

    /** 当月每天的已收货汇总，前端画折线 */
    private List<DailyPointVO> daily;

    /** 当月按商品分类的金额构成，前端画环形图 */
    private List<CategorySettlementVO> byCategory;
}
