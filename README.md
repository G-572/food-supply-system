# 食品供货订单管理系统

食堂采购场景：采购员按天建采购计划，发送时按商品归属的供货商自动拆成子单，供货商接单送达，采购员收货，月底按供货商和商品统计累计金额。

后端 Spring Boot + MySQL，前端 Vue 3 + Element Plus，三种角色（管理员 / 采购员 / 供货商）各看各的数据。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Spring Boot 3.3、Spring Security、MyBatis-Plus 3.5、MySQL 8 |
| 认证 | JWT，退出登录把 `token_version` 加一，旧 token 立即失效 |
| 接口文档 | springdoc，启动后访问 `/swagger-ui.html` |
| 前端 | Vue 3、Vite、Element Plus、Pinia、Vue Router、axios |

## 功能清单

**认证与账号**

- 注册：供货商 / 采购员自助注册，提交后状态为待审核，管理员通过后才能登录
- 登录：JWT 签发，返回角色与权限码列表；绑定的供货商被停用时账号也无法登录
- 退出：`token_version` 自增，旧 token 下次请求直接 401，不维护黑名单
- 用户管理：管理员增删改查、审核注册申请、分配角色、启停账号

**基础数据**

- 供货商：增删改查，删除前检查是否被商品或账号占用；停用的供货商不能再接单、不能被下单
- 商品：增删改查，供货商只能维护自家商品、只能改自己的价格；支持上下架
- 商品分类：字典表统一维护，支持增删改，改名后自动同步到商品

**采购与订单**

- 采购计划：草稿增删改查，明细可选商品和数量，金额自动汇总
- 发送拆单：按明细里商品所属供货商分组，一次生成 N 张子单，明细快照当时的名称、单位、单价
- 子单流转：待接单 → 已接单 → 已送达 → 已收货；未送达的单可补交重新送达，驳回的单可作废或重新编辑回草稿
- 收货入库：确认收货时把明细数量累加回商品库存，和状态变更在同一个事务里
- 数据范围：供货商只看自己的单，采购员只看自己计划拆出的单，管理员看全部

**统计**

- 工作台：首页按角色展示待办和数据概览，供货商只看自家
- 月结：按月 / 按日统计已收货子单，输出总额、单数、按供货商 / 商品 / 分类汇总

## 运行环境

- JDK 21
- Maven 3.9+
- Node.js 18+（开发时用的是 22）
- MySQL 8

## 快速开始

### 1. 建库

```bash
mysql -uroot -p < db/schema.sql
mysql -uroot -p food_supply < db/data.sql
```

`schema.sql` 会先删表再建，只用于初始化。

### 2. 配置后端参数

数据库密码和 JWT 密钥放在 `application-local.yml` 里，这个文件不进仓库。复制一份模板出来（Windows 在 cmd 或 PowerShell 里用 `copy`，macOS 或 Git Bash 用 `cp`）：

```bash
cd backend/src/main/resources
copy application-local.yml.example application-local.yml
```

然后改 `spring.datasource.password` 和 `app.jwt.secret` 两项，secret 至少 32 字节。

### 3. 启动后端

```bash
cd backend
mvn spring-boot:run
```

