# 接口说明

完整的请求参数和示例在 Swagger 里：启动后端后打开 http://localhost:8080/swagger-ui.html 。这份文档只列清单和约定，方便对着看代码。

## 通用约定

- 统一前缀 `/api`
- 除注册和登录外，都要带 `Authorization: Bearer <token>`
- 返回结构固定为 `{ code, message, data }`，成功时 `code = 200`
- 分页返回的 `data` 是 `{ total, pageNum, pageSize, records }`
- 分页参数统一 `pageNum`（从 1 开始）、`pageSize`（上限 100）

## 错误码

| code | 含义 | 典型场景 |
| --- | --- | --- |
| 200 | 成功 | — |
| 400 | 参数错误 | 校验不通过、商品不存在、供货商不存在 |
| 401 | 未认证 | 没带 token、token 过期、已退出登录 |
| 403 | 无权限 | 权限码不匹配、操作别人的数据、账号待审核 |
| 404 | 不存在 | 按 id 查不到记录 |
| 409 | 状态冲突 | 非法状态跳转、重复用户名、删除被引用数据 |
| 500 | 服务器错误 | 未预期异常，详情只写日志不返回前端 |

## 认证

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/auth/register` | 无 | 注册，`appliedRole` 只能是 `PURCHASER` 或 `SUPPLIER`，注册后待审核 |
| POST | `/auth/login` | 无 | 登录，返回 token、有效期、用户信息（含角色和权限码）；绑定的供货商被停用时返回 403 |
| POST | `/auth/logout` | 登录即可 | 退出，`token_version` 自增，旧 token 立即失效 |
| GET | `/auth/me` | 登录即可 | 当前用户信息 |

## 用户与权限

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/users` | `user:list` | 分页，支持 `keyword`（账号或姓名）、`status` |
| POST | `/users` | `user:create` | 管理员建号，直接 ACTIVE |
| PUT | `/users/{id}` | `user:update` | 改姓名、手机号、绑定供货商 |
| PATCH | `/users/{id}/status` | `user:update` | 启用 / 停用，不能停用自己 |
| POST | `/users/{id}/audit` | `user:audit` | 审核注册申请，通过时指定角色和供货商 |
| PUT | `/users/{id}/roles` | `user:assign-role` | 全量覆盖角色 |
| DELETE | `/users/{id}` | `user:delete` | 删除，不能删自己、不能删最后一个管理员、名下有计划不给删 |
| GET | `/roles` | `role:list` | 角色列表 |
| POST | `/roles` | `role:create` | 新增角色 |
| PUT | `/roles/{id}` | `role:update` | 改角色 |
| DELETE | `/roles/{id}` | `role:delete` | 删角色 |
| GET | `/roles/{id}/permissions` | `role:list` | 角色已有的权限码 |
| PUT | `/roles/{id}/permissions` | `role:assign-permission` | 全量覆盖角色权限 |
| GET | `/permissions` | `permission:list` | 全部权限码，按模块分组 |

## 供货商

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/suppliers` | `supplier:read` | 分页，支持 `keyword`、`status` |
| GET | `/suppliers/{id}` | `supplier:read` | 详情 |
| POST | `/suppliers` | `supplier:create` | 新增 |
| PUT | `/suppliers/{id}` | `supplier:update` | 修改 |
| PATCH | `/suppliers/{id}/status` | `supplier:update` | 合作中 / 停用 |
| DELETE | `/suppliers/{id}` | `supplier:delete` | 删除前检查是否被商品或账号占用 |

## 商品

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/products` | `product:read` | 分页，支持 `keyword`、`category`、`status`；供货商只能看到自家商品 |
| GET | `/products/{id}` | `product:read` | 详情 |
| POST | `/products` | `product:create` | 新增，供货商账号只能建自家商品 |
| PUT | `/products/{id}` | `product:update` | 修改，供货商只能改自己的 |
| PATCH | `/products/{id}/status` | `product:update` | 上架 `ON_SALE` / 下架 `OFF_SALE` |
| DELETE | `/products/{id}` | `product:delete` | 删除 |

