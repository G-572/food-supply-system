# 食品供货订单管理系统

食堂采购场景：采购员按天建采购计划，发送时按商品归属的供货商自动拆成子单，供货商接单送达，采购员收货，月底按供货商和商品统计累计金额。

## 技术栈

- 后端 Spring Boot 3.3 + Spring Security + MyBatis-Plus + MySQL 8
- 认证用 JWT，退出登录把 `token_version` 加一，旧 token 立刻失效
- 接口文档用 springdoc，启动后访问 `/swagger-ui.html`

前端还没开始。

## 跑起来

### 1. 建库

```bash
mysql -uroot -p < db/schema.sql
mysql -uroot -p food_supply < db/data.sql
```

`schema.sql` 会先删表再建，只用于初始化。

### 2. 配置本地参数

数据库密码和 JWT 密钥放在 `application-local.yml` 里，这个文件不进仓库。复制一份模板出来：

```bash
cd backend/src/main/resources
cp application-local.yml.example application-local.yml
```

然后改 `spring.datasource.password` 和 `app.jwt.secret` 两项。secret 至少 32 字节。

### 3. 启动

```bash
cd backend
mvn spring-boot:run
```

### 4. 调接口

打开 http://localhost:8080/swagger-ui.html

先调 `/api/auth/login` 拿 token，点右上角 Authorize 填进去，后面就能直接调受保护接口。

## 演示账号

| 账号 | 密码 | 角色 |
| --- | --- | --- |
| admin | admin123 | 管理员 |
| buyer01 | buyer123 | 采购员 |
| supplier01 | supplier123 | 供货商，鲜丰食品有限公司 |
| supplier02 | supplier123 | 供货商，绿源蔬菜基地 |

## 目录

```
backend/     Spring Boot 后端，按 module 分包
db/          建表脚本与种子数据
docs/        设计与说明文档
```

## 文档

- [数据模型](docs/er.md)
- [权限矩阵](docs/rbac.md)

## 进度

已完成：认证与权限、用户与角色管理、供货商、商品、采购计划与拆单。
待完成：订单状态流转、月结统计、前端页面、测试收口。
