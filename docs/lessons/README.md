# 📚 Bộ bài học Software Engineer — đồng hành cùng TicketHub

Bộ bài học này phủ **toàn bộ 10 giai đoạn** trong [SWE Roadmap](../SWE-Roadmap.md). Mỗi bài gắn với một phần cụ thể của project TicketHub, để học xong là dùng được ngay.

## Cách đọc

- **Đừng đọc từ đầu đến cuối một mạch.** Đọc theo cột **"Học trước"**: sắp làm story nào thì đọc bài của story đó.
- Ký hiệu mức ưu tiên:
  - 🟢 **Cần ngay**: dùng trong mốc M0 (CLI) đang làm
  - 🟡 **Cần ở mốc sau**: đọc khi tới mốc M1–M9
  - ⚪ **Bổ trợ**: đọc khi rảnh, mở rộng hiểu biết
- Mỗi bài đi theo cùng một mạch: *Mục tiêu bài học → Bài toán trong TicketHub (thử cách ngây thơ, xem nó hỏng ra sao) → Ví dụ đời thường → Khái niệm, đi từng bước, có ✅ tự kiểm tra xen giữa → Bên trong chạy thế nào → Luyện tập (đáp án ẩn) → Áp dụng vào story (quyết định thiết kế, test case) → Sai lầm hay gặp → Câu hỏi phỏng vấn → Ôn tập (tóm tắt, flashcard)*. Chi tiết và cách học với cấu trúc này: [Bài 0.0](00-bat-dau/00-cach-hoc.md).
- Lời giải và code mẫu của story luôn nằm trong mục ẩn **"chỉ mở sau khi tự làm"**. Mở ra để so sánh, không phải để chép.
- Mọi đoạn code có in kết quả trong bài đều đã được chạy thật (JDK 21). Chỗ nào chỉ là minh họa hoặc chưa chạy được thì bài ghi rõ.
- Bắt đầu bằng [Bài 0.0 — Cách học với bộ bài này](00-bat-dau/00-cach-hoc.md).

---

## Phần 0 — Bắt đầu

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [0.0](00-bat-dau/00-cach-hoc.md) | Cách học với bộ bài này | 🟢 | Ngay bây giờ |
| [0.1](00-bat-dau/01-buc-tranh-tong.md) | Bức tranh tổng: phần mềm được làm ra thế nào, TicketHub đang ở đâu | 🟢 | Ngay bây giờ |

## Giai đoạn 0 — Nền tảng khoa học máy tính

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G0.01](gd0-nen-tang/01-java-hien-dai.md) | Java hiện đại cho project: class, record, enum, interface, generics, collections, Optional | 🟢 | DOM-05 |
| [G0.02](gd0-nen-tang/02-oop.md) | OOP: đóng gói, kế thừa, đa hình, trừu tượng, composition | 🟢 | DOM-04, DOM-05 |
| [G0.03](gd0-nen-tang/03-value-object-entity.md) | Value object, entity, bất biến | 🟢 | Đọc lại DOM-02 |
| [G0.04](gd0-nen-tang/04-big-o.md) | Big-O: đo độ phức tạp thời gian và bộ nhớ | 🟢 | SEAT-01 |
| [G0.05](gd0-nen-tang/05-mang-danh-sach.md) | Array, mảng 2 chiều, ArrayList, linked list | 🟢 | SEAT-01, SEAT-02 |
| [G0.06](gd0-nen-tang/06-stack-queue.md) | Stack và queue | 🟢 | SEAT-07, SEAT-08 |
| [G0.07](gd0-nen-tang/07-hash-map-set.md) | Hash map và hash set | 🟢 | SEAT-01 |
| [G0.08](gd0-nen-tang/08-cay-bst.md) | Tree và cây nhị phân tìm kiếm (BST) | ⚪ | — |
| [G0.09](gd0-nen-tang/09-heap.md) | Heap và priority queue | 🟢 | SEAT-03 |
| [G0.10](gd0-nen-tang/10-trie.md) | Trie | 🟢 | SEAT-06 |
| [G0.11](gd0-nen-tang/11-graph.md) | Graph, BFS, DFS, Dijkstra | 🟢 | SEAT-09 |
| [G0.12](gd0-nen-tang/12-sap-xep-tim-kiem.md) | Sắp xếp và tìm kiếm nhị phân | 🟢 | SEAT-06 |
| [G0.13](gd0-nen-tang/13-ky-thuat-giai-thuat.md) | Two pointers, sliding window, đệ quy, quy hoạch động, tham lam | 🟢 | SEAT-05 |
| [G0.14](gd0-nen-tang/14-he-dieu-hanh.md) | Hệ điều hành: process, thread, bộ nhớ, I/O | 🟢 | CONC-01 |
| [G0.15](gd0-nen-tang/15-concurrency.md) | Concurrency: race condition, mutex, semaphore, deadlock, CAS | 🟢 | CONC-01 → CONC-03 |
| [G0.16](gd0-nen-tang/16-mang-may-tinh.md) | Mạng: TCP/IP, HTTP, HTTPS/TLS, DNS, WebSocket, gõ URL thì chuyện gì xảy ra | 🟡 | M3 |
| [G0.17](gd0-nen-tang/17-ly-thuyet-csdl.md) | Lý thuyết CSDL: mô hình quan hệ, chuẩn hóa, ACID | 🟡 | M3 |

