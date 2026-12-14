package com.foodsupply.module.product.controller;

import com.foodsupply.common.BizException;
import com.foodsupply.common.Result;
import com.foodsupply.module.product.dto.CategoryRequest;
import com.foodsupply.module.product.service.CategoryService;
import com.foodsupply.module.product.vo.CategoryVO;
import com.foodsupply.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 商品分类字典。读接口三类角色都能用（商品筛选和新增商品都要），
 * 写接口只有管理员，分类是全局共用的，不能让单个供货商改。
 */
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    private final CurrentUser currentUser;

    @GetMapping
    @PreAuthorize("hasAuthority('product:read')")
    public Result<List<CategoryVO>> list() {
        return Result.ok(categoryService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('product:update')")
    public Result<Long> create(@Valid @RequestBody CategoryRequest request) {
        requireAdmin();
        return Result.ok("分类已新增", categoryService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('product:update')")
    public Result<Void> rename(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        requireAdmin();
        categoryService.rename(id, request);
        return Result.ok("分类已改名", null);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('product:update')")
    public Result<Void> delete(@PathVariable Long id) {
        requireAdmin();
        categoryService.delete(id);
        return Result.ok("分类已删除", null);
    }

    /** 供货商账号也有 product:update，但它只能维护自家商品，不能改全局分类 */
    private void requireAdmin() {
        if (currentUser.supplierId() != null) {
            throw BizException.forbidden("分类由管理员统一维护");
        }
    }
}
