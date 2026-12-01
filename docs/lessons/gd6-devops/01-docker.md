# G6.01 — Docker: container, image, Compose

> Mức: 🟢 · Đọc trong: 40 phút · Học trước: M5 · Roadmap: GĐ6 "Docker, Docker Compose"

## Vì sao cần?

"Máy em chạy được mà!" Máy bạn có JDK 25, máy bạn kia JDK 21; staging có PostgreSQL 15, production có 17. **Container** đóng gói ứng dụng **cùng mọi thứ nó cần** (runtime, thư viện, cấu hình mặc định) thành một gói chạy giống nhau ở mọi nơi.

## 1. Container khác máy ảo thế nào?

```
Máy ảo (VM)                         Container
┌───────┐┌───────┐                  ┌───────┐┌───────┐
│ App A ││ App B │                  │ App A ││ App B │
│ Libs  ││ Libs  │                  │ Libs  ││ Libs  │
│Guest OS│Guest OS│                 └───────┘└───────┘
└───────┘└───────┘                  ┌─────────────────┐
┌─────────────────┐                 │ Container runtime│
│   Hypervisor    │                 ├─────────────────┤
├─────────────────┤                 │ Kernel host (chung)│
│     Host OS     │                 └─────────────────┘
└─────────────────┘
```

- VM: mỗi máy ảo có **nhân hệ điều hành riêng** → nặng (GB), khởi động chậm (phút).
- Container: **dùng chung kernel** với máy chủ, chỉ **cô lập** tiến trình → nhẹ (MB), khởi động trong giây.

Cô lập nhờ hai tính năng của Linux kernel ([G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)):
- **Namespaces**: mỗi container thấy cây tiến trình, mạng, hệ thống file **riêng**.
- **cgroups**: giới hạn CPU, RAM cho mỗi container.

Hệ quả: container **không** cô lập mạnh bằng VM (chung kernel); chạy container trên Windows/macOS thật ra là chạy trong một VM Linux nhỏ (Docker Desktop/WSL2).

## 2. Image, container, registry

| Khái niệm | Giống như |
|---|---|
| **Image** | "Khuôn" chỉ đọc: hệ thống file + lệnh khởi động. Gồm nhiều **layer** xếp chồng |
| **Container** | Một **phiên chạy** của image (như object với class) |
| **Registry** | Kho chứa image: Docker Hub, GitHub Container Registry (ghcr.io) |
| **Tag** | Nhãn phiên bản: `tickethub:1.2.0`, `tickethub:sha-5b45b3b` |

```bash
docker pull postgres:17-alpine
docker run -d --name db -e POSTGRES_PASSWORD=dev -p 5432:5432 postgres:17-alpine
docker ps                 # container đang chạy
docker logs -f db         # xem log
docker exec -it db psql -U postgres
docker stop db && docker rm db
```

## 3. Dockerfile cho TicketHub

```dockerfile
# ---- Giai đoạn 1: build ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline          # layer dependency: cache nếu pom không đổi
COPY src/ src/
RUN ./mvnw -q -DskipTests package            # test đã chạy ở CI

# ---- Giai đoạn 2: chạy ----
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /src/target/tickethub-*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
```

Các ý quan trọng:
- **Multi-stage build**: image cuối chỉ có JRE + jar, không có JDK, Maven, mã nguồn → nhỏ hơn, ít lỗ hổng hơn.
- **Thứ tự layer**: thứ ít thay đổi (dependency) đặt trước, thứ hay thay đổi (mã nguồn) đặt sau → build lại nhanh nhờ cache.
- **Không chạy bằng root** (`USER app`) ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)).
- `-XX:MaxRAMPercentage`: JVM tôn trọng giới hạn RAM của container.
- `.dockerignore`: loại `target/`, `.git/`, `.idea/` khỏi build context.
- **Không** đưa secret vào image (`ENV DB_PASSWORD=...` nằm vĩnh viễn trong layer) ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

## 4. Dữ liệu và mạng

- Container là **tạm thời**: xóa container là mất dữ liệu ghi bên trong. Dữ liệu cần giữ → **volume**.
- Các container trong cùng network gọi nhau bằng **tên service** (`db:5432`), không phải `localhost`.

## 5. Docker Compose: chạy cả hệ thống ở máy dev

```yaml
# compose.yaml
services:
  app:
    build: .
    ports: ["8080:8080"]
    environment:
      DB_URL: jdbc:postgresql://db:5432/tickethub
      DB_USER: tickethub
      DB_PASSWORD: dev-only           # chỉ cho máy dev
      REDIS_HOST: redis
    depends_on:
      db: { condition: service_healthy }
      redis: { condition: service_started }

  db:
    image: postgres:17-alpine
    environment:
      POSTGRES_DB: tickethub
      POSTGRES_USER: tickethub
      POSTGRES_PASSWORD: dev-only
    volumes: ["pgdata:/var/lib/postgresql/data"]
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U tickethub"]
      interval: 5s
      retries: 10

  redis:
    image: redis:7-alpine

volumes:
  pgdata:
```

```bash
docker compose up -d --build     # chạy tất cả
docker compose logs -f app
docker compose down              # dừng (giữ volume); thêm -v để xóa dữ liệu
```

Người mới vào dự án: `git clone` + `docker compose up` là có hệ thống chạy được. Đây là trải nghiệm onboarding tốt.

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M3 | `compose.yaml` cho PostgreSQL ở máy dev |
| M5 | Dockerfile multi-stage; CI build image, đẩy lên ghcr.io với tag là SHA commit |
| M6 | Thêm Redis, RabbitMQ vào Compose |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Image 800MB có JDK + Maven + mã nguồn | Multi-stage, image JRE |
| Mỗi lần sửa code lại tải hết dependency | Copy `pom.xml` và tải dependency trước khi copy `src/` |
| Dùng tag `latest` trên production | Tag cố định (SHA/phiên bản) để biết chính xác đang chạy gì và rollback được |
| App gọi `localhost:5432` từ trong container | Dùng tên service `db` |
| Mất dữ liệu sau `docker compose down -v` | Hiểu volume; `-v` xóa volume |
| Chạy bằng root | `USER` không phải root |

## Tóm tắt

- Container: cô lập tiến trình bằng namespaces + cgroups, chung kernel, nhẹ.
- Image (layer, chỉ đọc) → container (phiên chạy) → registry (kho).
- Dockerfile tốt: multi-stage, layer có thứ tự, không root, không secret.
- Compose: chạy app + DB + Redis bằng một lệnh ở máy dev.

## Bài tập

1. Viết `.dockerignore` cho TicketHub.
2. Vì sao `COPY . .` đặt ở đầu Dockerfile làm build chậm?
3. Chạy PostgreSQL bằng `docker run`, tạo bảng, xóa container, chạy lại. Dữ liệu còn không? Sửa thế nào để giữ được?

<details>
<summary>Xem đáp án</summary>

1. ```
   target/
   .git/
   .idea/
   *.iml
   .vscode/
   docs/
   ```
2. Bất kỳ file nào thay đổi (kể cả README) cũng làm cache của layer đó và mọi layer sau mất hiệu lực → phải tải lại dependency và build lại từ đầu.
3. Không còn (dữ liệu nằm trong lớp ghi của container). Thêm volume: `docker run -v pgdata:/var/lib/postgresql/data ...`.

</details>

## Đọc thêm

- docs.docker.com: "Dockerfile best practices", "Multi-stage builds"
- *Docker Deep Dive* (Nigel Poulton)