## Giai đoạn 1 — Công cụ và thói quen làm nghề

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G1.01](gd1-cong-cu/01-git-co-ban.md) | Git cơ bản: commit, branch, remote | 🟢 | Ngay |
| [G1.02](gd1-cong-cu/02-git-nang-cao.md) | Git nâng cao: merge vs rebase, squash, cherry-pick, stash, giải quyết conflict | 🟢 | Story đầu tiên tự làm |
| [G1.03](gd1-cong-cu/03-branching-commit.md) | GitFlow vs trunk-based, Conventional Commits, Semantic Versioning | 🟢 | Đọc lại ADR-0001 |
| [G1.04](gd1-cong-cu/04-maven.md) | Maven: build tool, lifecycle, dependency, plugin | 🟢 | Ngay |
| [G1.05](gd1-cong-cu/05-ci.md) | CI với GitHub Actions | 🟢 | Đọc lại INF-04 |
| [G1.06](gd1-cong-cu/06-linux-cli.md) | Linux/CLI: file, quyền, process, pipe, grep/awk/sed, shell script | ⚪ | — |
| [G1.07](gd1-cong-cu/07-ide-debugger.md) | IDE và debugger | 🟢 | SEAT-01 |
| [G1.08](gd1-cong-cu/08-clean-code.md) | Clean code | 🟢 | DOM-05 |
| [G1.09](gd1-cong-cu/09-refactoring.md) | Refactoring và code smell | 🟢 | SEAT-02 |
| [G1.10](gd1-cong-cu/10-code-review.md) | Code review | 🟢 | PR đầu tiên tự làm |
| [G1.11](gd1-cong-cu/11-doc-codebase.md) | Đọc hiểu codebase lớn | ⚪ | — |

## Giai đoạn 2 — Yêu cầu và quy trình phát triển

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G2.01](gd2-quy-trinh/01-sdlc.md) | SDLC: Waterfall, V-Model, Agile | 🟢 | Ngay |
| [G2.02](gd2-quy-trinh/02-scrum-kanban.md) | Scrum và Kanban | 🟢 | Đọc lại board đang dùng |
| [G2.03](gd2-quy-trinh/03-yeu-cau.md) | Yêu cầu: stakeholder, user story, use case, chức năng và phi chức năng, acceptance criteria | 🟡 | M1 |
| [G2.04](gd2-quy-trinh/04-prd-srs.md) | Viết PRD/SRS | 🟡 | M1 |
| [G2.05](gd2-quy-trinh/05-uoc-luong.md) | Ước lượng: story point, planning poker, chia nhỏ việc, công cụ quản lý | 🟢 | Lập kế hoạch Sprint 3 |

## Giai đoạn 3 — Thiết kế và kiến trúc phần mềm

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G3.01](gd3-thiet-ke/01-nguyen-ly.md) | SOLID, DRY, KISS, YAGNI, Law of Demeter, coupling và cohesion | 🟢 | DOM-05 |
| [G3.02](gd3-thiet-ke/02-dependency-injection.md) | Dependency injection và dependency inversion | 🟢 | DOM-05 |
| [G3.03](gd3-thiet-ke/03-pattern-creational.md) | Pattern khởi tạo: Factory, Builder, Singleton | ⚪ | — |
| [G3.04](gd3-thiet-ke/04-pattern-structural.md) | Pattern cấu trúc: Adapter, Decorator, Facade, Proxy | 🟡 | M2 |
| [G3.05](gd3-thiet-ke/05-pattern-behavioral.md) | Pattern hành vi: Strategy, Observer, Command, State, Template Method | 🟢 | DOM-04, SEAT-08 |
| [G3.06](gd3-thiet-ke/06-uml-c4-erd.md) | Mô hình hóa: UML, C4, ERD | 🟢 | Đọc lại DOM-01 |
| [G3.07](gd3-thiet-ke/07-kien-truc-phan-tang.md) | Kiến trúc phân tầng, Clean, Hexagonal, Onion | 🟢 | DOM-05 |
| [G3.08](gd3-thiet-ke/08-monolith-microservices.md) | Modular monolith, microservices, event-driven | 🟡 | M2, M8 |
| [G3.09](gd3-thiet-ke/09-ddd.md) | Domain-Driven Design | 🟢 | SEAT-01 |
| [G3.10](gd3-thiet-ke/10-adr-design-doc.md) | ADR, design doc, RFC | 🟢 | DOM-05 |

