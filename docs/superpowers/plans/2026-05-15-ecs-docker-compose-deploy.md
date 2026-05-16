# ECS Docker Compose Deployment Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deploy the full Blog Community stack on a single ECS instance using Docker Compose, reachable via `http://<ECS_PUBLIC_IP>/` with `/api` proxied to the backend, and MinIO Console reachable via `:9001`.

**Architecture:** Single-host `docker compose` stack: `gateway(nginx)` serves frontend static build and proxies `/api` to `backend` on the internal network; `mysql/redis/minio` for core data/file services; `milvus` standalone with its own `etcd` and internal MinIO.

**Tech Stack:** Alibaba Cloud Linux 3, Docker 26, Docker Compose v2, Nginx, Node (build), Java 17 (runtime), Maven (build), MySQL 8, Redis 7, MinIO, Milvus standalone.

---

## File Map (Repo Changes)

**Create:**

- `docker-compose.yml` (root): full stack definitions
- `deploy/.gitignore`: ensure `deploy/.env` is not committed
- `deploy/.env.example`: env template without secrets
- `deploy/nginx/nginx.conf`: frontend static + `/api` reverse proxy
- `deploy/mysql/initdb/full-schema-mysql8.sql`: initial schema (copied from operator-provided SQL)
- `deploy/gateway/Dockerfile`: gateway multi-stage build (build frontend dist + bundle nginx config)
- `blog-community-backend/Dockerfile`: backend multi-stage build producing runnable image

**Modify (optional):**

- none (avoid changing app code unless needed)

---

## Task 1: Prepare ECS Directory and Upload Artifacts

**Files:**

- (ECS only) create `/opt/blog` directory for deployment

- [ ] **Step 1: Create deployment directory on ECS**

Run on ECS:

```bash
sudo mkdir -p /opt/blog
sudo chown -R root:root /opt/blog
```

Expected: no output.

- [ ] **Step 2: Upload project tarball and schema SQL via Workbench**

Upload two files to ECS (suggest upload path: `/root/`):

- `blog.tar.gz` (your project archive)
- `full-schema-mysql8.sql` (the complete MySQL 8 schema)

Expected: files visible in `/root`.

- [ ] **Step 3: Extract project into `/opt/blog/app`**

Run on ECS:

```bash
sudo rm -rf /opt/blog/app
sudo mkdir -p /opt/blog/app
sudo tar -xzf /root/blog.tar.gz -C /opt/blog/app --strip-components=1
```

Expected: `/opt/blog/app/blog-community` and `/opt/blog/app/blog-community-backend` exist.

- [ ] **Step 4: Place schema into repository path**

Run on ECS:

```bash
sudo mkdir -p /opt/blog/app/deploy/mysql/initdb
sudo cp /root/full-schema-mysql8.sql /opt/blog/app/deploy/mysql/initdb/full-schema-mysql8.sql
```

Expected: init SQL present at `deploy/mysql/initdb/full-schema-mysql8.sql`.

---

## Task 2: Create Deployment Files in Repo

**Files:**

- Create: `deploy/.gitignore`
- Create: `deploy/.env.example`
- Create: `deploy/nginx/nginx.conf`
- Create: `deploy/gateway/Dockerfile`
- Create: `docker-compose.yml`
- Create: `blog-community-backend/Dockerfile`

- [ ] **Step 1: Create `deploy/.gitignore`**

```gitignore
.env
```

- [ ] **Step 2: Create `deploy/.env.example` (no real secrets)**

```bash
# MySQL
MYSQL_HOST=mysql
MYSQL_PORT=3306
MYSQL_DATABASE=blog_community
MYSQL_USERNAME=root
MYSQL_PASSWORD=change_me

# Redis
REDIS_HOST=redis
REDIS_PORT=6379
REDIS_PASSWORD=change_me

# Sa-Token JWT
JWT_SECRET_KEY=change_me

# DashScope
AI_API_KEY=change_me
AI_BASE_URL=https://dashscope.aliyuncs.com

# Business MinIO (server + backend)
MINIO_ENDPOINT=http://minio:9000
MINIO_BUCKET_NAME=blog-community
MINIO_ROOT_USER=change_me
MINIO_ROOT_PASSWORD=change_me
MINIO_ACCESS_KEY=change_me
MINIO_SECRET_KEY=change_me

# Milvus internal MinIO (not publicly exposed)
MILVUS_MINIO_ROOT_USER=change_me
MILVUS_MINIO_ROOT_PASSWORD=change_me

# Milvus
MILVUS_ENABLED=true
MILVUS_HOST=milvus
MILVUS_PORT=19530
MILVUS_VECTOR_DIM=1024
MILVUS_MIN_FLUSH_INTERVAL_MS=12000
```

