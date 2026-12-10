package com.foodsupply.module.dashboard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.foodsupply.module.dashboard.vo.DashboardVO;
import com.foodsupply.module.dashboard.vo.StatVO;
import com.foodsupply.module.dashboard.vo.TodoVO;
import com.foodsupply.module.order.entity.PurchaseOrder;
import com.foodsupply.module.order.mapper.PurchaseOrderMapper;
import com.foodsupply.module.plan.entity.PurchasePlan;
import com.foodsupply.module.plan.mapper.PurchasePlanMapper;
import com.foodsupply.module.product.entity.Product;
import com.foodsupply.module.product.mapper.ProductMapper;
import com.foodsupply.module.rbac.entity.SysUser;
import com.foodsupply.module.rbac.mapper.SysUserMapper;
import com.foodsupply.module.supplier.entity.Supplier;
import com.foodsupply.module.supplier.mapper.SupplierMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 首页数据。三类角色共用一套结构，卡片和待办按角色各算各的。
 * 数据量不大，直接查出来在内存里加总，没有单独写聚合 SQL。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final int TODO_LIMIT = 5;

    private static final String PENDING_CONFIRM = "PENDING_CONFIRM";
    private static final String DELIVERED = "DELIVERED";
    private static final String NOT_DELIVERED = "NOT_DELIVERED";
    private static final String RECEIVED = "RECEIVED";
    private static final String DRAFT = "DRAFT";
    private static final String REJECTED = "REJECTED";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String USER_PENDING = "PENDING";

    private final PurchaseOrderMapper orderMapper;
    private final PurchasePlanMapper planMapper;
    private final ProductMapper productMapper;
    private final SupplierMapper supplierMapper;
    private final SysUserMapper userMapper;

    /** 供货商 id -> 名称，待办列表里要显示，避免逐条查 */
    private Map<Long, String> supplierNames() {
        Map<Long, String> map = new HashMap<>();
        for (Supplier supplier : supplierMapper.selectList(null)) {
            map.put(supplier.getId(), supplier.getName());
        }
        return map;
    }

    public DashboardVO summary(Long userId, Long supplierId, boolean admin) {
        LocalDateTime start = YearMonth.now().atDay(1).atStartOfDay();
        LocalDateTime end = start.plusMonths(1);

        if (supplierId != null) {
            return supplierView(supplierId, start, end);
        }
        if (admin) {
            return adminView(start, end);
        }
        return purchaserView(userId, start, end);
    }

    private DashboardVO supplierView(Long supplierId, LocalDateTime start, LocalDateTime end) {
        long pending = countOrders(supplierId, null, PENDING_CONFIRM);
        long delivered = countOrders(supplierId, null, DELIVERED);
        long notDelivered = countOrders(supplierId, null, NOT_DELIVERED);
        long rejected = countOrders(supplierId, null, REJECTED);
        BigDecimal monthAmount = sumReceived(supplierId, null, start, end);

        DashboardVO vo = new DashboardVO();
        vo.setRole("SUPPLIER");
        vo.setStats(List.of(
                new StatVO("pending", "待接单", String.valueOf(pending), "等待接单"),
                new StatVO("delivered", "已送达", String.valueOf(delivered), "等待采购方收货"),
                new StatVO("notDelivered", "未送达", String.valueOf(notDelivered), "需要补交"),
                new StatVO("monthAmount", "本月应收", money(monthAmount), "已收货金额")));
        List<TodoVO> todos = new ArrayList<>(todos(orderMapper.selectList(
                baseOrderQuery(supplierId, null, PENDING_CONFIRM)
                        .orderByDesc(PurchaseOrder::getCreatedAt)
                        .last("LIMIT " + TODO_LIMIT))));
        // 被驳回的单也得让供货商看见，否则不知道哪单没做成
        todos.addAll(todos(orderMapper.selectList(baseOrderQuery(supplierId, null, REJECTED)
                .orderByDesc(PurchaseOrder::getUpdatedAt)
                .last("LIMIT 3"))));

        vo.setTodoTitle("待接单的订单");
        vo.setTodoLink("/orders");
        vo.setTodoTotal((int) (pending + rejected));
        vo.setTodos(todos);
        return vo;
    }

    private DashboardVO purchaserView(Long userId, LocalDateTime start, LocalDateTime end) {
        long draft = planMapper.selectCount(Wrappers.<PurchasePlan>lambdaQuery()
                .eq(PurchasePlan::getPurchaserId, userId)
                .eq(PurchasePlan::getStatus, DRAFT));
        List<Long> planIds = planIdsOf(userId);
        long delivered = countOrders(null, planIds, DELIVERED);
        long notDelivered = countOrders(null, planIds, NOT_DELIVERED);
        BigDecimal monthAmount = sumReceived(null, planIds, start, end);

        DashboardVO vo = new DashboardVO();
        vo.setRole("PURCHASER");
        vo.setStats(List.of(
                new StatVO("draft", "草稿计划", String.valueOf(draft), "还没发送"),
                new StatVO("delivered", "待收货", String.valueOf(delivered), "供货商已送达"),
                new StatVO("notDelivered", "未送达", String.valueOf(notDelivered), "等待补交"),
                new StatVO("monthAmount", "本月采购", money(monthAmount), "已收货金额")));
        vo.setTodoTitle("已送达待收货");
        vo.setTodoLink("/orders");
        vo.setTodoTotal((int) delivered);
        vo.setTodos(planIds.isEmpty() ? List.of()
                : todos(orderMapper.selectList(baseOrderQuery(null, planIds, DELIVERED)
                        .orderByDesc(PurchaseOrder::getDeliveredAt)
                        .last("LIMIT " + TODO_LIMIT))));
        return vo;
    }

    private DashboardVO adminView(LocalDateTime start, LocalDateTime end) {
        long users = userMapper.selectCount(null);
        long products = productMapper.selectCount(null);
        long suppliers = supplierMapper.selectCount(null);
        BigDecimal monthAmount = sumReceived(null, null, start, end);

        List<TodoVO> todos = new ArrayList<>();
        long pendingUsers = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getStatus, USER_PENDING));
        long timeoutOrders = orderMapper.selectCount(Wrappers.<PurchaseOrder>lambdaQuery()
                .eq(PurchaseOrder::getStatus, PENDING_CONFIRM)
                .lt(PurchaseOrder::getCreatedAt, LocalDateTime.now().minusHours(24)));
        long rejectedOrders = countOrders(null, null, REJECTED);
        long confirmedOrders = countOrders(null, null, CONFIRMED);
        long deliveredOrders = countOrders(null, null, DELIVERED);

        // 该审核的账号优先，其次卡住的单
        todos.addAll(userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getStatus, USER_PENDING)
                        .orderByAsc(SysUser::getCreatedAt)
                        .last("LIMIT 3")).stream()
                .map(u -> new TodoVO(u.getUsername(),
                        "账号注册",
                        "申请 " + roleLabel(u.getAppliedRole()),
                        u.getCreatedAt() == null ? "" : u.getCreatedAt().format(TIME_FMT),
                        USER_PENDING, "待审核", "/users"))
                .toList());
        Map<Long, String> names = supplierNames();
        todos.addAll(todos(orderMapper.selectList(Wrappers.<PurchaseOrder>lambdaQuery()
                .eq(PurchaseOrder::getStatus, PENDING_CONFIRM)
                .lt(PurchaseOrder::getCreatedAt, LocalDateTime.now().minusHours(24))
                .orderByAsc(PurchaseOrder::getCreatedAt)
                .last("LIMIT 3")), "超时未接单", names));
        todos.addAll(todos(orderMapper.selectList(baseOrderQuery(null, null, REJECTED)
                .orderByDesc(PurchaseOrder::getUpdatedAt)
                .last("LIMIT 2")), "已驳回", names));
        todos.addAll(todos(orderMapper.selectList(baseOrderQuery(null, null, CONFIRMED)
                .orderByDesc(PurchaseOrder::getConfirmedAt)
                .last("LIMIT 2")), "已接单未送达", names));
        todos.addAll(todos(orderMapper.selectList(baseOrderQuery(null, null, DELIVERED)
                .orderByDesc(PurchaseOrder::getDeliveredAt)
                .last("LIMIT 3")), "已送达待收货", names));

        DashboardVO vo = new DashboardVO();
        vo.setRole("ADMIN");
        vo.setStats(List.of(
                new StatVO("users", "用户", String.valueOf(users), "含待审核"),
                new StatVO("suppliers", "供货商", String.valueOf(suppliers), "合作中"),
                new StatVO("products", "商品", String.valueOf(products), "在售与下架"),
                new StatVO("monthAmount", "本月采购", money(monthAmount), "已收货金额")));
        vo.setTodoTitle("待办");
        vo.setTodoLink("/orders");
        vo.setTodoTotal((int) (pendingUsers + timeoutOrders + rejectedOrders
                + confirmedOrders + deliveredOrders));
        vo.setTodos(todos.stream().limit(TODO_LIMIT * 2).toList());
        return vo;
    }

    private String roleLabel(String roleCode) {
        if (roleCode == null) {
            return "新账号";
        }
        return switch (roleCode) {
            case "PURCHASER" -> "采购员";
            case "SUPPLIER" -> "供货商";
            default -> roleCode;
        };
    }

    private LambdaQueryWrapper<PurchaseOrder> baseOrderQuery(Long supplierId, List<Long> planIds,
                                                            String status) {
        return Wrappers.<PurchaseOrder>lambdaQuery()
                .eq(supplierId != null, PurchaseOrder::getSupplierId, supplierId)
                .in(planIds != null, PurchaseOrder::getPlanId, planIds)
                .eq(PurchaseOrder::getStatus, status);
    }

    private long countOrders(Long supplierId, List<Long> planIds, String status) {
        if (planIds != null && planIds.isEmpty()) {
            return 0;
        }
        return orderMapper.selectCount(baseOrderQuery(supplierId, planIds, status));
    }

    private BigDecimal sumReceived(Long supplierId, List<Long> planIds,
                                   LocalDateTime start, LocalDateTime end) {
        if (planIds != null && planIds.isEmpty()) {
            return BigDecimal.ZERO;
        }
        List<PurchaseOrder> list = orderMapper.selectList(Wrappers.<PurchaseOrder>lambdaQuery()
                .select(PurchaseOrder::getTotalAmount)
                .eq(PurchaseOrder::getStatus, RECEIVED)
                .ge(PurchaseOrder::getReceivedAt, start)
                .lt(PurchaseOrder::getReceivedAt, end)
                .eq(supplierId != null, PurchaseOrder::getSupplierId, supplierId)
                .in(planIds != null, PurchaseOrder::getPlanId, planIds));
        return list.stream()
                .map(PurchaseOrder::getTotalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 采购员名下的计划 id，用来限定订单范围 */
    private List<Long> planIdsOf(Long purchaserId) {
        return planMapper.selectList(Wrappers.<PurchasePlan>lambdaQuery()
                        .select(PurchasePlan::getId)
                        .eq(PurchasePlan::getPurchaserId, purchaserId))
                .stream().map(PurchasePlan::getId).toList();
    }

    private List<TodoVO> todos(List<PurchaseOrder> orders) {
        return todos(orders, null, supplierNames());
    }

    /** statusTextOverride 用来把"待接单"换成"超时未接单"这种更具体的说法 */
    private List<TodoVO> todos(List<PurchaseOrder> orders, String statusTextOverride,
                               Map<Long, String> names) {
        return orders.stream()
                .map(o -> new TodoVO(o.getOrderNo(),
                        names.getOrDefault(o.getSupplierId(), "—"),
                        "金额 " + money(o.getTotalAmount()),
                        o.getCreatedAt() == null ? "" : o.getCreatedAt().format(TIME_FMT),
                        o.getStatus(),
                        statusTextOverride != null ? statusTextOverride : statusText(o.getStatus()),
                        "/orders"))
                .toList();
    }

    private String money(BigDecimal value) {
        return "￥" + (value == null ? BigDecimal.ZERO : value).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private String statusText(String status) {
        return switch (status) {
            case PENDING_CONFIRM -> "待接单";
            case DELIVERED -> "已送达";
            case NOT_DELIVERED -> "未送达";
            case RECEIVED -> "已收货";
            case CONFIRMED -> "已接单";
            case REJECTED -> "已驳回";
            default -> status;
        };
    }
}
