package com.foodsupply.module.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 标记未送达。原因必填——这条记录之后要拿去跟供货商对账，
 * 没原因的话说不清是谁的问题。
 */
@Data
public class NotDeliveredRequest {

    @NotBlank(message = "请填写未送达原因")
    @Size(max = 255, message = "原因不能超过 255 个字")
    private String reason;
}
