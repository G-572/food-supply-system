# 任务书验收对照

逐条对照期末任务书的要求，标注实现位置和验证方式。状态说明：✅ 已完成并验证，🟡 已完成待最终验收。

## 一、认证

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| 注册：用户名唯一 | `AuthService.register` 先查重，冲突返回 409 | 同名再注册一次 | ✅ |
| 注册：密码强度 | `RegisterRequest` 正则：至少 6 位、含字母和数字 | 传纯数字密码返回 400 | ✅ |
| 注册：待审核 | 注册落 `PENDING`，登录时非 ACTIVE 返回 403 | 注册后直接登录 | ✅ |
| 登录：JWT 签发 | `JwtTokenProvider`，token 内含 userId 和 token_version | 登录返回 token | ✅ |
| 退出：旧 token 失效 | 退出时 `token_version + 1`，过滤器比对版本号 | 退出后用旧 token 请求，返回 401 | ✅ |
| 密码存储：BCrypt | `BCryptPasswordEncoder`，种子数据也是密文 | 数据库里看不到明文 | ✅ |
| 失败提示统一 | 用户不存在和密码错误都返回「用户名或密码错误」 | 两种错误提示一致 | ✅ |

## 二、权限

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| 5 张权限表 | `sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission` | `db/schema.sql` | ✅ |
| 3 种角色 | ADMIN / PURCHASER / SUPPLIER | `db/data.sql` | ✅ |
| 操作级权限 | 34 个权限码，按模块前缀划分 | `GET /permissions` | ✅ |
| 接口级校验 | 所有业务接口 `@PreAuthorize("hasAuthority('xxx')")` | 无权限码调用返回 403 | ✅ |
| 权限即时生效 | 每次请求实时联表查 `sys_role_permission`，不缓存 | 改角色权限后立即生效 | ✅ |
| 数据归属校验 | 供货商只看自家商品和子单，采购员只看自己计划 | `supplier01` 查不到别家的单 | ✅ |
| `/auth/me` | 返回当前用户、角色、权限码 | 带 token 调用 | ✅ |
| 管理员唯一 | 接口不能创建 ADMIN 角色，删除时检查最后一个管理员 | 建 ADMIN 账号返回 400 | ✅ |

## 三、业务

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| 供货商维护自己商品单价 | `ProductService` 校验 `supplier_id`，供货商只能改自家商品 | `supplier01` 改别家商品返回 403 | ✅ |
| 计划 → 自动拆单 | `PlanService.send` 按 `product.supplier_id` 分组，事务内生成子单 | 一张计划拆出 2 张子单 | ✅ |
| 接单 / 驳回 / 送达 / 收货 / 未送达 | `OrderService` 六个动作，白名单控制流转 | 完整链路跑通 | ✅ |
| 非法跳转被拒 | `assertCanMove`，非法返回 409 | 已收货再收货返回 409 | ✅ |
| 收货入库累加库存 | `ProductMapper.increaseStock`，与状态变更同事务 | 库存 120 → 130 | ✅ |
| 月结三方权限不同 | 供货商强制 `supplier_id = 自己`，采购员和管理员看全部 | `supplier02` 只看到 0 单 | ✅ |
| 前端三角色可点通 | Vue 3 + Element Plus，菜单按权限码渲染 | 三种账号登录走一遍 | ✅ |

## 四、数据库

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| 12 张表 | 5 张权限表 + 供货商、商品、商品分类字典、采购计划、计划明细、子单、子单明细 | `db/schema.sql` | ✅ |
| 一键建库 | `schema.sql` + `data.sql` 两条命令 | 新克隆后实测 | 🟡 |
| 每角色演示账号 | admin / buyer01 / supplier01 / supplier02 | README 演示账号表 | ✅ |
| 无明文密钥 | `application-local.yml` 被 gitignore，仓库只有 `.example` | `git ls-files` 检查 | ✅ |

## 五、测试

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| ≥20 个有效测试 | 144 个用例，覆盖认证、RBAC、供货商、商品、计划、订单、月结、工作台 | `mvn test` | ✅ |
| Service 层覆盖 ≥60% | 实测 90% 左右 | `mvn verify` | ✅ |
| ≥3 个 Controller 测试 | Plan、Product、Role、Supplier、User 共 5 个 | `src/test/java/.../module` | ✅ |
| 一条命令跑全部 | `mvn test` | 实测 144 通过 | ✅ |
| 覆盖率门槛 | JaCoCo check，Service 包低于 60% 构建失败 | 故意调高阈值验证过会失败 | ✅ |

## 六、提交与仓库

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| ≥30 次提交 | 60 条（54 条普通提交 + 6 个合并提交，其中 5 个 PR 合并） | `git rev-list --count main` | ✅ |
| 提交跨 ≥3 周 | W47–W50 共 4 个自然周（11-24 至 12-14） | `git log` 按周统计 | ✅ |
| 最后 48 小时 ≤50% | 提交分散在两周多，最后两天占比很低 | 按时间统计 | ✅ |
| 使用功能分支 | `feature/settlement`、`fix/test-gaps`、`feature/frontend-scaffold`、`fix/receive-idempotent`，均走 PR 合并 | `git branch -a`、PR 列表 | ✅ |
| `.gitignore` 生效 | 排除 `application-local.yml`、`target/`、`node_modules/`、`dist/` | `git status` | ✅ |
| 仓库无密钥 | 仓库内只有 `.example` 占位 | `git grep` 检查密码字段 | ✅ |

## 七、文档

| 要求 | 实现 | 验证 | 状态 |
| --- | --- | --- | --- |
| README 齐全 | 技术栈、功能清单、运行步骤、演示账号、演示流程、架构、数据库、权限、接口、测试、分工、进度 | `README.md` | ✅ |
| AI 使用说明与核心 Prompt | 按模块记录对话轮次和约束 | `docs/prompts.md` | ✅ |
| 设计文档 | 数据模型、权限矩阵、状态机、接口说明 | `docs/` | ✅ |
| 新克隆 15 分钟内跑起来 | 按 README 从零执行并计时 | 空目录实测 | 🟡 |

## 八、待办（后续迭代）

以下不在任务书硬指标内，属于自查发现的问题：

1. 并发收货的自动化用例（条件更新修复已上线，并发场景用例待补）
2. `plan:cancel` 权限码有种子无接口，需补接口或删除
3. 导出 Excel、库存预警等附加功能
