# 基于 Spring Boot 的高校餐厅食品留样管理系统

面向高校多餐厅、多窗口场景的食品留样合规闭环系统。核心主线：**菜谱驱动应留清单 → 一物一码现场留证 → 专柜温控自动采集 → 到期双人销毁 → 一码全链追溯**。

## 目录结构

```
campus-food-sample/
├── backend/          Spring Boot 3.3 后端（Java 17+，已验证 JDK 21）
│   └── src/main/java/com/campus/sample/
│       ├── compliance/   HashChainService（SHA-256 哈希链存证）
│       ├── config/       Security / JWT / WebSocket / Quartz / 水印 / 演示数据初始化
│       ├── controller/   REST 接口
│       ├── domain/       entity / dto / vo / enums
│       ├── iot/          温湿度设备模拟上报
│       ├── job/          Quartz 缺留巡检与到期扫描
│       ├── mapper/       MyBatis-Plus Mapper
│       ├── security/     JWT 过滤器与用户主体
│       └── service/      留样、应留、告警、温控、看板、报表与文件存储
├── frontend/         Vue 3 + Element Plus + ECharts（桌面管理端 + 移动 H5）
│   └── src/views/        桌面页面与 mobile/ 移动页面
├── sql/              schema.sql（17 张表，MySQL 8）+ data.sql（基础档案与合规规则）+ reset.sql（重置演示库）
├── docs/             部署文档.md、演示脚本与测试脚本
└── start-local.sh    一键启动脚本（后端 + 前端）
```

## 快速启动（本地部署：本地 MySQL + Spring Boot + Vue3）

环境要求：**JDK 17+、Maven 3.8+、Node 18+、本地 MySQL 8**（详见 [docs/部署文档.md](docs/部署文档.md)）。

1. 在本地 MySQL 中创建数据库与账号（只需执行一次）：

```sql
CREATE DATABASE IF NOT EXISTS food_sample DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE USER IF NOT EXISTS 'food_sample'@'%' IDENTIFIED BY 'food_sample123';
GRANT ALL PRIVILEGES ON food_sample.* TO 'food_sample'@'%';
FLUSH PRIVILEGES;
```

2. 启动后端与前端（任选其一）：

```bash
./start-local.sh
```

或在两个终端分别执行：

```bash
cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=local
cd frontend && npm install && npm run dev
```

- 后端：http://127.0.0.1:8080 ，接口文档：http://127.0.0.1:8080/swagger-ui.html
- 前端：http://127.0.0.1:5180 （桌面管理端）；手机或窄屏访问 `/m/home` 进入移动 H5
- 数据库：**本地 MySQL 8**，默认连接 `localhost:3306/food_sample`（账号 `food_sample / food_sample123`，可用环境变量 `MYSQL_HOST/PORT/DB/USER/PASSWORD` 覆盖）；数据持久化，重启不清空。
- 首次启动自动建表并导入种子数据（`sql/schema.sql`、`sql/data.sql`）；需要恢复初始演示数据时执行 `sql/reset.sql` 并重启后端。
- 留证图片保存在 `backend/data/evidence/`；温湿度由内置模拟器每 8 秒上报（每 25 轮注入一次 9.4℃ 超温），无需 Redis / MinIO / MQTT 等中间件。

## 部署方式（仅本地部署）

本项目只提供**本地部署**（不使用 Docker）。完整步骤、配置项、Nginx 托管、验证与排障见 **[docs/部署文档.md](docs/部署文档.md)**。

## Android 手机真机访问移动工作台

移动 H5 本来就是面向手机浏览器设计的，只需让开发服务器监听局域网地址（已将 `dev` 脚本改为 `--host 0.0.0.0`）：

1. 手机与电脑连接**同一 Wi-Fi / 局域网**；
2. 手机浏览器打开 `http://<电脑局域网IP>:5180/m/home`（当前机器为 `http://192.168.0.151:5180/m/home`）；
3. 若打不开，检查 Windows 防火墙是否放行 5180 端口；
4. 登录后在底部 Tab 可切换「工作台 / 应留 / 登记 / 销毁 / 审批」，拍照使用 `<input capture="environment">` 调起 Android 系统相机，HTTP 下亦可用。

说明：前端请求 `/api` 由电脑上的 Vite 代理转发到本机 8080，手机不需要直接访问后端端口。若后续要接入浏览器内摄像头扫码（`getUserMedia` / `BarcodeDetector`），Android Chrome 要求 HTTPS，届时可部署到配有 HTTPS 的服务器，或用内网穿透 / 自签证书。开发期监听 `0.0.0.0` 仅限局域网演示，生产环境应通过 Nginx + HTTPS 对外提供。