- [ ] **Step 3: Create `deploy/nginx/nginx.conf`**

```nginx
worker_processes  1;

events {
  worker_connections  1024;
}

http {
  include       /etc/nginx/mime.types;
  default_type  application/octet-stream;

  sendfile        on;
  keepalive_timeout  65;

  # Align with backend multipart limits
  client_max_body_size 20m;

  upstream backend_upstream {
    server backend:8084;
    keepalive 16;
  }

  server {
    listen 80;
    server_name _;

    root /usr/share/nginx/html;
    index index.html;

    location ^~ /api/ {
      proxy_http_version 1.1;
      proxy_set_header Connection "";
      proxy_set_header Host $host;
      proxy_set_header X-Real-IP $remote_addr;
      proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
      proxy_set_header X-Forwarded-Proto $scheme;
      proxy_pass http://backend_upstream;
    }

    # SPA fallback
    location / {
      try_files $uri $uri/ /index.html;
    }
  }
}
```

- [ ] **Step 4: Create `deploy/gateway/Dockerfile` (gateway multi-stage build)**

```dockerfile
# syntax=docker/dockerfile:1

FROM node:20-alpine AS frontend_build
WORKDIR /src

COPY blog-community/package*.json ./blog-community/
RUN cd blog-community && npm ci

COPY blog-community ./blog-community
RUN cd blog-community && npm run build


FROM nginx:1.27-alpine AS runtime
COPY deploy/nginx/nginx.conf /etc/nginx/nginx.conf
COPY --from=frontend_build /src/blog-community/dist /usr/share/nginx/html
```

- [ ] **Step 5: Create `blog-community-backend/Dockerfile` (backend multi-stage build)**

```dockerfile
# syntax=docker/dockerfile:1

FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app

COPY pom.xml ./
COPY src ./src

RUN mvn -DskipTests package


FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /app/target/*.jar /app/app.jar

EXPOSE 8084
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

- [ ] **Step 6: Create `docker-compose.yml`**

```yaml
name: blog-community

