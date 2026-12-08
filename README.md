<div align="center">
  <img src="assets/logo.jpg" alt="Autumn Framework Logo" width="180" />
  <h1>Autumn Framework</h1>
  <p><strong>基于 Java 21 构建的轻量级、模块化全栈应用开发框架</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white" alt="Java 21" />
    <img src="https://img.shields.io/badge/Maven-3.8%2B-C71A36?logo=apachemaven&logoColor=white" alt="Maven" />
    <img src="https://img.shields.io/badge/Jakarta%20EE-10-FDB940" alt="Jakarta EE" />
    <img src="https://img.shields.io/badge/Version-1.0--SNAPSHOT-2ea44f" alt="Version" />
  </p>
</div>

---

## 简介

**Autumn Framework** 是一个参考 Spring Framework 与 Spring Boot 核心设计思想、基于现代 **Java 21** 与 **Jakarta EE** 标准从零实现的轻量级应用框架。项目采用清晰的多模块分层架构，涵盖依赖注入（IoC）、面向切面编程（AOP）、数据访问与声明式事务（JDBC）、Web MVC 以及零配置快速启动（Boot）等核心能力，兼顾源码可读性与工程扩展性。

## 模块架构

项目统一归口于 `framework/` 目录下，由 `autumn-parent` 作为顶层父 POM 进行依赖与构建聚合：

| 模块 | 类型 | 核心职责 |
| :--- | :---: | :--- |
| `autumn-parent` | `pom` | 顶层父工程与聚合模块，统一管理 Java 21 编译级别、编码规范及公共依赖版本 |
| `autumn-context` | `jar` | **IoC 容器核心**：组件扫描、Bean 定义与生命周期管理、依赖注入及属性配置解析 |
| `autumn-aop` | `jar` | **面向切面编程**：动态代理增强与方法拦截器链，支撑事务、日志等横切关注点解耦 |
| `autumn-jdbc` | `jar` | **数据访问与事务**：轻量级 JDBC 模板封装、数据源集成及声明式事务管理 |
| `autumn-web` | `jar` | **Web MVC 框架**：请求分发、路由映射、参数绑定、拦截器与 JSON/视图响应渲染 |
| `autumn-boot` | `jar` | **快速启动与自动装配**：内嵌 Web 容器集成与约定大于配置的开箱即用启动支持 |
| `autumn-builder` | `jar` | **构建与扩展支撑**：框架组件组装、工程化辅助与构建期工具扩展 |

```
autumn-framework/
├── assets/
│   └── logo.jpg              # Autumn Framework Logo
├── framework/
│   ├── autumn-parent/        # 父 POM 与多模块聚合入口
│   ├── autumn-context/       # IoC 容器与上下文管理
│   ├── autumn-aop/           # AOP 动态代理模块
│   ├── autumn-jdbc/          # JDBC 与声明式事务模块
│   ├── autumn-web/           # Web MVC 模块
│   ├── autumn-boot/          # 自动配置与内嵌容器启动模块
│   └── autumn-builder/       # 构建与扩展辅助模块
└── README.md
```

## 技术选型与环境要求

- **JDK**：Java 21+
- **构建工具**：Apache Maven 3.8+
- **基础规范**：Jakarta Annotation API `2.1.1`
- **日志体系**：SLF4J `2.0.7` + Logback `1.4.12`
- **单元测试**：JUnit 5 (`junit-bom 5.9.2`)

## 快速构建

在项目根目录下通过 `autumn-parent` 执行构建：

```bash
# 校验模块结构与依赖关系
mvn -f framework/autumn-parent/pom.xml validate

# 编译并运行测试
mvn -f framework/autumn-parent/pom.xml clean test

# 打包并安装到本地仓库
mvn -f framework/autumn-parent/pom.xml clean install
```
