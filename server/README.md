# unilink-server

## 前置环境

- 部署目标：**Linux**（开发机 Windows / macOS 均可，但代码必须兼容 Linux，具体要求见根目录 AGENTS.md 第 5 节）
- JDK 17（Maven 已指向 JDK 17）
- Maven 3.9.x
- MySQL 8（本地开发库）

## 本地启动

1. MySQL 里建库（一次即可）：

```sql
CREATE DATABASE unilink DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

2. 连接配置走环境变量（默认值 `localhost:3306/unilink`，账号 `root/root`），或创建 `src/main/resources/application-local.yml`（已被 gitignore，不会入库）：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/unilink?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: root
    password: 你的密码
```

3. 启动后端（local profile）。智能成局 ONNX 模型已打包在 JAR 中，会随 Spring 一起加载：

```powershell
cd server
$env:AI_MATCHING_ENABLED = 'true'
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

4. 健康检查（与 app 端 vite proxy 对齐）：

```
GET http://localhost:8080/api/health
```

## 本地智能匹配演示数据（可选）

需要体验他人帖子、意向和 AI 候选组时，在 `server/` 目录执行：

```powershell
mysql --default-character-set=utf8mb4 --host=127.0.0.1 --user=root -p --database=unilink --execute="source scripts/seed-buddy-demo.sql"
```

脚本会把最近创建且已认证的非演示账号作为当前体验账号，导入 16 个同校用户、12 条未来三天内的招募帖，并为当前账号和 3 名演示用户创建时间重叠的羽毛球意向。脚本可重复执行；重复执行会刷新相对日期并清理旧候选组。启动后端或打开“候选组”页面后，Java ONNX 模型会重新生成候选组。

不需要启动 Python 推理服务或开放 8091 端口。若 ONNX 文件缺失、损坏或推理异常，后端会自动使用 `heuristic-v1`，并在管理员接口 `GET /api/admin/buddy/candidate-groups/policy-status?schoolId=<学校ID>` 返回降级原因。默认模型位置为 `classpath:/models/unilink-matching.onnx`；如需临时验证外部模型，可设置 `AI_MATCHING_MODEL` 为该 ONNX 文件路径。

## 常用命令

```powershell
mvn compile          # 编译
mvn test             # 测试
mvn spring-boot:run  # 启动
```

## 目录约定

```
src/main/java/com/unilink/server/
├── common/      # 公共底座：R 统一响应、ErrorCode、BizException、全局异常处理（公共代码，改动需知会队长）
├── config/      # MyBatis-Plus 分页、字段自动填充、WebSocket（公共代码）
├── controller/  # 接口层：只做参数校验与调度
├── service/     # 业务逻辑（全部业务写在这里）
├── mapper/      # MyBatis-Plus Mapper
├── entity/      # 数据库实体（继承 BaseEntity：id / createdAt / updatedAt 自动填充）
└── dto/         # 出入参 Req / VO（禁止直接返回 Entity）
src/main/resources/db/migration/   # Flyway 迁移：V<yyyyMMddNN>__描述.sql，合入 main 后不再修改
```

## 接口约定

- 所有接口返回统一响应 `R<T>`：`{ code, msg, data }`；`code=0` 成功，非 0 业务失败。
- 与 app 端对齐的错误码：`0` 成功、`40100` 未登录（见 `common/ErrorCode.java`）。
- 模块专属错误码：用 `R.fail(code, msg)` / `BizException(code, msg)` 在本模块内自定义，不要改公共 ErrorCode。
