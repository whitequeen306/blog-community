# blog-community-backend

Spring Boot 3 + MyBatis-Plus + Redis + Sa-Token skeleton backend.

## Run

1. Import this folder into IntelliJ IDEA as a Maven project.
2. Ensure Java 17 is configured.
3. Start `com.blog.BlogApplication`.

Default port: `8084`

## APIs (skeleton)

- `POST /api/user/code`
- `POST /api/user/login`
- `GET /api/user/me`
- `POST /api/user/logout`
- `POST /api/article/publish`
- `GET /api/article/{id}`
- `POST /api/article/page`
- `POST /api/like/{articleId}`
- `DELETE /api/like/{articleId}`
- `POST /api/follow/{followUserId}`
- `DELETE /api/follow/{followUserId}`
- `POST /api/hot/articles`

Business logic is intentionally left as `// TODO` in `service/impl`.
