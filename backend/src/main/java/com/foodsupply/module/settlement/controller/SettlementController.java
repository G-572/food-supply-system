package com.foodsupply.module.settlement.controller;

import com.foodsupply.common.Result;
import com.foodsupply.module.settlement.service.SettlementService;
import com.foodsupply.module.settlement.vo.SettlementVO;
import com.foodsupply.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 月结统计。三个角色都有 settlement:view，区别只在看到的数据范围：
 * 供货商只看自家，采购员和管理员看全部。
 */
@RestController
@RequestMapping("/api/settlements")
@RequiredArgsConstructor
public class SettlementController {

    /** 管理员专属权限，用来区分"能看全部"的身份 */
    private static final String ADMIN_MARK = "user:list";

    private final SettlementService settlementService;

    private final CurrentUser currentUser;

    @GetMapping("/monthly")
    @PreAuthorize("hasAuthority('settlement:view')")
    public Result<SettlementVO> monthly(@RequestParam(required = false) String month,
                                        @RequestParam(required = false) Long supplierId) {
        return Result.ok(settlementService.monthly(month, supplierId,
                currentUser.supplierId(), currentUser.hasAuthority(ADMIN_MARK)));
    }

    @GetMapping("/daily")
    @PreAuthorize("hasAuthority('settlement:view')")
    public Result<SettlementVO> daily(@RequestParam(required = false) String date,
                                      @RequestParam(required = false) Long supplierId) {
        return Result.ok(settlementService.daily(date, supplierId,
                currentUser.supplierId(), currentUser.hasAuthority(ADMIN_MARK)));
    }
}
