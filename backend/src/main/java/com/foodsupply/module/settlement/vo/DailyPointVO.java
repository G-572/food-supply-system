package com.foodsupply.module.settlement.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 某一天的已收货汇总，给月结页的折线图用 */
@Data
public class DailyPointVO {

    /** yyyy-MM-dd */
    private String day;

    private Integer orderCount;

    private BigDecimal amount;
}