services:
  gateway:
    build:
      context: .
      dockerfile: ./deploy/gateway/Dockerfile
    depends_on:
      - backend
    ports:
      - "80:80"
    restart: unless-stopped

  backend:
    build:
      context: ./blog-community-backend
    env_file:
      - ./deploy/.env
    environment:
      MYSQL_HOST: mysql
      MYSQL_PORT: 3306
      MYSQL_DATABASE: ${MYSQL_DATABASE:-blog_community}
      MYSQL_USERNAME: ${MYSQL_USERNAME:-root}
      REDIS_HOST: redis
      REDIS_PORT: 6379
      MINIO_ENDPOINT: http://minio:9000
      MINIO_BUCKET_NAME: ${MINIO_BUCKET_NAME:-blog-community}
      MILVUS_HOST: milvus
      MILVUS_PORT: 19530
    depends_on:
      - mysql
      - redis
      - minio
      - milvus
    restart: unless-stopped

  mysql:
    image: mysql:8.4
    env_file:
      - ./deploy/.env
    environment:
      MYSQL_DATABASE: ${MYSQL_DATABASE:-blog_community}
      MYSQL_ROOT_PASSWORD: ${MYSQL_PASSWORD}
      TZ: Asia/Shanghai
    command:
      - --character-set-server=utf8mb4
      - --collation-server=utf8mb4_unicode_ci
    volumes:
      - mysql_data:/var/lib/mysql
      - ./deploy/mysql/initdb:/docker-entrypoint-initdb.d:ro
    restart: unless-stopped

  redis:
    image: redis:7-alpine
    env_file:
      - ./deploy/.env
    command: ["redis-server", "--appendonly", "yes", "--requirepass", "${REDIS_PASSWORD}"]
    volumes:
      - redis_data:/data
    restart: unless-stopped

  minio:
    image: minio/minio:RELEASE.2025-01-20T14-49-07Z
    env_file:
      - ./deploy/.env
    environment:
      MINIO_ROOT_USER: ${MINIO_ROOT_USER}
      MINIO_ROOT_PASSWORD: ${MINIO_ROOT_PASSWORD}
    command: ["server", "/data", "--console-address", ":9001"]
    ports:
      - "9000:9000"
      - "9001:9001"
    volumes:
      - minio_data:/data
    restart: unless-stopped

  minio-init:
    image: minio/mc:RELEASE.2025-01-17T20-41-53Z
    depends_on:
      - minio
    env_file:
      - ./deploy/.env
    environment:
      MINIO_ROOT_USER: ${MINIO_ROOT_USER}
      MINIO_ROOT_PASSWORD: ${MINIO_ROOT_PASSWORD}
      MINIO_BUCKET_NAME: ${MINIO_BUCKET_NAME:-blog-community}
    entrypoint: ["/bin/sh", "-c"]
    command:
      - |
        set -eu
        # Wait for MinIO to accept connections (busybox-compatible loop)
        i=0
        until mc alias set local http://minio:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD"; do
          i=$((i+1))
          if [ "$i" -ge 30 ]; then
            echo "minio not ready" >&2
            exit 1
          fi
          sleep 1
        done
        mc mb -p "local/$MINIO_BUCKET_NAME" || true
        exit 0
    restart: "no"

  etcd:
    image: quay.io/coreos/etcd:v3.5.15
    environment:
      ETCD_AUTO_COMPACTION_MODE: revision
      ETCD_AUTO_COMPACTION_RETENTION: "1000"
      ETCD_QUOTA_BACKEND_BYTES: "4294967296"
      ETCD_SNAPSHOT_COUNT: "50000"
    command:
      - etcd
      - --data-dir=/etcd
      - --listen-client-urls=http://0.0.0.0:2379
      - --advertise-client-urls=http://etcd:2379
    volumes:
      - milvus_etcd_data:/etcd
    restart: unless-stopped

  milvus-minio:
    image: minio/minio:RELEASE.2025-01-20T14-49-07Z
    env_file:
      - ./deploy/.env
    environment:
      MINIO_ROOT_USER: ${MILVUS_MINIO_ROOT_USER:-milvus}
      MINIO_ROOT_PASSWORD: ${MILVUS_MINIO_ROOT_PASSWORD:-milvus_password}
    command: ["server", "/data"]
    volumes:
      - milvus_minio_data:/data
    restart: unless-stopped

  milvus:
    image: milvusdb/milvus:v2.5.5
    command: ["milvus", "run", "standalone"]
    env_file:
      - ./deploy/.env
    environment:
      ETCD_ENDPOINTS: http://etcd:2379
      MINIO_ADDRESS: milvus-minio:9000
      MINIO_ACCESS_KEY: ${MILVUS_MINIO_ROOT_USER:-milvus}
      MINIO_SECRET_KEY: ${MILVUS_MINIO_ROOT_PASSWORD:-milvus_password}
    depends_on:
      - etcd
      - milvus-minio
    volumes:
      - milvus_data:/var/lib/milvus
    restart: unless-stopped

volumes:
  mysql_data:
  redis_data:
  minio_data:
  milvus_etcd_data:
  milvus_minio_data:
  milvus_data:
```

---

## Task 3: Generate `deploy/.env` on ECS (Random Strong Secrets)

**Files:**

- Create (ECS only): `/opt/blog/app/deploy/.env`

- [ ] **Step 1: Install openssl if missing**

Run on ECS:

```bash
openssl version
```

If command not found, run:

```bash
sudo yum -y install openssl
```

- [ ] **Step 2: Generate strong secrets and write `/opt/blog/app/deploy/.env`**

Run on ECS:

```bash
cd /opt/blog/app

MYSQL_PASSWORD="$(openssl rand -hex 16)"
REDIS_PASSWORD="$(openssl rand -hex 16)"
JWT_SECRET_KEY="$(openssl rand -hex 32)"

MINIO_ROOT_USER="minioadmin"
MINIO_ROOT_PASSWORD="$(openssl rand -hex 16)"

MILVUS_MINIO_ROOT_USER="milvus"
MILVUS_MINIO_ROOT_PASSWORD="$(openssl rand -hex 16)"

cat > deploy/.env <<EOF
# MySQL
MYSQL_DATABASE=blog_community
MYSQL_USERNAME=root
MYSQL_PASSWORD=${MYSQL_PASSWORD}

# Redis
REDIS_PASSWORD=${REDIS_PASSWORD}

# Sa-Token JWT
JWT_SECRET_KEY=${JWT_SECRET_KEY}

# DashScope
AI_API_KEY=__SET_ME__
AI_BASE_URL=https://dashscope.aliyuncs.com

# Business MinIO (server + backend)
MINIO_ENDPOINT=http://minio:9000
MINIO_BUCKET_NAME=blog-community
MINIO_ROOT_USER=${MINIO_ROOT_USER}
MINIO_ROOT_PASSWORD=${MINIO_ROOT_PASSWORD}
MINIO_ACCESS_KEY=${MINIO_ROOT_USER}
MINIO_SECRET_KEY=${MINIO_ROOT_PASSWORD}