启动后 `GET http://localhost:8080/api/health` 应返回 `status: UP`、`database: UP`。

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev
```

浏览器打开 http://localhost:5173 ，前端把 `/api` 代理到 8080。

### 5. 调接口

打开 http://localhost:8080/swagger-ui.html ，先调 `/api/auth/login` 拿 token，点右上角 Authorize 填进去，后面就能直接调受保护接口。

## 演示账号

| 账号 | 密码 | 角色 |
| --- | --- | --- |
| admin | admin123 | 管理员 |
| buyer01 | buyer123 | 采购员，张采购 |
| supplier01 | supplier123 | 供货商，鲜丰食品有限公司 |
| supplier02 | supplier123 | 供货商，绿源蔬菜基地 |

## 演示流程

一条完整链路，三个角色各走一段：

1. **采购员** `buyer01` 登录 → 采购计划 → 新建计划 → 选「五花肉」10 斤、「土豆」50 斤 → 保存草稿
2. 列表里点「发送」，确认后弹窗显示拆成两张子单：鲜丰 325.00、绿源 160.00
3. **供货商** `supplier01` 登录 → 子单 → 找到自己那张 → 接单 → 送达
4. **采购员** `buyer01` 登录 → 子单 → 收货 → 状态变「已收货」，五花肉库存加 10
5. 重复点收货会被拒绝：「订单当前状态是「已收货」，不能变更为「已收货」」
6. **月结**：选当月，能看到总额、单数、按供货商和按商品两张表；`supplier02` 登录只看得到自己那家

## 目录结构

```
backend/     Spring Boot 后端，按 module 分包
frontend/    Vue 3 前端
db/          建表脚本与种子数据
docs/        设计与说明文档
```

## 系统架构

后端按功能模块分包，每个模块内部是 controller → service → mapper 三层：

```
com.foodsupply
├── common/      统一返回、分页、业务异常
├── config/      安全配置、MyBatis-Plus 分页、接口文档
├── security/    JWT 签发与解析、过滤器、当前用户
└── module/
    ├── auth/        注册登录、退出
    ├── rbac/        用户、角色、权限
    ├── supplier/    供货商
    ├── product/     商品与分类字典
    ├── plan/        采购计划与拆单
    ├── order/       子单查询与状态流转
    ├── settlement/  月结与按日统计
    └── dashboard/   首页工作台
