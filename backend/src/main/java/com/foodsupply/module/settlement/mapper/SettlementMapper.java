package com.foodsupply.module.settlement.mapper;

import com.foodsupply.module.settlement.vo.CategorySettlementVO;
import com.foodsupply.module.settlement.vo.DailyPointVO;
import com.foodsupply.module.settlement.vo.ProductSettlementVO;
import com.foodsupply.module.settlement.vo.SupplierSettlementVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 月结用的两条聚合查询。不继承 BaseMapper，这里不需要单表 CRUD。
 * 口径固定为：状态已收货，且收货时间落在 [start, end) 区间。
 */
public interface SettlementMapper {

    @Select("""
            <script>
            SELECT o.supplier_id AS supplierId,
                   s.name        AS supplierName,
                   COUNT(DISTINCT o.id) AS orderCount,
                   COALESCE(SUM(o.total_amount), 0) AS totalAmount
            FROM purchase_order o
            JOIN supplier s ON s.id = o.supplier_id
            WHERE o.status = 'RECEIVED'
              AND o.received_at &gt;= #{start}
              AND o.received_at &lt; #{end}
              <if test="supplierId != null">AND o.supplier_id = #{supplierId}</if>
            GROUP BY o.supplier_id, s.name
            ORDER BY totalAmount DESC
            </script>
            """)
    List<SupplierSettlementVO> summarizeBySupplier(@Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end,
                                                   @Param("supplierId") Long supplierId);

    /**
     * 按商品汇总。分组带上 product_name 和 unit，是因为明细里存的是快照，
     * 同一商品改过名或换过单位，历史月份就该分开显示，不能合并成一行。
     */
    @Select("""
            <script>
            SELECT i.product_id   AS productId,
                   i.product_name AS productName,
                   i.unit         AS unit,
                   SUM(i.quantity)   AS totalQuantity,
                   SUM(i.subtotal)   AS totalAmount,
                   COUNT(DISTINCT o.id) AS orderCount
            FROM purchase_order_item i
            JOIN purchase_order o ON o.id = i.order_id
            WHERE o.status = 'RECEIVED'
              AND o.received_at &gt;= #{start}
              AND o.received_at &lt; #{end}
              <if test="supplierId != null">AND o.supplier_id = #{supplierId}</if>
            GROUP BY i.product_id, i.product_name, i.unit
            ORDER BY totalAmount DESC
            </script>
            """)
    List<ProductSettlementVO> summarizeByProduct(@Param("start") LocalDateTime start,
                                                 @Param("end") LocalDateTime end,
                                                 @Param("supplierId") Long supplierId);

    /** 按天汇总，只返回有收货记录的天，没有的天由前端补 0 */
    @Select("""
            <script>
            SELECT DATE(o.received_at) AS day,
                   COUNT(*)            AS orderCount,
                   COALESCE(SUM(o.total_amount), 0) AS amount
            FROM purchase_order o
            WHERE o.status = 'RECEIVED'
              AND o.received_at &gt;= #{start}
              AND o.received_at &lt; #{end}
              <if test="supplierId != null">AND o.supplier_id = #{supplierId}</if>
            GROUP BY DATE(o.received_at)
            ORDER BY day
            </script>
            """)
    List<DailyPointVO> summarizeByDay(@Param("start") LocalDateTime start,
                                      @Param("end") LocalDateTime end,
                                      @Param("supplierId") Long supplierId);

    /**
     * 按商品分类汇总金额。分类取商品表当前的值，
     * 商品被删了就归到"未分类"，不让它从图里消失。
     */
    @Select("""
            <script>
            SELECT COALESCE(p.category, '未分类') AS category,
                   SUM(i.subtotal)               AS totalAmount,
                   COUNT(DISTINCT o.id)          AS orderCount
            FROM purchase_order_item i
            JOIN purchase_order o ON o.id = i.order_id
            LEFT JOIN product p ON p.id = i.product_id
            WHERE o.status = 'RECEIVED'
              AND o.received_at &gt;= #{start}
              AND o.received_at &lt; #{end}
              <if test="supplierId != null">AND o.supplier_id = #{supplierId}</if>
            GROUP BY COALESCE(p.category, '未分类')
            ORDER BY totalAmount DESC
            </script>
            """)
    List<CategorySettlementVO> summarizeByCategory(@Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end,
                                                   @Param("supplierId") Long supplierId);
}
