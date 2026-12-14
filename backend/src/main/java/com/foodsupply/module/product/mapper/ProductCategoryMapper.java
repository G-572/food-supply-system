package com.foodsupply.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.foodsupply.module.product.entity.ProductCategory;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

public interface ProductCategoryMapper extends BaseMapper<ProductCategory> {

    /** 一次把各分类的商品数查出来，避免列表里逐条 count */
    @Select("SELECT category AS category, COUNT(*) AS cnt FROM product "
            + "WHERE category IS NOT NULL GROUP BY category")
    List<Map<String, Object>> countGroupByCategory();

    @Select("SELECT COUNT(*) FROM product WHERE category = #{name}")
    long countProducts(@Param("name") String name);

    /** 分类改名时把商品表里的旧名字一起刷掉 */
    @Update("UPDATE product SET category = #{newName} WHERE category = #{oldName}")
    int renameInProducts(@Param("oldName") String oldName, @Param("newName") String newName);
}