## 商品分类

商品表存分类名称，字典改名时自动同步刷商品表。

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/categories` | `product:read` | 分类列表，带各分类下的商品数 |
| POST | `/categories` | `product:update` | 新增分类，重名拒绝 |
| PUT | `/categories/{id}` | `product:update` | 改名，同步刷新引用旧名字的商品 |
| DELETE | `/categories/{id}` | `product:update` | 分类下还有商品时拒绝删除并提示条数 |

## 采购计划

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/plans` | `plan:read` | 分页，支持 `status`、`planDate`；采购员只看自己的 |
| GET | `/plans/{id}` | `plan:read` | 详情，带明细 |
| POST | `/plans` | `plan:create` | 新建草稿，明细传 `items: [{ productId, quantity }]` |
| PUT | `/plans/{id}` | `plan:update` | 修改，只有草稿能改，明细整体替换 |
| DELETE | `/plans/{id}` | `plan:delete` | 删除，只有草稿能删 |
| POST | `/plans/{id}/send` | `plan:send` | 发送，按供货商拆单，返回拆出的子单摘要 |

发送的返回：

```json
{
  "planId": 1,
  "planNo": "PP20261204001",
  "orderCount": 2,
  "totalAmount": 485.00,
  "orders": [
    { "id": 1, "orderNo": "SO20261204001", "supplierName": "鲜丰食品有限公司", "totalAmount": 325.00, "itemCount": 1 },
    { "id": 2, "orderNo": "SO20261204002", "supplierName": "绿源蔬菜基地", "totalAmount": 160.00, "itemCount": 1 }
  ]
}
```

## 子单

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/orders` | `order:read` | 分页，支持 `status`、`planNo`；数据范围按角色收敛 |
| GET | `/orders/{id}` | `order:read` | 详情，带明细 |
| POST | `/orders/{id}/confirm` | `order:confirm` | 接单，待接单 → 已接单 |
| POST | `/orders/{id}/reject` | `order:reject` | 驳回，待接单 → 已驳回 |
| POST | `/orders/{id}/deliver` | `order:deliver` | 送达，已接单 → 已送达 |
| POST | `/orders/{id}/receive` | `order:receive` | 收货，已送达 → 已收货，同时累加库存 |
| POST | `/orders/{id}/not-delivered` | `order:not-delivered` | 标记未送达，body 传 `reason`；供货商补货后可再次送达 |
| POST | `/orders/{id}/cancel` | `order:cancel` | 取消，采购员只能取消自己计划下的单 |
| POST | `/orders/{id}/reedit` | `order:cancel` | 驳回单重新编辑：明细放回当天草稿计划（同商品累加数量），原单作废，返回草稿计划 id |

状态流转规则见 [订单状态机](state-machine.md)。

## 月结与按日统计

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/settlements/monthly` | `settlement:view` | 参数 `month=yyyy-MM`，不传默认当月；供货商强制只看自家 |
| GET | `/settlements/daily` | `settlement:view` | 参数 `date=yyyy-MM-dd`，不传默认当天；口径与月结相同，按收货时间归日 |

返回：

```json
{
  "month": "2026-12",
  "orderCount": 1,
  "totalAmount": 325.00,
  "bySupplier": [
    { "supplierId": 1, "supplierName": "鲜丰食品有限公司", "orderCount": 1, "totalAmount": 325.00 }
  ],
  "byProduct": [
    { "productId": 1, "productName": "五花肉", "unit": "斤", "totalQuantity": 10.00, "totalAmount": 325.00, "orderCount": 1 }
  ]
}
```

口径：只统计状态为 `RECEIVED` 且 `received_at` 落在所选月份（或所选日期）的子单，区间左闭右开，不会跨月重复统计。

## 工作台

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/dashboard/summary` | 登录即可 | 首页概览：待办数量、近期单据、金额合计等；返回内容按当前登录人的角色和数据归属收敛 |
