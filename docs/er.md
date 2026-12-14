# 数据模型

12 张表，按职责分四组：权限、主数据、计划、订单。

## 关系图

```mermaid
erDiagram
    sys_user ||--o{ sys_user_role : ""
    sys_role ||--o{ sys_user_role : ""
    sys_role ||--o{ sys_role_permission : ""
    sys_permission ||--o{ sys_role_permission : ""

    supplier ||--o{ product : ""
    product_category ||--o{ product : "按分类名称关联"
    supplier ||--o{ sys_user : "供货商账号绑定"
    supplier ||--o{ purchase_order : ""

    sys_user ||--o{ purchase_plan : "purchaser_id"
    purchase_plan ||--o{ purchase_plan_item : ""
    product ||--o{ purchase_plan_item : ""

    purchase_plan ||--o{ purchase_order : "发送时拆单"
    purchase_order ||--o{ purchase_order_item : ""
    product ||--o{ purchase_order_item : ""
```

## 表清单

| 表 | 作用 | 要点 |
| --- | --- | --- |
| `sys_user` | 账号 | `username` 唯一；`password` 存 BCrypt 哈希；`status` 四态 PENDING/ACTIVE/DISABLED/REJECTED；`supplier_id` 供供货商账号绑定；`token_version` 用于退出登录后让旧 token 失效 |
| `sys_role` | 角色 | 三个内置角色 ADMIN / PURCHASER / SUPPLIER，`role_code` 唯一 |
| `sys_permission` | 权限 | 细到操作级，`perm_code` 唯一，按 `module` 分组，共 34 条 |
| `sys_user_role` | 用户角色 | 一个账号可挂多个角色，`(user_id, role_id)` 唯一 |
| `sys_role_permission` | 角色权限 | 改这里等于改角色能力，权限每次请求实时查库，改完立即生效 |
| `supplier` | 供货商 | `name` 唯一；停用（DISABLED）不影响历史单据 |
| `product` | 商品 | 归属一家供货商；`(supplier_id, name)` 唯一，不同供货商可同名；`price` 由供货商维护 |
| `product_category` | 商品分类字典 | 全局共用，`name` 唯一；商品表存分类名称，字典改名时同步刷商品表 |
| `purchase_plan` | 采购计划 | `plan_no` 唯一，规则 `PP` + 日期 + 三位流水；`purchaser_id` 决定谁能看；状态只有 DRAFT / SENT |
| `purchase_plan_item` | 计划明细 | 只存 `product_id` 和数量，名称价格展示时从商品表取 |
| `purchase_order` | 子单 | 一张计划拆成 N 张，一张只对一家供货商；`supplier_id` 由商品反查，不收前端传值；`received_at` 是月结的归月依据 |
| `purchase_order_item` | 子单明细 | 名称、单位、单价都是**发送那一刻的快照**，之后供货商改价不影响历史单 |

## 几个设计取舍

**收货商不建表。** 需求里收货方只有食堂一家，建表反而是多余的一层。

**计划明细不存价格。** 草稿可能放一两天，期间供货商调价，明细里存旧价会跟实际下单对不上。所以明细只记商品和数量，展示时实时读商品表，发送时再快照进子单。

**子单明细存快照。** 和上一条相反——单据一旦发出去就是承诺，单价必须固定，否则月结金额会随供货商改价而变化。

**`purchase_order` 不存 `purchaser_id`。** 采购员的范围过滤走 `plan_id` 关联 `purchase_plan.purchaser_id`，不加冗余字段，避免两份数据不一致。

## 拆单规则

发送计划时，把明细按 `product.supplier_id` 分组，每组生成一张 `purchase_order`：

- 子单状态起点 `PENDING_CONFIRM`
- 子单金额 = 该组明细 `unit_price × quantity` 之和
- 子单明细逐行复制商品当时的名称、单位、单价
- 整件事在一个事务里，任何一组失败全部回滚
