# 漫画网站

Spring Boot 3、Vue 3、MySQL 实现的漫画连载与阅读网站，包含分类、章节、更新计划、订购、资讯、阅读记录、论坛和模拟充值。

准备 JDK 17、Maven、MySQL 8，默认连接 localhost:3306 的 comic_website 数据库（root/123456）。可用 DB_URL、DB_USER、DB_PASSWORD 覆盖。执行 `mvn spring-boot:run` 后访问 http://localhost:8103 。Vue 3 通过 CDN 加载。

详见 [设计文档](设计文档.md) 和 [操作说明](操作说明.md)。账户与充值为本地演示功能。
