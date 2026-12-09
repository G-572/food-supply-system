package com.foodsupply.module.product.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CategoryVO {

    private Long id;

    private String name;

    /** 该分类下现有商品数，删除时用它提示"还有几个商品在用" */
    private Long productCount;
}
