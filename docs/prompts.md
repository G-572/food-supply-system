# AI 使用说明与核心 Prompt

## 使用的工具与范围

开发过程中使用 **WorkBuddy** 辅助，主要集中在三类场景：

- **样板代码**：DTO、VO、Mapper 接口这类结构重复的部分
- **查错**：编译不过、启动报错、SQL 写了不生效
- **局部实现**：某个方法卡住了，问怎么写，而不是让 AI 从零建一个模块

业务流程、表结构、权限矩阵、状态机规则都是本人先想清楚，再让 AI 落成代码，然后自己改。

| 模块 | AI 参与程度 | 说明 |
| --- | --- | --- |
| 数据库设计 | 低 | 12 张表由本人设计，外键、索引和漏掉的计划明细表由 AI 协助排查 |
| 认证与 JWT | 中 | 签发解析参考了 AI 的写法，退出方案和过滤器挂载方式本人确定 |
| RBAC 权限校验 | 中 | 权限模型、权限码划分由本人设计，查询语句和接口在 AI 协助下完成，本人做了逐行核对 |
| 供货商与商品 | 中 | CRUD 骨架由 AI 生成，归属校验逻辑本人手写 |
| 采购计划与拆单 | 中 | 分组规则、快照策略、事务边界由本人确定，代码在 AI 协助下落成 |
| 订单状态流转 | 中 | 状态白名单由本人枚举，接口和测试在白名单约束下补全 |
| 测试用例 | 中 | 场景由本人列，用例代码按清单生成，断言本人逐条核对并补充边界场景 |
| 前端页面 | 中 | 页面结构和交互由本人设计，axios 封装、表单校验在 AI 协助下完成 |

以下按模块记录提出问题和约束的几轮对话，以及对应的代码文件。

---

## 一、数据库设计

**Prompt 1**

> 表我自己画了一版，权限那套是用户、角色、权限、两张关联表。
> 业务这边是供货商、商品、采购计划、子单、子单明细。
> 你帮我看下外键和索引有没有问题，特别是删除的时候会不会报错。

**Prompt 2**

> 计划明细表我最初没建，后来发现草稿状态的计划没地方存"要买什么"。
> 补了一张以后又纠结：明细里要不要把商品名称和单价也存一份。
> 存了显示方便，但是草稿放一两天以后价格变了会不一致。你觉得哪种合适。

**涉及的文件**

- `db/schema.sql`
- `db/data.sql`

**本人完成**

- 12 张表的字段、外键、唯一索引全部自己设计
- 计划明细表是本人补的：`purchase_plan_item(id, plan_id, product_id, quantity)`，只存 id 和数量，名称价格显示时去商品表取
- 种子数据的关联用 `INSERT ... SELECT` 按业务码关联，不写死自增 id，重跑不会错位

---

## 二、认证与登录

**Prompt 1**

> 登录我想用 JWT，jjwt 那个库。签发和解析我自己写了，现在卡在过滤器上：
> 我想每个请求解析 token 然后塞进 SecurityContext，这个过滤器怎么挂到 Spring Security 的链上。

**Prompt 2**

> 退出登录我想让旧 token 立刻失效，但不想装 Redis，本机环境也不方便。
> 我自己想的办法是用户表加一个 token_version，退出的时候加一，
> 过滤器每次比对 token 里的版本号和数据库里的值，不一样就拒绝。
> 这样可行吗，有没有什么漏洞。

**Prompt 3**

> 密码用 BCrypt 存。供货商注册的时候要选自己属于哪家供货商，
> 这个怎么在注册接口里校验，我怕随便填一个不存在的 id。

**涉及的文件**

- `backend/src/main/java/com/foodsupply/security/JwtTokenProvider.java`
- `backend/src/main/java/com/foodsupply/security/JwtAuthenticationFilter.java`
- `backend/src/main/java/com/foodsupply/module/auth/service/AuthService.java`
- `backend/src/main/java/com/foodsupply/config/SecurityConfig.java`

**本人完成**

- `token_version` 方案由本人提出，AI 只帮忙确认了没有明显漏洞
- 过滤器原本按 AI 给的方式打成了 `@Component`，结果每个请求过两次过滤器链、token 解析两遍。本人查了半天，改成手动 `new` 出来再 `addFilterBefore`
- 过滤器里抛的 401/403 走不到全局异常处理器，返回格式和普通接口对不上，本人在 `SecurityConfig` 里用 ObjectMapper 手写了响应体
- JWT 密钥抽到 `application-local.yml`，仓库只留 example

---

## 三、RBAC 权限校验

**Prompt 1**

> 权限我想做到操作级，比如能单独控制"查看用户"和"删除用户"，
> 不要只是"管理员能进后台"这种粗的。
> 权限码我自己按模块分好了，比如 `user:list`、`user:delete`、`order:confirm`。
> 现在想知道：接口上用什么注解卡，能不能每个接口一行。