## Giai đoạn 4 — Backend, API và dữ liệu

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G4.01](gd4-backend/01-rest-api.md) | Thiết kế REST API | 🟡 | M3 |
| [G4.02](gd4-backend/02-openapi-grpc-graphql.md) | OpenAPI, API-first, gRPC, GraphQL, webhook | 🟡 | M3 |
| [G4.03](gd4-backend/03-spring-boot.md) | Spring Boot cơ bản | 🟡 | M3 |
| [G4.04](gd4-backend/04-sql.md) | SQL nâng cao: JOIN, subquery, window function, CTE | 🟡 | M3 |
| [G4.05](gd4-backend/05-index.md) | Index và đọc query plan | 🟡 | M3 |
| [G4.06](gd4-backend/06-transaction.md) | Transaction và isolation level | 🟡 | M3 |
| [G4.07](gd4-backend/07-locking-db.md) | Locking trong database: optimistic vs pessimistic | 🟡 | M3 |
| [G4.08](gd4-backend/08-migration.md) | Database migration | 🟡 | M3 |
| [G4.09](gd4-backend/09-nosql.md) | NoSQL | 🟡 | M3 |
| [G4.10](gd4-backend/10-caching-redis.md) | Caching với Redis | 🟡 | M3 |
| [G4.11](gd4-backend/11-message-queue.md) | Message queue và background job | 🟡 | M6 |
| [G4.12](gd4-backend/12-idempotency-retry.md) | Idempotency, retry, timeout | 🟢 | SEAT-04 |

## Giai đoạn 5 — Kiểm thử và chất lượng

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G5.01](gd5-kiem-thu/01-unit-test.md) | Test pyramid, unit test, AAA, test double | 🟢 | Ngay |
| [G5.02](gd5-kiem-thu/02-tdd.md) | TDD: red → green → refactor | 🟢 | SEAT-01 |
| [G5.03](gd5-kiem-thu/03-integration-test.md) | Integration test với Testcontainers | 🟡 | M4 |
| [G5.04](gd5-kiem-thu/04-e2e-contract-load.md) | E2E, contract test, load test | 🟡 | M4, M8 |
| [G5.05](gd5-kiem-thu/05-chat-luong-code.md) | Phân tích tĩnh, coverage, mutation testing | 🟢 | Đọc lại DOM-03 |
| [G5.06](gd5-kiem-thu/06-test-plan.md) | Test plan, test case, Definition of Done | 🟡 | M4 |

## Giai đoạn 6 — DevOps và triển khai

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G6.01](gd6-devops/01-docker.md) | Docker và Docker Compose | 🟡 | M5 |
| [G6.02](gd6-devops/02-ci-cd.md) | CI/CD đầy đủ: build → test → scan → deploy | 🟡 | M5 |
| [G6.03](gd6-devops/03-moi-truong-12factor.md) | Môi trường dev/staging/production, 12-Factor App | 🟡 | M5 |
| [G6.04](gd6-devops/04-cloud.md) | Cloud cơ bản | 🟡 | M5 |
| [G6.05](gd6-devops/05-kubernetes-terraform.md) | Kubernetes và Terraform | 🟡 | M5 |
| [G6.06](gd6-devops/06-chien-luoc-deploy.md) | Chiến lược deploy, feature flag, rollback | 🟡 | M5 |

## Giai đoạn 7 — Giám sát và độ tin cậy

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G7.01](gd7-giam-sat/01-logging.md) | Logging có cấu trúc, correlation ID | 🟢 | INF-07 |
| [G7.02](gd7-giam-sat/02-metrics-tracing.md) | Metrics và distributed tracing | 🟡 | M6 |
| [G7.03](gd7-giam-sat/03-health-alerting.md) | Health check và alerting | 🟡 | M6 |
| [G7.04](gd7-giam-sat/04-slo.md) | SLI, SLO, SLA, error budget | 🟡 | M6 |
| [G7.05](gd7-giam-sat/05-su-co-postmortem.md) | Xử lý sự cố, postmortem, runbook | 🟡 | M6, M9 |