## 端口与「两个端」的关系

- 本项目**已经有两个端口**：前端 5180、后端 8080（前后端分离）。桌面管理端与移动 H5 是同一前端应用的两个路由前缀（`/` 与 `/m`），共用一套鉴权与 API 层，由 5180 统一提供，这是「单域多入口」的标准做法，并非错误。
- 端口隔离的是**服务端进程**，不是客户端形态。生产部署时通常由 Nginx 80/443 统一入口，`/api` 反向代理到后端 8080；也可拆成 `admin.xxx` 与 `m.xxx` 两个子域名指向同一服务，是否需要拆分取决于部署与独立发版需求。

## 演示账号

| 账号 | 密码 | 角色 | 所属餐厅 | 可操作范围 |
|---|---|---|---|---|
| admin | admin123 | 系统管理员 | 全局 | 全部功能：人员角色与合规规则等系统配置、全量基础档案维护、存证审计、台账导出 |
| inspector | 123456 | 监管只读 | 全局 | 仅查看看板、留样、温控、追溯、存证审计、基础档案与导出台账，所有写操作后端拦截 |
| manager | 123456 | 餐厅经理 | 西西里餐厅 | 本餐厅：菜谱与固定菜品池、窗口/专柜/格位/菜品档案、留样登记、补录审批、双人销毁、告警处置；不可管人员与合规规则 |
| safety | 123456 | 食品安全员 | 西西里餐厅 | 本餐厅：留样登记、补录审批、双人销毁、告警处置；菜谱与档案只读 |
| sampler | 123456 | 留样员（王秀兰） | 西西里餐厅 | 本餐厅：现场留样登记、补录申请、双人销毁；不可审批、不可处置告警、不可改菜谱与档案 |
| sampler2 | 123456 | 留样员（陈志强） | 西西里餐厅 | 可与 sampler 配合演示双人销毁 |
| manager2 | 123456 | 餐厅经理 | 枫林餐厅 | 同 manager，仅枫林餐厅数据 |
| safety2 | 123456 | 食品安全员 | 枫林餐厅 | 同 safety，仅枫林餐厅数据 |
| sampler3 | 123456 | 留样员（赵丽） | 枫林餐厅 | 同 sampler，仅枫林餐厅数据 |
| sampler4 | 123456 | 留样员（孙伟） | 枫林餐厅 | 可与 sampler3 配合演示双人销毁 |
| manager3 | 123456 | 餐厅经理 | 东湖畔餐厅 | 同 manager，仅东湖畔餐厅数据 |
| safety3 | 123456 | 食品安全员 | 东湖畔餐厅 | 同 safety，仅东湖畔餐厅数据 |
| sampler5 | 123456 | 留样员（郑艳） | 东湖畔餐厅 | 同 sampler，仅东湖畔餐厅数据 |
| sampler6 | 123456 | 留样员（黄磊） | 东湖畔餐厅 | 可与 sampler5 配合演示双人销毁 |

**权限与数据范围说明：**

- **角色能力**：登录页「角色权限矩阵」展示完整权限表（来自后端 `/api/meta/permissions`），后端在各服务与接口中独立执行角色校验，前端仅隐藏无权限入口。
- **餐厅数据隔离**：餐厅角色（MANAGER / SAFETY / SAMPLER）必须绑定一家餐厅；登录后接口按 `scopeCanteenId()` 过滤，跨餐厅读取/写入统一返回 403「无权访问其他餐厅的业务数据」。
- **人员配比**：每个餐厅同一时刻仅允许 1 名启用状态的经理、1 名启用状态的安全员；每个餐厅至少保留 2 名启用状态的留样员（支撑双人复核销毁）。新增/启用/停用/调离/删除人员时均会校验该配比。
- **留样员工作台**：留样员属于纯现场岗，登录后直接进入移动 H5 工作台（`/m/home`），桌面端不展示「桌面端」入口，直接访问 `/dashboard`、`/audit` 等越权路径会被路由守卫送回 `/m/home`。移动端底部仅显示「工作台 / 应留 / 登记 / 销毁」，不显示「审批」。

## 基础档案维护

「基础档案」提供菜品、餐厅与窗口、留样柜与格位、供应商与食材、合规规则、人员与角色六组档案的实时维护：支持关键词检索、新增、编辑、启用/停用、删除，以及按专柜批量生成格位。