**Prompt 2**

> 有个取舍我不太确定。权限我说了不存缓存，每次请求都查库，
> 这样改完权限立刻生效。但是不是每次请求都要多查一次，会不会太慢。
> 我这个系统用户最多几十个，你觉得能接受吗。

**Prompt 3**

> 管理员只能有一个。注册和新建账号的接口都不能让人建出 ADMIN，
> 审核的时候也只能在采购员和供货商之间选。这个限制加在哪里比较合适。

**涉及的文件**

- `backend/src/main/java/com/foodsupply/module/rbac/mapper/SysUserMapper.java`
- `backend/src/main/java/com/foodsupply/module/rbac/service/UserService.java`
- `backend/src/main/java/com/foodsupply/security/CurrentUser.java`

**本人完成**

- 34 条权限码的划分（按 user / role / permission / supplier / product / plan / order / settlement 八个模块）和三个角色的分配矩阵全部自己定
- 决定不做权限缓存：用户量小，实时查才能做到改完立刻生效，也符合不引 Redis 的约束
- 写了"不能停用自己""不能删掉最后一个管理员"两条保护，AI 初版都没有
- 权限查询用一条联表 SQL 解决，不走"先查角色再逐个查权限"

---

## 四、供货商与商品

**Prompt 1**

> 供货商要增删改查，按名字搜索。我想在删除的时候检查一下，
> 如果这个供货商还有商品或者还有账号绑着，就不让删，提示改成停用。
> 这个检查是查两张表分别 count 一下吗。

**Prompt 2**

> 商品这块有个安全问题我比较担心。供货商登录以后只能改自己的商品，
> 但接口里商品 id 是前端传的，他要是传别人家的 id 怎么办。
> 这个校验应该放在哪一层，Controller 的参数校验能拦住吗。

**Prompt 3**

> 还有新增的时候，供货商 id 是前端传还是从登录信息里取。
> 我想的是供货商自己新增就直接用登录账号绑定的那家，传什么都不信；
> 管理员新增才允许指定。这样逻辑会不会太绕。

**涉及的文件**

- `backend/src/main/java/com/foodsupply/module/supplier/service/SupplierService.java`
- `backend/src/main/java/com/foodsupply/module/product/service/ProductService.java`
- `backend/src/main/java/com/foodsupply/module/product/controller/ProductController.java`

**本人完成**

- 归属校验统一收在一个 `requireOwned()` 里：查不到 404，不是自家的 403。没放在参数校验上，因为参数能伪造
- 供货商新增商品时请求里的 `supplierId` 直接忽略；列表查询时传别家的 id 也被强制覆盖成自己的
- 商品删除前查 `purchase_order_item` 有没有引用，有就拒绝并提示"可以改成下架"
- 供货商删除的占用检查用原生 SQL 直接 count，不引入 product 模块的实体，两个模块保持解耦

---

## 五、采购计划与拆单

**Prompt 1**

> 拆单的分组逻辑我想清楚了：拿明细里的每个商品查它的 supplier_id，
> 按这个分组，一组生成一张子单。
> 现在想确认两件事：一是这个过程要不要包在一个事务里，
> 二是子单的 supplier_id 我就不让前端传了，从商品反查，这样对吧。

**Prompt 2**

> 金额计算有个细节。子单的总额是这一组的单价乘数量加起来，
> 但是子单要先插入拿到 id 才能插明细，那总额是不是得等明细插完再 update 回去。
> 有没有更简单的写法。

**Prompt 3**

> 还有个情况：拆到一半发现某个商品已经下架了怎么办。
> 我是想在拆之前先把所有商品查一遍，有下架的整单拒绝，一张子单都不生成。
> 这样是不是比拆到一半报错干净。

**涉及的文件**

- `backend/src/main/java/com/foodsupply/module/plan/service/PlanService.java`
- `backend/src/main/java/com/foodsupply/module/order/entity/PurchaseOrder.java`
- `backend/src/main/java/com/foodsupply/module/plan/vo/SendResultVO.java`

**本人完成**

- 拆单规则、快照策略（名称/单位/单价取发送那一刻的值）、事务边界全部自己确定
- "先全量校验商品再拆"这个顺序是本人要求的，避免拆到一半失败留下半套数据
- 计划只有 `DRAFT` 能改能删，`SENT` 之后一律 409，这条 AI 初版没加
- 计划编号 `PP` + 日期 + 三位流水，按当天最大流水 +1（删掉草稿后也不会撞号）
- 拆出来的子单顺序用 `LinkedHashMap` 保住了明细顺序，前端展示时不会乱

---

## 六、订单状态流转与库存

**Prompt 1**

