package com.foodsupply.module.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.foodsupply.common.BizException;
import com.foodsupply.common.PageResult;
import com.foodsupply.module.order.dto.NotDeliveredRequest;
import com.foodsupply.module.order.entity.PurchaseOrder;
import com.foodsupply.module.order.entity.PurchaseOrderItem;
import com.foodsupply.module.order.enums.OrderStatus;
import com.foodsupply.module.order.mapper.PurchaseOrderItemMapper;
import com.foodsupply.module.order.mapper.PurchaseOrderMapper;
import com.foodsupply.module.order.vo.OrderItemVO;
import com.foodsupply.module.order.vo.OrderVO;
import com.foodsupply.module.plan.entity.PurchasePlan;
import com.foodsupply.module.plan.mapper.PurchasePlanMapper;
import com.foodsupply.module.product.mapper.ProductMapper;
import com.foodsupply.module.supplier.entity.Supplier;
import com.foodsupply.module.supplier.mapper.SupplierMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 子单查询。这一层最要紧的不是返回字段，是数据范围：
 * 供货商只看自己的单，采购员只看自己计划下的单，管理员看全部。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PurchaseOrderMapper orderMapper;
    private final PurchaseOrderItemMapper orderItemMapper;
    private final PurchasePlanMapper planMapper;
    private final SupplierMapper supplierMapper;
    private final ProductMapper productMapper;

    public PageResult<OrderVO> page(int pageNum, int pageSize, String status, Long supplierId,
                                    String planNo, Long currentUserId, Long currentSupplierId,
                                    boolean admin) {
        int current = Math.max(pageNum, 1);
        int size = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);

        LambdaQueryWrapper<PurchaseOrder> wrapper = Wrappers.<PurchaseOrder>lambdaQuery()
                .eq(StringUtils.hasText(status), PurchaseOrder::getStatus, status)
                .orderByDesc(PurchaseOrder::getId);

        if (currentSupplierId != null) {
            // 供货商账号：范围直接按死成自己绑定的那家
            wrapper.eq(PurchaseOrder::getSupplierId, currentSupplierId);
        } else if (!admin) {
            // 采购员：子单表里没有 purchaser_id，只能先取出自己的计划 id 再过滤
            List<Long> ownPlanIds = planIdsOf(currentUserId);
            if (ownPlanIds.isEmpty()) {
                return empty(current, size);
            }
            wrapper.in(PurchaseOrder::getPlanId, ownPlanIds);
        } else if (supplierId != null) {
            // 管理员可以按供货商筛
            wrapper.eq(PurchaseOrder::getSupplierId, supplierId);
        }

        if (StringUtils.hasText(planNo)) {
            List<Long> matched = planMapper.selectList(Wrappers.<PurchasePlan>lambdaQuery()
                            .select(PurchasePlan::getId)
                            .like(PurchasePlan::getPlanNo, planNo))
                    .stream().map(PurchasePlan::getId).toList();
            if (matched.isEmpty()) {
                return empty(current, size);
            }
            wrapper.in(PurchaseOrder::getPlanId, matched);
        }

        Page<PurchaseOrder> page = orderMapper.selectPage(new Page<>(current, size), wrapper);
        return new PageResult<>(page.getTotal(), page.getCurrent(), page.getSize(),
                toVOList(page.getRecords(), false));
    }

    public OrderVO get(Long id, Long currentUserId, Long currentSupplierId, boolean admin) {
        PurchaseOrder order = requireOrder(id);
        assertVisible(order, currentUserId, currentSupplierId, admin);
        return toVOList(List.of(order), true).get(0);
    }

    // 以下是第一批状态推进。两件事分开校验：能不能操作这张单（归属），
    // 以及当前状态能不能走到目标状态（白名单）。

    /** 供货商接单 */
    @Transactional
    public void confirm(Long id, Long currentSupplierId) {
        PurchaseOrder order = requireOwnOrder(id, currentSupplierId);
        assertCanMove(order, OrderStatus.CONFIRMED);

        orderMapper.update(null, Wrappers.<PurchaseOrder>lambdaUpdate()
                .eq(PurchaseOrder::getId, id)
                .set(PurchaseOrder::getStatus, OrderStatus.CONFIRMED.name())
                .set(PurchaseOrder::getConfirmedAt, LocalDateTime.now()));
        log.info("子单接单: orderNo={}", order.getOrderNo());
    }

    /** 供货商驳回。单据到此为止，还想买得另建计划 */
    @Transactional
    public void reject(Long id, Long currentSupplierId) {
        PurchaseOrder order = requireOwnOrder(id, currentSupplierId);
        assertCanMove(order, OrderStatus.REJECTED);

        orderMapper.update(null, Wrappers.<PurchaseOrder>lambdaUpdate()
                .eq(PurchaseOrder::getId, id)
                .set(PurchaseOrder::getStatus, OrderStatus.REJECTED.name()));
        log.info("子单驳回: orderNo={}", order.getOrderNo());
    }

    /** 取消。采购员只能取消自己计划下的单，管理员不限 */
    @Transactional
    public void cancel(Long id, Long currentUserId, boolean admin) {
        PurchaseOrder order = requireOrder(id);
        assertPurchaserScope(order, currentUserId, admin);
        assertCanMove(order, OrderStatus.CANCELLED);

        orderMapper.update(null, Wrappers.<PurchaseOrder>lambdaUpdate()
                .eq(PurchaseOrder::getId, id)
                .set(PurchaseOrder::getStatus, OrderStatus.CANCELLED.name()));
        log.info("子单取消: orderNo={}", order.getOrderNo());
    }

    /**
     * 标记已送达。供货商正常送货是 CONFIRMED -> DELIVERED；
     * 被拒收（未送达）的单补交后也走这里，状态回到已送达，采购方才能再收货。
     */
    @Transactional
    public void deliver(Long id, Long currentUserId, Long currentSupplierId, boolean admin) {
        PurchaseOrder order = requireOrder(id);

        if (currentSupplierId != null) {
            if (!currentSupplierId.equals(order.getSupplierId())) {
                throw BizException.forbidden("只能操作自己名下的订单");
            }
        } else {
            assertPurchaserScope(order, currentUserId, admin);
        }

        assertCanMove(order, OrderStatus.DELIVERED);

        orderMapper.update(null, Wrappers.<PurchaseOrder>lambdaUpdate()
                .eq(PurchaseOrder::getId, id)
                .set(PurchaseOrder::getStatus, OrderStatus.DELIVERED.name())
                .set(PurchaseOrder::getDeliveredAt, LocalDateTime.now())
                .set(PurchaseOrder::getNotDeliveredReason, null));
        log.info("子单已送达: orderNo={}", order.getOrderNo());
    }

    /**
     * 采购员确认收货。除了改状态，还要把明细数量累加回商品库存——
     * 这一步跨了模块，所以和状态变更放在同一个事务里，要么都成要么都不成。
     */
    @Transactional
    public void receive(Long id, Long currentUserId, boolean admin) {
        PurchaseOrder order = requireOrder(id);
        assertPurchaserScope(order, currentUserId, admin);
        assertCanMove(order, OrderStatus.RECEIVED);

        // 上面 assertCanMove 是先读后判，两个请求同时进来会都读到 DELIVERED、都能过。
        // 真正卡住重复执行的是这里：把旧状态写进 where，只有第一个 update 能改到行，
        // 第二个影响行数为 0，抛出去回滚，后面的库存累加自然轮不到它。
        int affected = orderMapper.update(null, Wrappers.<PurchaseOrder>lambdaUpdate()
                .eq(PurchaseOrder::getId, id)
                .eq(PurchaseOrder::getStatus, OrderStatus.DELIVERED.name())
                .set(PurchaseOrder::getStatus, OrderStatus.RECEIVED.name())
                .set(PurchaseOrder::getReceivedAt, LocalDateTime.now()));
        if (affected == 0) {
            throw BizException.conflict("订单已被处理，请刷新后重试");
        }

        List<PurchaseOrderItem> items = loadItems(order.getId());
        for (PurchaseOrderItem item : items) {
            productMapper.increaseStock(item.getProductId(), item.getQuantity());
        }
        log.info("子单已收货: orderNo={}, 累加 {} 行库存", order.getOrderNo(), items.size());
    }

    /** 采购员标记未送达，原因必填，之后拿去跟供货商对账 */
    @Transactional
    public void notDelivered(Long id, NotDeliveredRequest request, Long currentUserId, boolean admin) {
        PurchaseOrder order = requireOrder(id);
        assertPurchaserScope(order, currentUserId, admin);
        assertCanMove(order, OrderStatus.NOT_DELIVERED);

        orderMapper.update(null, Wrappers.<PurchaseOrder>lambdaUpdate()
                .eq(PurchaseOrder::getId, id)
                .set(PurchaseOrder::getStatus, OrderStatus.NOT_DELIVERED.name())
                .set(PurchaseOrder::getNotDeliveredReason, request.getReason().trim()));
        log.info("子单标记未送达: orderNo={}, 原因={}", order.getOrderNo(), request.getReason());
    }

    private PurchaseOrder requireOrder(Long id) {
        PurchaseOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw BizException.notFound("订单不存在");
        }
        return order;
    }

    /** 供货商动单前必查：单子得存在，而且得是自家的 */
    private PurchaseOrder requireOwnOrder(Long id, Long currentSupplierId) {
        PurchaseOrder order = requireOrder(id);
        if (currentSupplierId == null || !currentSupplierId.equals(order.getSupplierId())) {
            throw BizException.forbidden("只能操作自己名下的订单");
        }
        return order;
    }

    private void assertCanMove(PurchaseOrder order, OrderStatus target) {
        OrderStatus current = OrderStatus.of(order.getStatus());
        if (!current.canMoveTo(target)) {
            throw BizException.conflict("订单当前状态是「" + current.getLabel()
                    + "」，不能变更为「" + target.getLabel() + "」");
        }
    }

    /**
     * 单条记录的可见性判断，规则跟列表一致：
     * 供货商比对 supplier_id，采购员回查计划的 purchaser_id。
     */
    private void assertVisible(PurchaseOrder order, Long currentUserId,
                               Long currentSupplierId, boolean admin) {
        if (currentSupplierId != null) {
            if (!currentSupplierId.equals(order.getSupplierId())) {
                throw BizException.forbidden("只能查看自己名下的订单");
            }
            return;
        }
        assertPurchaserScope(order, currentUserId, admin);
    }

    /** 采购员的范围：子单所属计划的采购员必须是本人 */
    private void assertPurchaserScope(PurchaseOrder order, Long currentUserId, boolean admin) {
        if (admin) {
            return;
        }
        PurchasePlan plan = planMapper.selectById(order.getPlanId());
        if (plan == null || !currentUserId.equals(plan.getPurchaserId())) {
            throw BizException.forbidden("只能访问自己计划下的订单");
        }
    }

    /**
     * 采购员的计划 id 集合。计划量级不大，先这样查；
     * 真要涨到几千条，这里应该改成一条联表 SQL。
     */
    private List<Long> planIdsOf(Long purchaserId) {
        return planMapper.selectList(Wrappers.<PurchasePlan>lambdaQuery()
                        .select(PurchasePlan::getId)
                        .eq(PurchasePlan::getPurchaserId, purchaserId))
                .stream().map(PurchasePlan::getId).toList();
    }

    private PageResult<OrderVO> empty(int current, int size) {
        return new PageResult<>(0, current, size, List.of());
    }

    private List<OrderVO> toVOList(List<PurchaseOrder> orders, boolean withItems) {
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, String> planNos = planMapper.selectBatchIds(
                        orders.stream().map(PurchaseOrder::getPlanId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(PurchasePlan::getId, PurchasePlan::getPlanNo));

        Map<Long, String> supplierNames = supplierMapper.selectBatchIds(
                        orders.stream().map(PurchaseOrder::getSupplierId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Supplier::getId, Supplier::getName));

        return orders.stream().map(order -> {
            OrderVO vo = new OrderVO();
            vo.setId(order.getId());
            vo.setOrderNo(order.getOrderNo());
            vo.setPlanId(order.getPlanId());
            vo.setPlanNo(planNos.get(order.getPlanId()));
            vo.setSupplierId(order.getSupplierId());
            vo.setSupplierName(supplierNames.get(order.getSupplierId()));
            vo.setStatus(order.getStatus());
            vo.setTotalAmount(order.getTotalAmount());
            vo.setNotDeliveredReason(order.getNotDeliveredReason());
            vo.setConfirmedAt(order.getConfirmedAt());
            vo.setDeliveredAt(order.getDeliveredAt());
            vo.setReceivedAt(order.getReceivedAt());
            vo.setCreatedAt(order.getCreatedAt());
            if (withItems) {
                vo.setItems(itemsOf(order.getId()));
            }
            return vo;
        }).toList();
    }

    private List<PurchaseOrderItem> loadItems(Long orderId) {
        return orderItemMapper.selectList(Wrappers.<PurchaseOrderItem>lambdaQuery()
                .eq(PurchaseOrderItem::getOrderId, orderId)
                .orderByAsc(PurchaseOrderItem::getId));
    }

    /** 明细读的全是快照字段，不碰商品表 */
    private List<OrderItemVO> itemsOf(Long orderId) {
        return loadItems(orderId).stream().map(item -> {
                    OrderItemVO vo = new OrderItemVO();
                    vo.setId(item.getId());
                    vo.setProductId(item.getProductId());
                    vo.setProductName(item.getProductName());
                    vo.setUnit(item.getUnit());
                    vo.setQuantity(item.getQuantity());
                    vo.setUnitPrice(item.getUnitPrice());
                    vo.setSubtotal(item.getSubtotal());
                    return vo;
                }).toList();
    }
}
