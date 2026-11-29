# 权限矩阵

权限码共 34 条，按模块分组。接口上用 `@PreAuthorize("hasAuthority('xxx')")` 卡。

## 权限码一览

| 模块 | 权限码 | 说明 | ADMIN | PURCHASER | SUPPLIER |
| --- | --- | --- | :---: | :---: | :---: |
| user | `user:list` | 查看用户 | ✓ | | |
| user | `user:create` | 创建用户 | ✓ | | |
| user | `user:update` | 修改用户与状态 | ✓ | | |
| user | `user:delete` | 删除用户 | ✓ | | |
| user | `user:audit` | 审核注册申请 | ✓ | | |
| user | `user:assign-role` | 分配角色 | ✓ | | |
| role | `role:list` | 查看角色 | ✓ | | |
| role | `role:create` | 创建角色 | ✓ | | |
| role | `role:update` | 修改角色 | ✓ | | |
| role | `role:delete` | 删除角色 | ✓ | | |
| role | `role:assign-permission` | 给角色配权限 | ✓ | | |
| permission | `permission:list` | 查看权限字典 | ✓ | | |
| supplier | `supplier:read` | 查看供货商 | ✓ | ✓ | ✓ |
| supplier | `supplier:create` | 新增供货商 | ✓ | | |
| supplier | `supplier:update` | 修改供货商 | ✓ | | |
| supplier | `supplier:delete` | 删除供货商 | ✓ | | |
| product | `product:read` | 查看商品 | ✓ | ✓ | ✓ |
| product | `product:create` | 新增商品 | ✓ | | ✓ |
| product | `product:update` | 修改商品与单价 | ✓ | | ✓ |
| product | `product:delete` | 删除商品 | ✓ | | |
| plan | `plan:read` | 查看采购计划 | ✓ | ✓ | |
| plan | `plan:create` | 新建采购计划 | ✓ | ✓ | |
| plan | `plan:update` | 修改采购计划 | ✓ | ✓ | |
| plan | `plan:send` | 发送计划并拆单 | ✓ | ✓ | |
| plan | `plan:cancel` | 取消采购计划 | ✓ | ✓ | |
| plan | `plan:delete` | 删除草稿计划 | ✓ | ✓ | |
| order | `order:read` | 查看子单 | ✓ | ✓ | ✓ |
| order | `order:confirm` | 供货商接单 | ✓ | | ✓ |
| order | `order:reject` | 供货商驳回 | ✓ | | ✓ |
| order | `order:deliver` | 标记已送达 | ✓ | | ✓ |
| order | `order:receive` | 确认已收货 | ✓ | ✓ | |
| order | `order:not-delivered` | 标记未送达 | ✓ | ✓ | |
| order | `order:cancel` | 强制取消子单 | ✓ | ✓ | |
| settlement | `settlement:view` | 查看月结累计金额 | ✓ | ✓ | ✓ |

统计：ADMIN 34 条，PURCHASER 13 条，SUPPLIER 9 条。

## 权限码只管「能不能调」

真正的数据隔离在 Service 层做，同一个权限码下不同角色的可见范围不同：

| 角色 | 范围限制 |
| --- | --- |
| 供货商 | 商品只能动自己名下的（`product.supplier_id` = 账号绑定值）；子单只能看和操作自己的；查列表时传别人的 `supplierId` 会被强制覆盖 |
| 采购员 | 采购计划只能看自己的（`purchaser_id`）；子单只能看和操作自己计划下的 |
| 管理员 | 不受范围限制 |

越权访问的返回码分两种：

- 没这个权限码 → `403`，由 `@PreAuthorize` 或 `AccessDeniedHandler` 拦下
- 有权限码但数据不是自己的 → `403`，由 Service 里的归属校验抛出，提示「只能操作自己名下的商品」这类具体原因

## 几个约束

**管理员唯一。** 注册和建号接口都拒绝创建 ADMIN，审核也只能在 PURCHASER 和 SUPPLIER 之间选。管理员账号只存在于种子数据里，防止系统里出现多个最高权限账号。

**注册默认挂最低角色。** 新注册的账号先落 SUPPLIER 角色和 PENDING 状态，什么都干不了；审核通过时把角色全量替换成申请的那个。

**权限不缓存。** 每次请求都实时查 `sys_role_permission`（一条联表 SQL），所以给角色加减权限后立即生效，不需要手动清缓存，也不依赖 Redis。

**不能锁死自己。** 停用和删除账号都会拦住操作者本人；删除还会拦住最后一个管理员。