默认预置 3 个餐厅（西西里餐厅、枫林餐厅、东湖畔餐厅），每个餐厅 5 个专属命名窗口（炉火家常、风味小馆、麦香面点、暖心汤煲、轻食小站 / 枫林热炒、川湘风味、手工面食、卤味凉菜、早点粥铺 / 湖畔精选、江南小炒、蒸菜炖品、特色小吃、自选简餐），共 15 个窗口；窗口仅按餐厅归属，不设楼层。初始演示菜谱覆盖 15 个窗口 × 早/午/晚 3 餐次，当日应留 249 项、已留 4 项。
- 餐厅与窗口可视化：「餐厅与窗口」按餐厅分组展示窗口卡片（编码、名称、状态、早/午/晚固定可售菜品数），支持按餐厅名或窗口名搜索、餐厅下直接「+ 窗口」、新增/编辑/启停/删除餐厅与窗口；窗口卡片与餐厅区块的操作权限按角色控制。

- 可视化柜位：「留样柜与格位」按真实柜体布局展示，每个专柜显示位置、温控区间、实时温度（超温标红）与占用比，柜内以格位矩阵呈现占用/空闲/停用状态；占用格显示菜品名与留样码缩略，点击格位可查看留样详情与维护操作。支持直达 `/master?tab=cabinets`，并可按专柜、格位编号、留样码或菜品名检索高亮。顶部提供「新增专柜」「批量生成格位」「新增格位」，每个专柜卡片支持编辑专柜、启停专柜、删除专柜与「+ 格位」；新专柜即使尚无格位也会在柜体中显示，可通过批量生成格位扩容，已产生温控采集或留样记录的专柜依法仅可停用。同类附属实体（餐厅、供应商）也分别在对应档案页提供新增入口。
- 菜品与窗口固定池：菜品库预置 100 道菜品（热菜、凉菜、汤品、面点、主食、早餐）；`window_dish` 表按「窗口 × 餐次」绑定固定可售菜品（共 654 条绑定），覆盖 15 个窗口 3 个餐次。管理员/经理在「菜谱管理 → 固定售卖菜品」调整固定池后，系统自动同步清理当日及以后已发布餐次中超出范围的菜品，历史留样不受影响。
- 两层排餐：「菜谱管理」按「① 窗口固定售卖菜品 → ② 每日排餐 → ③ 应留清单自动推导」的顺序组织界面；每日排餐仅允许从该窗口该餐次固定池中选品，左侧选窗口与餐次、右侧区分「已排菜品」与「固定池可选菜品」，底部提供窗口 × 餐次的当日排餐总览并可点格直达编辑。应留清单由已发布菜谱自动推导；后端在 `RecipeController.save` 强制校验菜品归属，越界菜品返回 400 并列出菜名。
- 可视化应留清单：初始演示数据为全部餐厅、全部窗口的早/午/晚三个餐次均发布菜谱，应留清单覆盖当天全量；“应留清单”页按「餐厅 → 窗口 → 餐次」分层展示菜品状态胶囊（已留样 / 缺留 / 高风险必留），支持按日期、餐次、餐厅与关键词筛选，点击已留样可追溯、点击缺留可登记。
- 统计口径对齐：「今日已留」只统计所选日期菜谱对应的实留；「在柜占用」= 当日实留 + 仍在 48 小时保存期或超期未销毁的往日留样（`在柜 = 今日 + 往日`）。两页均展示这一对照，柜位可视化会标出「今日 午餐 / 今日 · 待审 / 12-25 · 超期」等留样归属，超期格以红色突出，`docs/test_cabinet_slots.py` 对恒等式做自动断言。
- 权限分层：业务档案写操作仅 `ADMIN` / `MANAGER`；合规规则与人员角色写操作仅 `ADMIN`；其余角色只读。
- 引用完整性：已被菜谱、留样记录、温控/告警或关联子表引用的档案禁止删除并返回明确原因，历史合规数据可改用「停用」退出使用。
- 安全约束：人员密码 BCrypt 加密，编辑时密码留空表示不修改；禁止删除/停用当前登录账号及最后一名启用管理员。
- 审计留痕：所有档案变更写入 SHA-256 哈希链，可在「存证审计」中校验完整性。

主要接口（均需 JWT）：`GET /api/meta/{resource}`、`POST /api/meta/{resource}`、`PUT /api/meta/{resource}/{id}`、`DELETE /api/meta/{resource}/{id}`、`PATCH /api/meta/{resource}/{id}/status`、`POST /api/meta/slots/generate`。

> 密码在首次启动时由 `BCryptPasswordEncoder` 加密存储；生产部署请修改 `application.yml` 中的 JWT 密钥并改用强密码。

## 核心合规场景演练

