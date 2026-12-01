# 🧭 Software Engineer (SWE) Roadmap

> Lộ trình từ nền tảng đến nâng cao, kèm project xuyên suốt **TicketHub**.
> Tham khảo: SWEBOK v4, roadmap.sh (Backend, System Design), *Software Engineering at Google*, *Designing Data-Intensive Applications*.
> Thời gian dự kiến: **12–15 tháng** (≈ 2–3 giờ/ngày).

---

## Mục lục

1. [SWE khác Dev ở đâu?](#1-swe-khác-dev-ở-đâu)
2. [Tổng quan lộ trình](#2-tổng-quan-lộ-trình)
3. [Chi tiết từng giai đoạn](#3-chi-tiết-từng-giai-đoạn)
4. [Project xuyên suốt: TicketHub](#4-project-xuyên-suốt-tickethub)
5. [Tài liệu học](#5-tài-liệu-học)
6. [Cách học và theo dõi tiến độ](#6-cách-học-và-theo-dõi-tiến-độ)

---

## 1. SWE khác Dev ở đâu?

| | Developer | Software Engineer |
|---|---|---|
| Trọng tâm | Viết code cho tính năng chạy được | Hệ thống đúng, bền, mở rộng được, vận hành được lâu dài |
| Câu hỏi chính | "Làm sao cho nó chạy?" | "Vì sao chọn cách này? Trade-off là gì? Một năm nữa ai sửa được?" |
| Sản phẩm | Code | Code + yêu cầu + thiết kế + ADR + test plan + CI/CD + monitoring + postmortem |
| Phạm vi | Một tính năng | Toàn bộ vòng đời phần mềm (SDLC) |

> **SWE = lập trình + thời gian + quy mô + con người.**

---

## 2. Tổng quan lộ trình

| # | Giai đoạn | Thời lượng | Mức ưu tiên |
|---|---|---|---|
| 0 | Nền tảng khoa học máy tính | 2–3 tháng | ⭐⭐⭐ |
| 1 | Công cụ & thói quen làm nghề | Song song với GĐ 0 | ⭐⭐⭐ |
| 2 | Yêu cầu & quy trình phát triển | 3–4 tuần | ⭐⭐ |
| 3 | Thiết kế & kiến trúc phần mềm | 2 tháng | ⭐⭐⭐ (cốt lõi SWE) |
| 4 | Backend, API & dữ liệu | 2 tháng | ⭐⭐⭐ |
| 5 | Kiểm thử & chất lượng | 1–1,5 tháng | ⭐⭐⭐ (cốt lõi SWE) |
| 6 | DevOps & triển khai | 1–1,5 tháng | ⭐⭐ |
| 7 | Giám sát & độ tin cậy | 3–4 tuần | ⭐⭐ |
| 8 | Bảo mật | 3–4 tuần | ⭐⭐ |
| 9 | System design & khả năng mở rộng | 2 tháng | ⭐⭐⭐ |
| 10 | Kỹ năng mềm & tư duy kỹ sư | Liên tục | ⭐⭐⭐ |

```
GĐ0 ─► GĐ1 ─► GĐ2 ─► GĐ3 ─► GĐ4 ─► GĐ5 ─► GĐ6 ─► GĐ7 ─► GĐ8 ─► GĐ9
                                                                  │
                         GĐ10 (học liên tục suốt lộ trình) ◄──────┘
```

---

## 3. Chi tiết từng giai đoạn

### Giai đoạn 0 — Nền tảng khoa học máy tính (2–3 tháng)

**Mục tiêu:** hiểu máy tính hoạt động thế nào và viết code hiệu quả.

- [ ] Chọn **1 ngôn ngữ chính** và học sâu (Java / Go / C# / TypeScript)
- [ ] Độ phức tạp thuật toán: Big-O về thời gian và bộ nhớ
- [ ] Cấu trúc dữ liệu: array, linked list, stack, queue, hash map, tree, BST, heap, trie, graph
- [ ] Giải thuật: sorting, binary search, two pointers, sliding window, BFS/DFS, recursion, DP cơ bản, greedy
- [ ] OOP: đóng gói, kế thừa, đa hình, trừu tượng; composition over inheritance
- [ ] Hệ điều hành: process và thread, concurrency, race condition, deadlock, mutex/semaphore, bộ nhớ, I/O
- [ ] Mạng: mô hình TCP/IP, HTTP/1.1 vs HTTP/2, HTTPS/TLS, DNS, WebSocket
- [ ] Lý thuyết CSDL: mô hình quan hệ, chuẩn hóa (1NF–3NF), ACID

**Đầu ra:** giải 100–150 bài LeetCode (Easy/Medium); giải thích được điều gì xảy ra khi gõ URL vào trình duyệt.

---

### Giai đoạn 1 — Công cụ & thói quen làm nghề (song song)

- [ ] Git nâng cao: branch, merge vs rebase, cherry-pick, stash, resolve conflict
- [ ] Branching strategy: GitFlow vs trunk-based development
- [ ] Conventional Commits, Semantic Versioning
- [ ] Linux/CLI: file system, quyền, process, pipe, `grep`/`awk`/`sed`, shell script cơ bản
- [ ] IDE thành thạo: phím tắt, refactor tool, debugger (breakpoint, watch, step)
- [ ] Clean code: đặt tên, hàm nhỏ, tránh side effect, comment đúng chỗ
- [ ] Refactoring: nhận diện code smell, refactor an toàn có test
- [ ] Code review: checklist review, cách góp ý và nhận góp ý
- [ ] Đọc hiểu codebase lớn (đọc source của một thư viện open source)

**Đầu ra:** mọi project từ đây đều có Git history sạch, PR, README.

---

### Giai đoạn 2 — Yêu cầu & quy trình phát triển (3–4 tuần)

- [ ] SDLC và các mô hình: Waterfall, V-Model, Agile
- [ ] Scrum (sprint, backlog, ceremony) và Kanban
- [ ] Thu thập yêu cầu: phỏng vấn stakeholder, user story, use case
- [ ] Yêu cầu chức năng và **phi chức năng** (performance, availability, security, maintainability)
- [ ] Acceptance criteria (Given–When–Then)
- [ ] Viết **SRS/PRD** ngắn gọn
- [ ] Ước lượng: story point, planning poker; chia nhỏ task (work breakdown)
- [ ] Quản lý công việc với Jira / GitHub Projects / Linear

**Đầu ra:** một bản PRD và backlog hoàn chỉnh cho TicketHub.

---

### Giai đoạn 3 — Thiết kế & kiến trúc phần mềm (2 tháng) ⭐

- [ ] Nguyên lý: SOLID, DRY, KISS, YAGNI, Law of Demeter
- [ ] Coupling và cohesion; separation of concerns; dependency injection
- [ ] Design patterns (GoF):
  - [ ] Creational: Factory, Builder, Singleton
  - [ ] Structural: Adapter, Decorator, Facade, Proxy
  - [ ] Behavioral: Strategy, Observer, Command, State, Template Method
- [ ] Mô hình hóa: UML (class, sequence, state, activity), **C4 model**, ERD
- [ ] Kiến trúc:
  - [ ] Layered (N-tier)
  - [ ] Clean / Hexagonal / Onion Architecture
  - [ ] Modular Monolith
  - [ ] Microservices: lợi ích, chi phí, khi nào **không** nên dùng
  - [ ] Event-driven architecture
- [ ] Domain-Driven Design: ubiquitous language, bounded context, entity, value object, aggregate, domain event
- [ ] **ADR (Architecture Decision Record):** ghi quyết định kèm bối cảnh và trade-off
- [ ] Viết **design doc / RFC**

**Đầu ra:** sơ đồ C4, ERD, 3–5 ADR cho TicketHub.

---

### Giai đoạn 4 — Backend, API & dữ liệu (2 tháng)

**API**
- [ ] REST: resource naming, HTTP method/status, versioning, pagination, filtering, xử lý lỗi chuẩn (RFC 7807)
- [ ] OpenAPI/Swagger; API-first design
- [ ] Giới thiệu gRPC, GraphQL, Webhook

**Database**
- [ ] SQL nâng cao: JOIN, subquery, window function, CTE
- [ ] Index (B-tree, composite, covering), đọc `EXPLAIN ANALYZE`
- [ ] Transaction, isolation level, các hiện tượng dirty/non-repeatable/phantom read
- [ ] Locking: optimistic vs pessimistic, `SELECT ... FOR UPDATE`
- [ ] Migration (Flyway / Liquibase / Prisma migrate)
- [ ] NoSQL: document, key-value, wide-column; khi nào dùng loại nào

**Hiệu năng & bất đồng bộ**
- [ ] Caching với Redis: cache-aside, write-through, TTL, cache invalidation, cache stampede
- [ ] Message queue: RabbitMQ / Kafka; at-least-once, dead letter queue
- [ ] Idempotency key, retry với backoff, timeout
- [ ] Background job, scheduler

**Đầu ra:** API TicketHub chạy được, có spec OpenAPI.

---

### Giai đoạn 5 — Kiểm thử & chất lượng (1–1,5 tháng) ⭐

- [ ] Test pyramid: unit, integration, E2E
- [ ] Unit test: AAA pattern, mock / stub / fake / spy
- [ ] TDD (red → green → refactor)
- [ ] Integration test với **Testcontainers**
- [ ] E2E test (Playwright / Cypress)
- [ ] Contract testing (Pact)
- [ ] Load / stress test (k6, JMeter)
- [ ] Phân tích tĩnh: linter, SonarQube, quality gate
- [ ] Coverage: ý nghĩa và giới hạn; mutation testing
- [ ] Viết **test plan**, test case; Definition of Done

**Đầu ra:** coverage ≥ 70% cho domain logic; có test concurrency chống bán trùng ghế.

---

### Giai đoạn 6 — DevOps & triển khai (1–1,5 tháng)

- [ ] Docker: image, layer, multi-stage build, Docker Compose
- [ ] CI/CD với GitHub Actions: lint → test → build → scan → deploy
- [ ] Quản lý môi trường: dev / staging / production; 12-Factor App
- [ ] Cloud cơ bản (AWS hoặc GCP): VM, managed DB, object storage, VPC, IAM
- [ ] Kubernetes cơ bản: Pod, Deployment, Service, Ingress, ConfigMap, Secret
- [ ] Infrastructure as Code: Terraform
- [ ] Chiến lược deploy: rolling, blue-green, canary; feature flag; rollback

**Đầu ra:** mỗi lần merge vào `main` là TicketHub tự động lên staging.

---

### Giai đoạn 7 — Giám sát & độ tin cậy (3–4 tuần)

- [ ] Structured logging, correlation ID
- [ ] Metrics: Prometheus + Grafana; RED và USE method
- [ ] Distributed tracing: OpenTelemetry + Jaeger/Tempo
- [ ] Health check, readiness/liveness probe
- [ ] Alerting hợp lý (tránh alert fatigue)
- [ ] SLI / SLO / SLA, error budget
- [ ] Quy trình xử lý sự cố, on-call, **postmortem không đổ lỗi**
- [ ] Runbook

**Đầu ra:** dashboard Grafana, SLO cho API đặt vé, một runbook.

---

### Giai đoạn 8 — Bảo mật (3–4 tuần)

- [ ] OWASP Top 10: injection, XSS, CSRF, SSRF, broken access control…
- [ ] Authentication: session vs JWT, refresh token, OAuth2 / OIDC
- [ ] Authorization: RBAC, ABAC
- [ ] Hashing mật khẩu (bcrypt / argon2), mã hóa dữ liệu nhạy cảm
- [ ] Quản lý secret (Vault, secret manager của cloud); không commit secret
- [ ] Bảo mật API: rate limit, validate input, CORS, xác thực chữ ký webhook
- [ ] Dependency scanning (Dependabot, Trivy), SAST
- [ ] Threat modeling (STRIDE)

**Đầu ra:** threat model và checklist OWASP cho TicketHub.

---

### Giai đoạn 9 — System design & khả năng mở rộng (2 tháng)

- [ ] Scale dọc và scale ngang; stateless service
- [ ] Load balancer, reverse proxy, CDN
- [ ] Replication (leader–follower), sharding/partitioning
- [ ] Định lý CAP, PACELC; strong vs eventual consistency
- [ ] Rate limiting (token bucket, sliding window)
- [ ] Resilience: circuit breaker, bulkhead, retry, fallback
- [ ] Pattern phân tán: Saga, Transactional Outbox, CQRS, event sourcing
- [ ] Ước lượng nhanh (back-of-the-envelope): QPS, storage, bandwidth
- [ ] Luyện bài system design: URL shortener, chat app, news feed, ticket booking, notification system

**Đầu ra:** design doc "Scaling TicketHub cho flash sale", kèm kết quả load test.

---

### Giai đoạn 10 — Kỹ năng mềm & tư duy kỹ sư (liên tục)

- [ ] Viết tài liệu kỹ thuật: README, design doc, RFC, ADR, runbook, postmortem
- [ ] Giao tiếp với PM, designer, QA; đàm phán phạm vi và deadline
- [ ] Ra quyết định theo trade-off, trình bày được lý do
- [ ] Quản lý technical debt
- [ ] Dùng AI coding tool có kiểm soát: review output, test kỹ, biết giới hạn
- [ ] Mentoring, chia sẻ kiến thức (blog, tech talk)
- [ ] Đóng góp open source

---

## 4. Project xuyên suốt: TicketHub

### 4.1. Giới thiệu

**TicketHub** là nền tảng đặt vé sự kiện (concert, hội thảo):
- Người tổ chức tạo sự kiện, sơ đồ ghế, loại vé
- Khách hàng chọn ghế, giữ ghế, thanh toán, nhận vé QR
- Nhân viên check-in bằng QR

**Vì sao chọn đề tài này:**
- Nhiều người tranh mua cùng một ghế → **concurrency**, chống bán trùng
- Thanh toán → **idempotency**, xử lý lỗi, webhook
- Gửi email/thông báo → **xử lý bất đồng bộ**
- Mở bán vé hot → **lưu lượng tăng đột biến**, cần scale

### 4.2. Tech stack gợi ý

| Thành phần | Lựa chọn |
|---|---|
| Backend | Spring Boot (Java) / NestJS (TypeScript) / Go |
| Database | PostgreSQL |
| Cache / lock | Redis |
| Queue | RabbitMQ hoặc Kafka |
| Test | JUnit/Jest + Testcontainers + k6 |
| DevOps | Docker, GitHub Actions, Terraform, (K8s) |
| Observability | Prometheus, Grafana, OpenTelemetry |
| Frontend | Đơn giản (React/Next.js), không phải trọng tâm |

### 4.3. Các mốc (milestone)

| Mốc | Giai đoạn | Việc làm | Sản phẩm SWE phải có |
|---|---|---|---|
| **M0** | 0–1 | Khởi tạo repo, quy ước commit/branch; CLI mô phỏng sơ đồ ghế (dùng DSA) | README, CONTRIBUTING.md |
| **M1** | 2 | Phân tích nghiệp vụ, viết user story, NFR (vd: 1.000 req/s khi mở bán) | PRD/SRS, backlog |
| **M2** | 3 | Thiết kế modular monolith: Event, Booking, Payment, User, Notification | Sơ đồ C4, ERD, sequence diagram, 3–5 ADR |
| **M3** | 4 | REST API; giữ ghế 10 phút bằng Redis TTL; chống bán trùng bằng locking | OpenAPI spec, migration |
| **M4** | 5 | Unit + integration test; test 100 người mua cùng 1 ghế | Test plan, coverage report, quality gate |
| **M5** | 6 | Docker hóa, CI/CD, deploy staging lên cloud | Workflow CI, môi trường staging |
| **M6** | 4 + 7 | Gửi email/thông báo qua queue; log, metrics, tracing | Dashboard Grafana, SLO, runbook |
| **M7** | 8 | JWT/OAuth2, RBAC, rate limit, webhook thanh toán có chữ ký | Threat model, checklist OWASP |
| **M8** | 9 | Tách Payment service, Saga + Outbox, cache, load test flash sale | Design doc scaling, báo cáo load test |
| **M9** | 10 | Gây lỗi có chủ đích (chaos), viết postmortem, tổng kết | Postmortem, blog/slide, portfolio |

### 4.4. Cấu trúc repo gợi ý

```
tickethub/
├── docs/
│   ├── prd.md
│   ├── architecture/        # C4, ERD, sequence diagrams
│   ├── adr/                 # 0001-chon-modular-monolith.md, ...
│   ├── test-plan.md
│   ├── runbooks/
│   └── postmortems/
├── src/
│   ├── event/
│   ├── booking/
│   ├── payment/
│   ├── user/
│   └── notification/
├── tests/
│   ├── unit/
│   ├── integration/
│   └── load/                # k6 scripts
├── infra/                   # Dockerfile, docker-compose, terraform, k8s
├── .github/workflows/
└── README.md
```

### 4.5. Mẫu ADR

```markdown
# ADR-0001: Chọn Modular Monolith thay vì Microservices

## Bối cảnh
Team 1 người, chưa có nhu cầu scale từng phần độc lập...

## Quyết định
Dùng modular monolith, ranh giới module theo bounded context...

## Hệ quả
+ Deploy đơn giản, debug dễ
- Phải giữ kỷ luật ranh giới module; tách service sau sẽ tốn công
```

---

## 5. Tài liệu học

### Sách
| Chủ đề | Sách |
|---|---|
| Tư duy nghề | *The Pragmatic Programmer* — Hunt & Thomas |
| Code & thiết kế | *A Philosophy of Software Design* — John Ousterhout |
| Refactoring | *Refactoring* — Martin Fowler |
| Kiến trúc | *Fundamentals of Software Architecture* — Richards & Ford |
| Kiến trúc | *Clean Architecture* — Robert C. Martin |
| DDD | *Domain-Driven Design Distilled* — Vaughn Vernon |
| Dữ liệu & phân tán | *Designing Data-Intensive Applications* — Martin Kleppmann ⭐ |
| Quy trình kỹ thuật | *Software Engineering at Google* |
| Vận hành | *Site Reliability Engineering* — Google (đọc miễn phí online) |
| System design | *System Design Interview* Vol 1 & 2 — Alex Xu |

### Nguồn online
- roadmap.sh — Backend, System Design, Software Architect
- SWEBOK v4 (IEEE Computer Society)
- OWASP Top 10
- refactoring.guru — design patterns
- LeetCode / NeetCode — DSA
- ByteByteGo — system design
- 200lab.io — bài viết và khóa học tiếng Việt

---

## 6. Cách học và theo dõi tiến độ

1. **Học → làm ngay:** xong mỗi giai đoạn là hoàn thành một mốc TicketHub.
2. **Làm như team thật:** mở issue, tạo PR, tự review, viết ADR trước khi code.
3. **Mỗi tuần:** 1 bài ghi chú hoặc blog ngắn về điều đã học.
4. **Mỗi tháng:** tự đánh giá bằng checklist trong file này và cập nhật tiến độ.
5. **Song song:** 3–5 bài DSA mỗi tuần để giữ phong độ phỏng vấn.

### Bảng theo dõi

| Giai đoạn | Bắt đầu | Kết thúc | Mốc TicketHub | Trạng thái |
|---|---|---|---|---|
| 0–1 | | | M0 | ⬜ |
| 2 | | | M1 | ⬜ |
| 3 | | | M2 | ⬜ |
| 4 | | | M3 | ⬜ |
| 5 | | | M4 | ⬜ |
| 6 | | | M5 | ⬜ |
| 7 | | | M6 | ⬜ |
| 8 | | | M7 | ⬜ |
| 9 | | | M8 | ⬜ |
| 10 | | | M9 | ⬜ |

> ⬜ Chưa bắt đầu · 🟨 Đang làm · ✅ Hoàn thành