> 子单状态我自己列了一张表：
>
> - 待确认 → 已接单 / 已驳回 / 已取消
> - 已接单 → 已送达 / 已取消
> - 已送达 → 已收货 / 未送达
> - 已收货、已取消 是终态（一开始把已驳回、未送达也当终态，后来改成还能继续走：驳回单可作废或放回草稿重新编辑，未送达可补交）
>
> 我想把这个规则放在一个地方，不要在六个动作接口里各写一遍 if。
> 加一个新状态的时候只改一处。用什么结构写比较好。

**Prompt 2**

> 收货的时候要把数量加到商品库存。我担心两件事：
> 一个是两个人同时收货会不会把库存算错，另一个是同一张单收两次会不会加两遍。

**Prompt 3**

> 未送达要填原因，这个之后要拿去跟供货商对账。
> 校验怎么写，我怕用户只打几个空格也能提交。

**涉及的文件**

- `backend/src/main/java/com/foodsupply/module/order/enums/OrderStatus.java`
- `backend/src/main/java/com/foodsupply/module/order/service/OrderService.java`
- `backend/src/main/java/com/foodsupply/module/product/mapper/ProductMapper.java`

**本人完成**

- 状态白名单（七个状态、九条合法流转）由本人枚举并手写成 `Map<OrderStatus, Set<OrderStatus>>`
- 越权校验和状态校验分开成两个方法：`requireOwnOrder` 管"是不是你的单"，`assertCanMove` 管"这步能不能走"，混在一起出错时分不清是哪一类
- 库存累加坚持用 `UPDATE product SET stock_quantity = stock_quantity + ?`，不用先查再写
- 收货的库存累加和状态变更放在同一个事务里
- 未送达原因在 `@NotBlank` 之外又 trim 了一次，防止纯空格

---

## 七、前端页面

**Prompt 1**

> 登录以后 token 存哪，刷新页面怎么恢复登录状态。
> 我想把 token 和用户信息（含权限码）都放 localStorage，Pinia 里也存一份。
> 路由守卫里判断有没有 token，没有就跳登录，这样可行吗。

**Prompt 2**

> 侧边栏菜单想按权限码显示，供货商登录看不到「采购计划」。
> 我是把菜单写成配置数组、每项带一个 permission 再过滤，
> 还是直接读路由表里的 meta？

**Prompt 3**

> 子单列表上要放接单、驳回、送达、收货这些按钮。
> 不同状态能点的动作不一样，不同角色能点的也不一样。
> 我本来想在模板里写一堆 v-if，太乱了，有没有更清爽的写法。

**涉及的文件**

- `frontend/src/stores/auth.js`
- `frontend/src/router/index.js`
- `frontend/src/layout/MainLayout.vue`
- `frontend/src/views/OrderListView.vue`

**本人完成**

- 登录返回里直接带权限码列表，不再单独请求 `/auth/me`，省一次往返
- 菜单项按 `permission` 过滤，和路由 `meta` 里的权限码保持一致
- 子单动作写成 `ACTIONS` 配置表（权限码 + 允许状态），渲染前过滤，模板里不堆 `v-if`
- 401 统一清 token 并跳登录；登录页自身的 401 不跳转，只弹提示
- 数据范围不在前端过滤，完全交给后端，前端自己再筛容易和后端规则打架

---

## 本人承担的技术判断

下面几处是 AI 给过方案、本人否掉或改掉的：

| 问题 | AI 的建议 | 实际做法 | 理由 |
| --- | --- | --- | --- |
| 退出登录让旧 token 失效 | 引入 Redis 存 token 黑名单 | `token_version` 加一，每次请求比对 | 本机没有 Redis，为这一件事引中间件不值当 |
| 权限是否缓存 | 加缓存减少查库 | 每次请求实时查 | 用户几十个，实时查才能"改完立刻生效" |
| 采购员查自己的子单 | 给 `purchase_order` 加冗余 `purchaser_id` | 先查自己的计划 id 再 `in` 过滤 | 冗余字段要两份数据同步，容易不一致 |
| 计划明细是否存价格 | 存一份便于展示 | 只存商品 id 和数量 | 草稿放一两天，存旧价会跟下单价对不上 |
| 订单状态判断 | 每个接口写 if 校验 | 枚举 + 白名单 map | 加状态只改一处，不会漏改某个接口 |
| 库存累加 | 先查库存再 set | `UPDATE ... SET x = x + ?` | 并发下先查再写会丢更新 |

---

## 测试

场景清单由本人整理，用例代码按清单生成后由本人逐条核对断言，并补充了越权和边界场景：

| 类型 | 例子 |
| --- | --- |
| 越权 | 供货商改别家商品、供货商接别家单、采购员取消别人的计划 |
| 状态机 | 未接单直接送达、重复收货、收货后再标记未送达 |
| 数据一致性 | 重复收货后库存不变、发送计划后不可再改 |
| 认证 | 退出后旧 token 401、待审核账号登录 403 |

运行方式见 README。覆盖率报告由 JaCoCo 生成，输出在 `backend/target/site/jacoco/index.html`，统计范围限定在 Service 层。