# Milvus
MILVUS_ENABLED=true
MILVUS_VECTOR_DIM=1024
MILVUS_MIN_FLUSH_INTERVAL_MS=12000

# Milvus internal MinIO (not publicly exposed)
MILVUS_MINIO_ROOT_USER=${MILVUS_MINIO_ROOT_USER}
MILVUS_MINIO_ROOT_PASSWORD=${MILVUS_MINIO_ROOT_PASSWORD}
EOF

chmod 600 deploy/.env
```

Expected: `deploy/.env` created.

- [ ] **Step 3: Set DashScope API Key**

Edit `deploy/.env` and replace `AI_API_KEY=__SET_ME__` with your real key.

Command:

```bash
sudo vi /opt/blog/app/deploy/.env
```

Expected: file saved with real key.

---

## Task 4: Bring Up the Stack

**Files:**

- ECS-only runtime state: Docker volumes

- [ ] **Step 1: Start services**

Run on ECS:

```bash
cd /opt/blog/app
docker compose --env-file ./deploy/.env up -d --build
```

Expected: Compose reads variables from `deploy/.env` for both build-time interpolation (e.g. `${MYSQL_PASSWORD}`) and container runtime env (via `env_file`).

Expected: images build (frontend/backend), containers start.

- [ ] **Step 2: Check running containers**

Run:

```bash
docker compose ps
```

Expected:

- `gateway` Up
- `backend` Up
- `mysql` Up (healthy if healthcheck is later added)
- `redis` Up
- `minio` Up
- `milvus` Up

- [ ] **Step 3: Tail logs for immediate failures**

Run (pick failing service):

```bash
docker compose logs -n 200 backend
```

Expected: backend starts on port 8084 and connects to mysql/redis/minio/milvus.

---

## Task 5: Verify from ECS and from Public Internet

**Files:** none

- [ ] **Step 1: Verify Nginx is serving frontend locally on ECS**

Run on ECS:

```bash
curl -I http://127.0.0.1/
```

Expected: `HTTP/1.1 200 OK`.

- [ ] **Step 2: Verify backend via gateway**

Run on ECS:

```bash
curl -I http://127.0.0.1/api/category/list
```

Expected: `HTTP/1.1 200` (or 401/404 depending on route), but should be a response from backend.

- [ ] **Step 3: Verify MinIO ports are listening**

Run on ECS:

```bash
ss -lntp | egrep '(:80|:9000|:9001)'
```

Expected: listeners for 80, 9000, 9001.

- [ ] **Step 4: Verify from your local browser**

Open:

- `http://<ECS_PUBLIC_IP>/`
- `http://<ECS_PUBLIC_IP>:9001/` (MinIO console)

Expected: frontend loads; MinIO console login works.

---

## Task 6: Security Group Checklist (Manual)

- [ ] Ensure inbound rules:
  - [ ] `80/tcp` from `0.0.0.0/0`
  - [ ] `9000/tcp` from `<YOUR_PUBLIC_IP>/32`
  - [ ] `9001/tcp` from `<YOUR_PUBLIC_IP>/32`
  - [ ] no inbound for `8084/3306/6379/19530`

---

## Task 7: Git Hygiene (Local Repo Only, Optional)

The local repository currently has unrelated deletions in `blog-community-backend/scripts/*.sql`. Do not include them in any deployment-related commit unless explicitly requested.

If you want to commit the spec/plan to git, stage only the deployment docs (and later the deploy files), and avoid staging the unrelated deletions.

- [ ] (Optional) Stage the spec + plan docs

```bash
git add docs/superpowers/specs/2026-05-15-ecs-docker-compose-deploy-design.md \
        docs/superpowers/plans/2026-05-15-ecs-docker-compose-deploy.md
```

- [ ] (Optional) Commit the spec + plan docs

```bash
git commit -m "docs: add ECS docker compose deployment spec and plan"
```

---

## Self-Review Checklist (Plan)

- Spec coverage:
  - Public HTTP on 80: implemented by `gateway`.
  - No direct backend exposure: `backend` has no host port mapping.
  - MinIO Console public: ports 9000/9001 mapped.
  - Milvus enabled: milvus stack included and backend env points to it.
  - MySQL schema init: initdb directory mounted.

- Placeholder scan:
  - Only remaining manual input is `AI_API_KEY`, which must be set.
  - Security group edit is manual by design.
