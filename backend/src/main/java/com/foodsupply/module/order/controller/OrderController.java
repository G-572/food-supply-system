package com.foodsupply.module.order.controller;

import com.foodsupply.common.PageResult;
import com.foodsupply.common.Result;
import com.foodsupply.module.order.service.OrderService;
import com.foodsupply.module.order.vo.OrderVO;
import com.foodsupply.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 子单查询。三类角色都有 order:read，但看到的数据范围不同，
 * 具体范围在 Service 里按登录身份收敛。
 */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    /** 管理员专属权限，用来区分"能看全部"的身份 */
    private static final String ADMIN_MARK = "user:list";

    private final OrderService orderService;

    private final CurrentUser currentUser;

    @GetMapping
    @PreAuthorize("hasAuthority('order:read')")
    public Result<PageResult<OrderVO>> page(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String planNo) {
        return Result.ok(orderService.page(pageNum, pageSize, status, supplierId, planNo,
                currentUser.id(), currentUser.supplierId(), currentUser.hasAuthority(ADMIN_MARK)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('order:read')")
    public Result<OrderVO> detail(@PathVariable Long id) {
        return Result.ok(orderService.get(id, currentUser.id(),
                currentUser.supplierId(), currentUser.hasAuthority(ADMIN_MARK)));
    }
}
