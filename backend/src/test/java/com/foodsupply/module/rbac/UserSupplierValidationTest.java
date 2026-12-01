package com.foodsupply.module.rbac;

import com.foodsupply.common.BizException;
import com.foodsupply.common.ResultCode;
import com.foodsupply.module.rbac.dto.UserCreateRequest;
import com.foodsupply.module.rbac.dto.UserUpdateRequest;
import com.foodsupply.module.rbac.mapper.SysUserMapper;
import com.foodsupply.module.rbac.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 用户表里 supplier_id 是外键。校验没做的话，传个不存在的 id 会一路走到数据库，
 * 变成 500 而不是能看懂的 400。
 */
@SpringBootTest
@Transactional
class UserSupplierValidationTest {

    private static final long MISSING_SUPPLIER_ID = 999_999L;

    @Autowired
    private UserService userService;

    @Autowired
    private SysUserMapper userMapper;

    @Test
    void updateRejectsUnknownSupplier() {
        Long userId = userMapper.selectList(null).get(0).getId();

        UserUpdateRequest request = new UserUpdateRequest();
        request.setRealName("张三");
        request.setSupplierId(MISSING_SUPPLIER_ID);

        BizException ex = assertThrows(BizException.class, () -> userService.update(userId, request));
        assertEquals(ResultCode.BAD_REQUEST, ex.getResultCode());
        assertEquals("供货商不存在", ex.getMessage());
    }

    @Test
    void createRejectsUnknownSupplier() {
        UserCreateRequest request = new UserCreateRequest();
        request.setUsername("ghost_supplier");
        request.setPassword("test1234");
        request.setRealName("张三");
        request.setRoleCodes(List.of("SUPPLIER"));
        request.setSupplierId(MISSING_SUPPLIER_ID);

        BizException ex = assertThrows(BizException.class, () -> userService.create(request));
        assertEquals(ResultCode.BAD_REQUEST, ex.getResultCode());
        assertEquals("供货商不存在", ex.getMessage());
    }
}
