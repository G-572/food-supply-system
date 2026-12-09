package com.foodsupply.module.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.foodsupply.common.BizException;
import com.foodsupply.module.product.dto.CategoryRequest;
import com.foodsupply.module.product.entity.ProductCategory;
import com.foodsupply.module.product.mapper.ProductCategoryMapper;
import com.foodsupply.module.product.vo.CategoryVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品分类字典。分类是全局共用的，只有管理员能改；
 * 商品表里存的是分类名称，所以改名要同步刷商品表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryService {

    private final ProductCategoryMapper categoryMapper;

    public List<CategoryVO> list() {
        Map<String, Long> counts = new HashMap<>();
        for (Map<String, Object> row : categoryMapper.countGroupByCategory()) {
            counts.put(String.valueOf(row.get("category")),
                    Long.parseLong(String.valueOf(row.get("cnt"))));
        }

        return categoryMapper.selectList(Wrappers.<ProductCategory>lambdaQuery()
                        .orderByAsc(ProductCategory::getSortOrder)
                        .orderByAsc(ProductCategory::getId))
                .stream()
                .map(c -> new CategoryVO(c.getId(), c.getName(),
                        counts.getOrDefault(c.getName(), 0L)))
                .toList();
    }

    @Transactional
    public Long create(CategoryRequest request) {
        String name = request.getName().trim();
        if (exists(name, null)) {
            throw BizException.badRequest("分类「" + name + "」已经存在");
        }

        ProductCategory category = new ProductCategory();
        category.setName(name);
        category.setSortOrder(nextSortOrder());
        categoryMapper.insert(category);
        return category.getId();
    }

    @Transactional
    public void rename(Long id, CategoryRequest request) {
        ProductCategory category = requireCategory(id);
        String newName = request.getName().trim();
        if (newName.equals(category.getName())) {
            return;
        }
        if (exists(newName, id)) {
            throw BizException.badRequest("分类「" + newName + "」已经存在");
        }

        String oldName = category.getName();
        category.setName(newName);
        categoryMapper.updateById(category);

        // 商品表存的是名称，改名后把用到旧名字的商品一起刷过去
        int affected = categoryMapper.renameInProducts(oldName, newName);
        log.info("分类改名 {} -> {}，同步更新 {} 个商品", oldName, newName, affected);
    }

    @Transactional
    public void delete(Long id) {
        ProductCategory category = requireCategory(id);
        long used = categoryMapper.countProducts(category.getName());
        if (used > 0) {
            throw BizException.badRequest(
                    "分类「" + category.getName() + "」下还有 " + used + " 个商品，先改掉再删");
        }
        categoryMapper.deleteById(id);
    }

    private ProductCategory requireCategory(Long id) {
        ProductCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw BizException.notFound("分类不存在");
        }
        return category;
    }

    /** excludeId 用于改名时排除自己 */
    private boolean exists(String name, Long excludeId) {
        return categoryMapper.selectCount(Wrappers.<ProductCategory>lambdaQuery()
                .eq(ProductCategory::getName, name)
                .ne(excludeId != null, ProductCategory::getId, excludeId)) > 0;
    }

    private int nextSortOrder() {
        List<ProductCategory> all = categoryMapper.selectList(null);
        return all.stream()
                .map(ProductCategory::getSortOrder)
                .filter(java.util.Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0) + 1;
    }
}
