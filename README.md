# UPIDS - 水下管线检测与缺陷识别系统

> Urban Pipeline Inspection and Detection System

基于 AI 的水下管线智能检测与缺陷识别系统，采用前后端分离架构，集成 GIS 地图展示、深度学习缺陷检测、风险评估等功能。

## 技术栈

### 前端

- **框架**: Vue 3 + TypeScript
- **构建工具**: Vite 5
- **UI 组件库**: Element Plus
- **图表**: ECharts
- **GIS 地图**: Leaflet
- **状态管理**: Pinia
- **HTTP 客户端**: Axios

### 后端

- **框架**: Spring Boot 3.2.5
- **ORM**: MyBatis-Plus 3.5.5
- **数据库**: PostgreSQL 14 + PostGIS（空间数据支持）
- **缓存**: Redis 7
- **安全**: Spring Security + JWT
- **API 文档**: Knife4j (Swagger)
- **工具库**: Hutool, Apache POI

### AI 服务

- **框架**: Flask
- **深度学习**: PyTorch + Torchvision
- **模型**: CNN 双通道检测（规则检测 + AI 检测）

## 项目结构

```
upids-main/
├── frontend/                # 前端项目
│   ├── src/
│   │   ├── api/             # API 接口
│   │   ├── components/      # 公共组件
│   │   ├── views/           # 页面视图
│   │   ├── router/          # 路由配置
│   │   ├── stores/          # Pinia 状态管理
│   │   └── utils/           # 工具函数
│   └── package.json
├── backend/                 # 后端项目
│   ├── src/main/java/com/upids/
│   │   ├── controller/      # 控制器层
│   │   ├── service/         # 业务逻辑层
│   │   ├── mapper/          # 数据访问层
│   │   ├── entity/          # 实体类
│   │   ├── config/          # 配置类
│   │   └── common/          # 公共模块
│   └── pom.xml
├── python-service/          # AI 检测服务
│   ├── models/              # CNN 模型定义
│   ├── services/            # 检测服务
│   ├── routes/              # API 路由
│   └── checkpoints/         # 模型权重
├── sql/                     # 数据库脚本
│   ├── init.sql             # 初始化（扩展+用户）
│   ├── schema.sql           # 表结构
│   └── init_data.sql        # 初始数据
└── docker-compose.yml       # Docker 编排
```

## 核心功能

1. **用户认证** - JWT 登录、角色权限管理（管理员/普通用户）
2. **管线管理** - GIS 地图展示管线分布、管线信息管理
3. **巡检管理** - 上传检测图片、巡检记录查询
4. **缺陷检测** - AI 模型自动识别缺陷（裂缝、腐蚀、断裂）
5. **告警管理** - 高危缺陷自动告警、告警状态管理
6. **风险报告** - 生成风险评估报告、支持导出
7. **统计分析** - 数据可视化、多维度统计
8. **操作日志** - 系统操作记录、审计追踪

## 快速开始

### 环境要求

- **JDK 17+**
- **Maven 3.8+**
- **Node.js 18+**
- **Python 3.10+**
- **Docker & Docker Compose**

### 1. 启动数据库服务

```bash
# 启动 PostgreSQL + Redis + pgAdmin
docker-compose up -d
```

服务端口：
| 服务 | 端口 |
|------|------|
| PostgreSQL | 5433 |
| Redis | 6380 |
| pgAdmin | 5051 |

### 2. 初始化数据库

```bash
# 执行表结构
Get-Content sql\schema.sql | docker exec -i upids-postgres psql -U upids_admin -d upids

# 插入初始数据
Get-Content sql\init_data.sql | docker exec -i upids-postgres psql -U upids_admin -d upids
```

默认管理员账号：

- 用户名: `admin`
- 密码: `admin123`

### 3. 启动后端服务

```bash
cd backend
mvn spring-boot:run
```

后端服务运行在 `http://localhost:8080`

API 文档: `http://localhost:8080/doc.html`

### 4. 启动 AI 服务

```bash
cd python-service
pip install -r requirements.txt
python app.py
```

AI 服务运行在 `http://localhost:5000`

### 5. 启动前端服务

```bash
cd frontend
npm install
npm run dev
```

前端服务运行在 `http://localhost:3000`

## 数据库配置

### PostgreSQL 连接信息

| 配置项   | 值              |
| -------- | --------------- |
| Host     | localhost       |
| Port     | 5433            |
| Database | upids           |
| Username | upids_admin     |
| Password | upids_admin_123 |

### Redis 连接信息

| 配置项   | 值        |
| -------- | --------- |
| Host     | localhost |
| Port     | 6380      |
| Password | (无)      |

## API 接口

### 认证接口

- `POST /api/auth/login` - 用户登录
- `POST /api/auth/register` - 用户注册

### 业务接口

- `/api/pipeline/**` - 管线管理
- `/api/inspection/**` - 巡检管理
- `/api/defect/**` - 缺陷管理
- `/api/alert/**` - 告警管理
- `/api/report/**` - 报告管理
- `/api/statistics/**` - 统计分析

完整 API 文档请访问: http://localhost:8080/doc.html

## 配置说明

### 后端配置 (application.yml)

```yaml
# 关键配置项
upids:
  jwt:
    secret: your-jwt-secret-key # JWT 密钥
    expire-hours: 24 # Token 过期时间
  python:
    base-url: http://localhost:5000 # AI 服务地址
  upload:
    path: ./uploads # 文件上传路径
    max-file-size: 20971520 # 最大文件大小 (20MB)
```

### AI 服务配置 (config.py)

```python
# 模型配置
CNN_IMAGE_SIZE = 128              # 输入图片尺寸
CNN_CLASSES = ['none', 'crack', 'corrosion', 'fracture']

# 融合权重
FUSION_RULE_WEIGHT = 0.4          # 规则检测权重
FUSION_AI_WEIGHT = 0.6            # AI 检测权重
```

## 开发指南

### 代码规范

- 后端遵循 Spring Boot 分层架构
- 前端使用 TypeScript，遵循 Vue 3 Composition API 风格
- 数据库使用 snake_case 命名
- API 使用 RESTful 风格

### 添加新功能

1. 后端：Entity -> Mapper -> Service -> Controller
2. 前端：api -> views -> router

## 部署

### Docker 部署

```bash
# 构建并启动所有服务
docker-compose up -d
```

### 手动部署

参考 `docs/部署文档.md`

## 常见问题

### 1. 数据库连接失败

检查 PostgreSQL 是否启动，端口是否正确（默认 5433）

### 2. AI 服务启动失败

确保已安装 PyTorch，模型文件在 `checkpoints/` 目录下

### 3. 前端跨域问题

开发环境已配置 Vite 代理，生产环境需配置 Nginx 反向代理

## 文档

- [产品文档](docs/产品文档.md)
- [接口文档](docs/接口文档.md)
- [数据库设计](docs/database_schema.md)
- [部署文档](docs/部署文档.md)
- [协作开发规范](docs/协作开发规范.md)

## 许可证

本项目仅用于学习和研究目的。

---

**UPIDS** - 让管线检测更智能、更高效