## Giai đoạn 8 — Bảo mật

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G8.01](gd8-bao-mat/01-owasp.md) | OWASP Top 10 | 🟡 | M7 |
| [G8.02](gd8-bao-mat/02-authentication.md) | Xác thực: session, JWT, OAuth2/OIDC | 🟡 | M7 |
| [G8.03](gd8-bao-mat/03-authorization.md) | Phân quyền: RBAC, ABAC | 🟡 | M7 |
| [G8.04](gd8-bao-mat/04-ma-hoa-secret.md) | Hash mật khẩu, mã hóa, quản lý secret | 🟡 | M7 |
| [G8.05](gd8-bao-mat/05-bao-mat-api-supply-chain.md) | Bảo mật API, dependency scanning, SAST | 🟡 | M7 |
| [G8.06](gd8-bao-mat/06-threat-modeling.md) | Threat modeling (STRIDE) | 🟡 | M7 |

## Giai đoạn 9 — System design và khả năng mở rộng

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G9.01](gd9-system-design/01-scale.md) | Scale dọc/ngang, stateless, load balancer, reverse proxy, CDN | 🟡 | M8 |
| [G9.02](gd9-system-design/02-replication-sharding.md) | Replication và sharding | 🟡 | M8 |
| [G9.03](gd9-system-design/03-cap-consistency.md) | CAP, PACELC, các mức nhất quán | 🟡 | M8 |
| [G9.04](gd9-system-design/04-rate-limiting-resilience.md) | Rate limiting và resilience | 🟡 | M8 |
| [G9.05](gd9-system-design/05-pattern-phan-tan.md) | Saga, Outbox, CQRS, event sourcing | 🟡 | M8 |
| [G9.06](gd9-system-design/06-uoc-luong-luyen-de.md) | Ước lượng nhanh và luyện đề system design | 🟡 | M8 |

## Giai đoạn 10 — Kỹ năng mềm và tư duy kỹ sư

| Bài | Chủ đề | Mức | Học trước |
|---|---|---|---|
| [G10.01](gd10-ky-nang-mem/01-viet-tai-lieu.md) | Viết tài liệu kỹ thuật | 🟢 | Ngay |
| [G10.02](gd10-ky-nang-mem/02-giao-tiep.md) | Giao tiếp và đàm phán phạm vi | ⚪ | — |
| [G10.03](gd10-ky-nang-mem/03-trade-off-tech-debt.md) | Ra quyết định theo trade-off, quản lý nợ kỹ thuật | 🟢 | DOM-05 |
| [G10.04](gd10-ky-nang-mem/04-ai-coding-tools.md) | Dùng AI coding tool có kiểm soát | 🟢 | Ngay |
| [G10.05](gd10-ky-nang-mem/05-mentoring-open-source.md) | Mentoring, chia sẻ kiến thức, đóng góp open source | ⚪ | — |

---

## Lộ trình đọc gợi ý cho Sprint 2 (đang chạy)

1. [0.0 Cách học](00-bat-dau/00-cach-hoc.md) → [0.1 Bức tranh tổng](00-bat-dau/01-buc-tranh-tong.md)
2. [G1.01 Git cơ bản](gd1-cong-cu/01-git-co-ban.md) → [G1.04 Maven](gd1-cong-cu/04-maven.md)
3. [G0.03 Value object, entity](gd0-nen-tang/03-value-object-entity.md) → [G5.01 Unit test](gd5-kiem-thu/01-unit-test.md)
4. Trước DOM-05: [G0.02 OOP](gd0-nen-tang/02-oop.md) → [G3.01 Nguyên lý thiết kế](gd3-thiet-ke/01-nguyen-ly.md) → [G3.02 Dependency injection](gd3-thiet-ke/02-dependency-injection.md) → [G3.07 Kiến trúc phân tầng](gd3-thiet-ke/07-kien-truc-phan-tang.md)
5. Trước SEAT-01: [G0.04 Big-O](gd0-nen-tang/04-big-o.md) → [G0.05 Mảng](gd0-nen-tang/05-mang-danh-sach.md) → [G0.07 Hash map](gd0-nen-tang/07-hash-map-set.md) → [G3.09 DDD](gd3-thiet-ke/09-ddd.md)
6. Trước SEAT-03: [G0.09 Heap](gd0-nen-tang/09-heap.md)
7. Trước SEAT-04: [G4.12 Idempotency](gd4-backend/12-idempotency-retry.md)
