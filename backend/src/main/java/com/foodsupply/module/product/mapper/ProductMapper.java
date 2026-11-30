package com.foodsupply.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.foodsupply.module.product.entity.Product;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

public interface ProductMapper extends BaseMapper<Product> {

    /** 已经被历史订单引用过的商品不能删，明细表有外键，删了会直接报错 */
    @Select("SELECT COUNT(*) FROM purchase_order_item WHERE product_id = #{productId}")
    long countOrderItems(@Param("productId") Long productId);

    /**
     * 收货时累加库存。用 set x = x + ? 而不是先查再写，
     * 免得并发下两次收货把同一个基数算两遍、丢一次增量。
     */
    @Update("UPDATE product SET stock_quantity = stock_quantity + #{quantity} WHERE id = #{productId}")
    int increaseStock(@Param("productId") Long productId, @Param("quantity") BigDecimal quantity);
}
