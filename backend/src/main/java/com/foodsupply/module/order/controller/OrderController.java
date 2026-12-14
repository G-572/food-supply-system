package com.foodsupply.module.order.controller;

import com.foodsupply.common.PageResult;
import com.foodsupply.common.Result;
import com.foodsupply.module.order.dto.NotDeliveredRequest;
import com.foodsupply.module.order.service.OrderService;
import com.foodsupply.module.plan.service.PlanService;
import com.foodsupply.module.order.vo.OrderVO;
import com.foodsupply.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    private final PlanService planService;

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

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('order:confirm')")
    public Result<Void> confirm(@PathVariable Long id) {
        orderService.confirm(id, currentUser.supplierId());
        return Result.ok("已接单", null);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('order:reject')")
    public Result<Void> reject(@PathVariable Long id) {
        orderService.reject(id, currentUser.supplierId());
        return Result.ok("已驳回", null);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('order:cancel')")
    public Result<Void> cancel(@PathVariable Long id) {
        orderService.cancel(id, currentUser.id(), currentUser.hasAuthority(ADMIN_MARK));
        return Result.ok("已取消", null);
    }

    @PostMapping("/{id}/deliver")
    @PreAuthorize("hasAuthority('order:deliver')")
    public Result<Void> deliver(@PathVariable Long id) {
        orderService.deliver(id, currentUser.id(), currentUser.supplierId(),
                currentUser.hasAuthority(ADMIN_MARK));
        return Result.ok("已标记送达", null);
    }

    /**
     * 驳回单重新编辑：明细放回当天草稿计划，原单作废。
     * 权限码跟取消共用，都是"对订单的处置权"。
     */
    @PostMapping("/{id}/reedit")
    @PreAuthorize("hasAuthority('order:cancel')")
    public Result<Long> reedit(@PathVariable Long id) {
        return Result.ok("已放回草稿计划", planService.reopenFromRejectedOrder(id,
                currentUser.id(), currentUser.hasAuthority(ADMIN_MARK)));
    }

    /** 收货会累加商品库存，所以放在事务里，和状态变更一起提交 */
    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('order:receive')")
    public Result<Void> receive(@PathVariable Long id) {
        orderService.receive(id, currentUser.id(), currentUser.hasAuthority(ADMIN_MARK));
        return Result.ok("已确认收货", null);
    }

    @PostMapping("/{id}/not-delivered")
    @PreAuthorize("hasAuthority('order:not-delivered')")
    public Result<Void> notDelivered(@PathVariable Long id,
                                     @Valid @RequestBody NotDeliveredRequest request) {
        orderService.notDelivered(id, request, currentUser.id(), currentUser.hasAuthority(ADMIN_MARK));
        return Result.ok("已标记未送达", null);
    }
}
