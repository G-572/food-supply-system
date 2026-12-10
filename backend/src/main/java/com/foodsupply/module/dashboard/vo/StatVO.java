package com.foodsupply.module.dashboard.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 首页的一张统计卡。值和单位都由后端拼好，前端只负责摆放 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StatVO {

    private String key;

    private String label;

    private String value;

    /** 卡片底部的小字，比如"本周累计""12 月 1 日至今" */
    private String hint;
}
