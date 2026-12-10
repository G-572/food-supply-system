package com.foodsupply.module.dashboard.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 首页待办列表的一行 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TodoVO {

    /** 单号，列表左侧展示 */
    private String no;

    /** 供货商名称，账号类待办填"账号注册"占位 */
    private String supplierName;

    /** 副标题，订单类待办放金额 */
    private String title;

    /** 金额或时间这类次要信息 */
    private String meta;

    private String status;

    private String statusText;

    /** 这一条点了跳哪里，比如待审核账号跳 /users，订单跳 /orders */
    private String link;
}