```

前端是单页应用，登录后进入带侧边栏的布局，菜单按权限码渲染：

```
frontend/src
├── api/        axios 封装，注入 token、统一处理返回结构和 401
├── layout/     侧边栏 + 顶栏布局
├── router/     路由与守卫
├── stores/     登录状态
└── views/      工作台、登录注册、计划、子单、月结，及商品/供货商/用户/角色管理页
```

权限不缓存在内存里，每次请求通过一条联表 SQL 实时读 `sys_role_permission`，保证改权限后立即生效。

### 登录与鉴权流程

```mermaid
sequenceDiagram
    participant U as 客户端
    participant C as AuthController
    participant S as AuthService
    participant F as JwtAuthenticationFilter
    participant DB as MySQL

    U->>C: POST /api/auth/login
    C->>S: login(username, password)
    S->>DB: 查 sys_user
    alt 账号非 ACTIVE
        S-->>U: 403 账号未通过审核
    else 密码匹配
        S->>DB: 查权限码
        S-->>U: token（内含 userId 与 token_version）
    end

    U->>F: 带 Bearer token 访问 /api/**
    F->>DB: 查 token_version 是否一致
    alt 不一致或解析失败
        F-->>U: 401
    else 一致
        F->>DB: 查权限码
        F->>C: 放行，注入当前用户
        C-->>U: 业务数据 / 403 无权限
    end
```

退出登录把 `token_version` 加一，旧 token 里的版本号对不上，下一次请求直接 401，不需要维护黑名单。

## 数据库设计

12 张表：5 张权限表（用户、角色、权限、两张关联表）、供货商、商品、商品分类字典、采购计划、计划明细、子单、子单明细。

子单明细里的商品名称、单位、单价是发送时刻的快照，商品后来改名或调价不影响历史单据。字段说明见 [数据模型](docs/er.md)。

## 权限设计

操作级权限码，共 34 个，按模块前缀划分（`plan:read`、`order:receive`、`settlement:view` 等）。接口上用 `@PreAuthorize` 校验，数据范围在 Service 层按角色收敛。完整矩阵见 [权限矩阵](docs/rbac.md)。

## 接口说明

统一前缀 `/api`，统一返回 `{ code, message, data }`，分页返回 `{ total, pageNum, pageSize, records }`。完整参数和示例见 Swagger。

| 模块 | 主要接口 |
| --- | --- |
| 认证 | `POST /auth/register`、`POST /auth/login`、`POST /auth/logout`、`GET /auth/me` |
| 用户 | `GET/POST /users`、`PUT/DELETE /users/{id}`、`POST /users/{id}/audit`、`PUT /users/{id}/roles` |
| 供货商 | `GET/POST /suppliers`、`PUT/DELETE /suppliers/{id}` |
| 商品 | `GET/POST /products`、`PUT/DELETE /products/{id}`、`PATCH /products/{id}/status` |
| 分类 | `GET/POST /categories`、`PUT/DELETE /categories/{id}` |
| 计划 | `GET/POST /plans`、`PUT/DELETE /plans/{id}`、`POST /plans/{id}/send` |
| 子单 | `GET /orders`、`GET /orders/{id}`、`POST /orders/{id}/{confirm,reject,deliver,receive,not-delivered,cancel,reedit}` |
| 月结 | `GET /settlements/monthly?month=yyyy-MM`、`GET /settlements/daily?date=yyyy-MM-dd` |
| 工作台 | `GET /dashboard/summary` |

## 测试说明

```bash
cd backend
mvn test        # 跑全部用例
mvn verify      # 跑用例并检查覆盖率门槛
```

- 用例数量：**144 个**，覆盖认证、RBAC、供货商、商品、分类字典、计划拆单、订单状态机、收货入库、月结、工作台
- Service 层行覆盖率 **90%** 左右，`mvn verify` 会检查每个 service 包不低于 60%，不达标直接构建失败
- 覆盖率报告生成在 `backend/target/site/jacoco/index.html`，用浏览器打开

![JaCoCo 覆盖率报告](docs/images/coverage.png)

上图是最近一次全量测试的结果，总行覆盖 89%，各 service 包在 74%–100% 之间，都高于 60% 的门槛。

## 分工

本项目为 1 人独立完成，各环节的工作内容如下：

| 环节 | 内容 | 主要产出 |
| --- | --- | --- |
| 需求分析 | 读任务书，梳理下单流程与三种角色的权限边界 | 业务流程说明、状态机 |
| 数据库设计 | 12 张表的设计、外键与索引 | `db/schema.sql`、`db/data.sql` |
| 后端开发 | 认证、RBAC、供货商、商品、采购计划与拆单、订单流转、月结、工作台 | `backend/` |
| 前端开发 | 登录注册、工作台、计划、子单、月结、管理页面与权限菜单 | `frontend/` |
| 测试 | 接口集成测试与边界场景 | 144 个用例，Service 层覆盖率 90% |
| 文档 | 数据模型、权限矩阵、运行说明、AI 使用记录 | `docs/` |

## 第三方代码声明

项目使用以下开源组件，全部通过 Maven 或 npm 引入，未修改其源码，也没有直接复制第三方代码片段：

| 组件 | 版本 | 许可证 | 用途 |
| --- | --- | --- | --- |
| Spring Boot | 3.3.5 | Apache 2.0 | 应用框架、Web、依赖注入 |
| Spring Security | 随 Boot | Apache 2.0 | 认证与接口鉴权 |
| MyBatis-Plus | 3.5.9 | Apache 2.0 | ORM 与分页 |
| JJWT | 0.12.6 | Apache 2.0 | JWT 签发与解析 |
| springdoc-openapi | 2.6.0 | Apache 2.0 | Swagger 接口文档 |
| MySQL Connector/J | 随 Boot | GPL v2 + 类路径例外 | 数据库驱动 |
| Lombok | 随 Boot | MIT | 减少样板代码 |
| JaCoCo | 0.8.12 | EPL 2.0 | 测试覆盖率 |
| Vue | 3.5 | MIT | 前端框架 |
| Vue Router | 4.5 | MIT | 前端路由 |
| Pinia | 2.3 | MIT | 前端状态管理 |
| Element Plus | 2.9 | MIT | 前端组件库 |
| axios | 1.7 | MIT | HTTP 请求 |
| Vite | 6.0 | MIT | 前端构建 |

业务代码、数据库脚本、页面结构均为本人编写，AI 参与范围见 [AI 使用说明](docs/prompts.md)。

## 相关文档

- [数据模型](docs/er.md)
- [权限矩阵](docs/rbac.md)
- [订单状态机](docs/state-machine.md)
- [接口说明](docs/api.md)
- [任务书验收对照](docs/requirements-checklist.md)
- [AI 使用说明与核心 Prompt](docs/prompts.md)

## 进度

已完成：认证与权限、用户与角色管理、供货商、商品与分类字典、采购计划与拆单、订单状态流转（含驳回重编辑与未送达补交）、月结与按日统计、工作台、前端全部页面、测试收口。

后续迭代：导出 Excel、库存预警。