1. **缺留自动发现**：进入「应留清单」，今日午餐西西里餐厅「炉火家常」窗口「凉拌黄瓜」默认未留；Quartz 每 10 分钟巡检并生成缺留告警；在「移动工作台 → 登记」完成留样后告警不再重复产生。
2. **不足 125g 拦截**：在移动登记页将重量改为 100，提交后服务端拒绝并生成「留样量不足被拦截」告警。
3. **现场防补录**：登记时生成的留样码、服务端时间戳、窗口与操作人水印写入图片并存入文件存储；补录须勾选「事后补录」并填写原因，进入待审批列表。
4. **超温告警**：内置模拟器约每 3 分钟自动注入一次 9.4℃，可在「温控监测」看到虚线阈值与异常点，并在「告警中心」处置。
5. **48 小时与双人销毁**：演示数据中有一条 50 小时前的超期样本，ExpiryScanJob 将其标记为「超期未销毁」；留样员本人点销毁会被拒绝（403 双人复核），改用 safety 或 manager 登录即可销毁并释放格位。
6. **全链追溯与哈希校验**：「留样台账 → 追溯」查看菜品、食材供应商、柜内温度、水印凭证与 SHA-256 哈希链；「存证审计」可一键重算整链校验结果。
7. **监管台账导出**：「留样台账 → 导出台账 Excel」生成符合监管字段要求的 xlsx。

## 论文与代码对照

| 开题报告章节 | 对应代码位置 |
|---|---|
| 3.1 应留清单自动比对 | `ExpectationService.java`、`MissingSampleJob.java` |
| 3.1 一物一码与防补录 | `SampleService.create()`、`WatermarkUtil.java`、`LocalFileStorageService.java` |
| 3.1 温控自动采集与告警 | `TelemetryService.java`、`SimulatedDevicePublisher.java`、`AlertWebSocketHandler.java` |
| 3.1 哈希链可信存证 | `HashChainService.java`、`AuditController.java` |
| 3.1 多餐厅数据隔离与 RBAC | `SecurityUtils.java`、`MasterDataService.validateUserQuota()`、`SampleService.findByCode()`、`frontend/src/utils/permissions.js` |
| 3.1 人员配比约束 | `MasterDataService.validateUserQuota()`、`MasterDataService.saveUser()`、`MasterDataService.deleteUser()` |
| 4.3 数据库设计 | `sql/schema.sql`（17 张表与索引） |
| 4.4 到期销毁与缺留检测 | `SampleService.destroy()`、`ExpiryScanJob.java`、`ExpiryScanService.java` |
| 第 5 章 界面与交互 | `frontend/src/views/`（桌面 9 页 + 移动 H5 5 页） |

## 回归测试

项目提供 4 个测试脚本，用于在干净的初始库上验证核心合规与隔离逻辑（数据库持久化在 MySQL 中，**每个脚本运行前先执行 `sql/reset.sql` 并重启后端**，或全部测完后统一重置一次）：

```bash
# 1. 接口冒烟：合规拦截、留样登记、双人销毁、温控告警、哈希链、固定池联动
python docs/smoke_test.py

# 2. 留样柜与格位：柜位状态一致性、口径对齐、销毁释放、占用格保护、专柜生命周期
python docs/test_cabinet_slots.py

# 3. 餐厅数据范围隔离：三餐厅经理/安全员/留样员数据隔离、跨餐厅越权 403、人员配比约束
python docs/test_scope_isolation.py

# 4. 前端浏览器实测（需要启动前端 dev 服务器 5180）
node docs/browser_scope_check.mjs
```

> 测试脚本会改动数据（例如消耗掉唯一的超期样本），运行前请重置数据库：`mysql -u root -p < sql/reset.sql` 后重启后端，应用会自动重新建表并导入种子数据。

## 常见问题
- **端口被占用**：修改 `application.yml` 的 `server.port` 与 `vite.config.js` 的代理目标。
- **前端 dev 服务器端口从 5180 跳到 5181**：若本机 5180 已被其他项目占用，Vite 会自动使用下一个可用端口（常见为 5181），浏览器脚本默认读取 `http://localhost:5181`，可在环境变量 `FRONTEND_URL` 中调整。
- **数据库连接失败**：确认本地 MySQL 已启动、已创建 `food_sample` 库与账号，详见 [docs/部署文档.md](docs/部署文档.md) 第 3 节与第 10 节。
- **移动端拍照在电脑浏览器不可用**：可直接选择本地图片；未选图片时服务端自动生成带水印凭证图，保证流程可演示。
- **打印机标签**：移动登记成功后点「打印标签」，使用浏览器打印（仅输出留样标签区域）。
