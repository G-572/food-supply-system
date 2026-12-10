package com.foodsupply.module.dashboard.controller;

import com.foodsupply.common.Result;
import com.foodsupply.module.dashboard.service.DashboardService;
import com.foodsupply.module.dashboard.vo.DashboardVO;
import com.foodsupply.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 首页数据。三类角色都能调，返回内容按当前登录人的角色和归属算。
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private static final String ADMIN_MARK = "user:list";

    private final DashboardService dashboardService;

    private final CurrentUser currentUser;

    @GetMapping("/summary")
    public Result<DashboardVO> summary() {
        return Result.ok(dashboardService.summary(currentUser.id(), currentUser.supplierId(),
                currentUser.hasAuthority(ADMIN_MARK)));
    }
}
