# ECS Docker Compose Deployment Design (Blog Community)

Date: 2026-05-15

## Goal

Deploy the entire blog system onto a single Alibaba Cloud ECS instance using Docker Compose, accessible publicly via ECS public IP over HTTP.

System includes:

- Frontend: `blog-community` (Vue 3 + Vite build output)
- Backend: `blog-community-backend` (Spring Boot 3 / Java 17)
- Dependencies: MySQL 8, Redis, MinIO (business files), Milvus (core RAG vector store)

Constraints/requirements confirmed:

- No domain name, no HTTPS for now.
- Public access via `http://<ECS_PUBLIC_IP>/`.
- Backend is not exposed directly to the public Internet; only reachable through Nginx reverse proxy.
- MinIO Console must be reachable from public Internet.
- Milvus must be enabled (core module).

## Target Environment

- ECS OS: Alibaba Cloud Linux 3.2104 U13 (x86_64)
- Docker: 26.1.3
- Docker Compose: v2.27.0
- ECS spec: 4 vCPU / 8 GiB RAM / 40 GiB disk

## High-Level Architecture

Single-host Compose network with the following services:

- `gateway` (Nginx): public port `80`, serves frontend static assets and reverse-proxies `/api` to backend.
- `backend` (Spring Boot): internal port `8084` (no host port mapping).
- `mysql` (MySQL 8): internal port `3306`.
- `redis` (Redis 7): internal port `6379`.
- `minio` (business MinIO): host ports `9000` (S3 API) and `9001` (Console).
- `minio-init` (mc client): one-shot init job to create required bucket(s).
- `etcd` + `milvus-minio` + `milvus` (Milvus standalone stack): internal-only.

Key separation decision:

- Business MinIO (publicly reachable) is used by the application for file upload/download.
- Milvus uses its own internal MinIO (`milvus-minio`) and `etcd`. These are not exposed publicly.

## Public Endpoints

- Frontend: `http://<ECS_PUBLIC_IP>/`
- Backend APIs (via proxy): `http://<ECS_PUBLIC_IP>/api/...`
- MinIO Console: `http://<ECS_PUBLIC_IP>:9001`
- MinIO S3 API: `http://<ECS_PUBLIC_IP>:9000`

No other ports are intended to be publicly reachable.

## Alibaba Cloud Security Group Policy

Inbound:

- Allow `80/tcp` from `0.0.0.0/0`.
- Allow `9000/tcp` and `9001/tcp` only from the operator's current public IP (`<YOUR_PUBLIC_IP>/32`).
- Do NOT allow `8084/3306/6379/19530` to the Internet.

Notes:

- MinIO Console operations in the browser also require access to the S3 API port `9000`.
- If operator network changes (public IP changes), the security group must be updated.

## Data Persistence

Use Docker volumes for all stateful services:

- `mysql_data` for MySQL
- `redis_data` for Redis
- `minio_data` for business MinIO objects
- `milvus_etcd_data`, `milvus_minio_data`, `milvus_data` for Milvus stack

This ensures container recreation does not wipe data.

## Database Initialization

Input:

- Operator provides a full MySQL 8 schema script: `full-schema-mysql8.sql`.

Approach:

- Mount `full-schema-mysql8.sql` into MySQL container at `/docker-entrypoint-initdb.d/`.
- On first boot (empty datadir), MySQL entrypoint will execute it automatically.

Important:

- The Compose `MYSQL_DATABASE` must match backend default: `blog_community`.
- If MySQL volume already contains data, init scripts will not re-run; schema changes must be applied manually.

## Environment Variables and Secrets

Backend configuration is driven by environment variables as defined in `blog-community-backend/src/main/resources/application.yml`.

Required secrets (generated on ECS and stored in `deploy/.env`, NOT committed):

- `MYSQL_PASSWORD` (MySQL root password)
- `REDIS_PASSWORD`
- `JWT_SECRET_KEY` (Sa-Token JWT)
- `AI_API_KEY` (DashScope)
- `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD` (business MinIO)
- `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` (backend MinIO credentials; MUST match MinIO root user/password)
  - Rationale: backend uses `MINIO_ACCESS_KEY/MINIO_SECRET_KEY` (via `application.yml`), while the MinIO server uses `MINIO_ROOT_USER/MINIO_ROOT_PASSWORD`.
  - For simplicity, set them to the same values.

Service connectivity variables (in `deploy/.env`):

- `MYSQL_HOST=mysql`
- `MYSQL_PORT=3306`
- `MYSQL_DATABASE=blog_community`
- `MYSQL_USERNAME=root`
- `REDIS_HOST=redis`
- `REDIS_PORT=6379`
- `MINIO_ENDPOINT=http://minio:9000`
- `MINIO_BUCKET_NAME=blog-community`
- `MILVUS_ENABLED=true`
- `MILVUS_HOST=milvus`
- `MILVUS_PORT=19530`
- `MILVUS_VECTOR_DIM=1024`

Recommended key generation strategy (run on ECS):

- Generate random secrets using `openssl rand -hex 32` (or longer for JWT if desired).

## Nginx Behavior

- Serve static frontend build output.
- Reverse proxy:
  - `^~ /api/` -> `http://backend:8084`.

Operational settings:

- `client_max_body_size 20m` to align with backend multipart limit.
- Preserve `Host` and `X-Forwarded-*` headers.

## Frontend Build and Runtime

Frontend is built into static assets using Vite production build. It uses relative API base `'/api'`, so no hard-coded host is required.

Recommended containerization approach:

- Multi-stage Dockerfile: build with Node, then serve with Nginx.

## Backend Containerization

Recommended containerization approach:

- Multi-stage Dockerfile: build JAR with Maven in builder stage, run with a minimal Java 17 runtime image.
- Container listens on `8084`.
- No host port mapping.

## Milvus Stack

Deployment mode:

- Milvus Standalone with dependencies in the same Compose project:
  - `etcd`
  - `milvus-minio` (internal-only; not the business MinIO)
  - `milvus`

Backend config:

- `MILVUS_ENABLED=true`
- Connect via `milvus:19530`.

## MinIO (Business) Setup

- Expose `9000` (S3) and `9001` (Console).
- Create bucket `blog-community` via `minio-init` job.
- Backend points to `http://minio:9000`.

## Operational Runbook (Scope for Implementation)

This spec covers design only. Implementation will include:

- Adding deployment files to the repo:
  - `docker-compose.yml`
  - `deploy/nginx/nginx.conf`
  - `deploy/mysql/initdb/full-schema-mysql8.sql` (copied from operator-provided SQL)
  - `deploy/.env.example` (safe template)
- On ECS:
  - Upload project tarball + SQL
  - Unpack into a deployment directory
  - Generate `deploy/.env` secrets
  - `docker compose up -d --build`
  - Verify via `curl` and browser

## Out of Scope

- Domain/HTTPS (can be added later with certbot + Nginx or a managed LB)
- High availability / multi-node setup
- Monitoring/alerts/log aggregation
