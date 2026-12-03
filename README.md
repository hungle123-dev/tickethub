# 🎟️ TicketHub

[![CI](https://github.com/hungle123-dev/tickethub/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/hungle123-dev/tickethub/actions/workflows/ci.yml)

Nền tảng đặt vé sự kiện, xây dựng từng bước theo lộ trình Software Engineer.

**Mốc hiện tại: M0.** `tickethub-cli` là ứng dụng dòng lệnh mô phỏng sơ đồ ghế và đặt vé, dữ liệu chạy trong bộ nhớ.

- Lộ trình: [docs/SWE-Roadmap.md](docs/SWE-Roadmap.md)
- Backlog M0: [docs/TicketHub-M0-Backlog.md](docs/TicketHub-M0-Backlog.md)
- Thuật ngữ nghiệp vụ: [docs/glossary.md](docs/glossary.md)
- Mô hình nghiệp vụ: [docs/architecture/class-diagram-m0.md](docs/architecture/class-diagram-m0.md)
- Quyết định kiến trúc: [docs/adr/](docs/adr/)

## Yêu cầu

- JDK 25 trở lên (code biên dịch ra bytecode Java 25)
- Không cần cài Maven: dùng Maven Wrapper có sẵn trong repo (`mvnw`, Windows dùng `mvnw.cmd` hoặc `.\mvnw`)

## Bắt đầu

Sau khi clone, bật Git hook một lần để kiểm tra commit message và tên nhánh:

```
git config core.hooksPath .githooks
```

## Quy trình làm việc

Trunk-based với nhánh ngắn hạn, PR và squash merge. Chi tiết: [ADR-0001](docs/adr/0001-branching-strategy.md).

1. Chọn story ở cột **Ready** trên [Project board](https://github.com/users/hungle123-dev/projects/3), chuyển sang **In Progress**.
2. Tạo nhánh từ `main`: `<type>/<STORY-ID>-<mô-tả>`, ví dụ `feat/SEAT-03-hold-seat-ttl`.
3. Commit theo [Conventional Commits](https://www.conventionalcommits.org/): `feat(seat): add seat hold with TTL`.
4. Chạy `./mvnw verify`, rồi mở PR. Tiêu đề PR cũng theo Conventional Commits, thân PR có `Closes #<issue>`.
5. CI xanh thì squash merge. Issue tự đóng, thẻ tự sang **Done**.

## Lệnh thường dùng

| Việc | Lệnh |
|---|---|
| Build đầy đủ: compile, test, coverage, kiểm tra format, lint | `./mvnw verify` |
| Chỉ chạy test | `./mvnw test` |
| Tự format code | `./mvnw spotless:apply` |
| Chạy CLI | `./mvnw -q compile exec:java -Dexec.args="--help"` |
| Xóa kết quả build | `./mvnw clean` |

Báo cáo sau khi build:
- Test: `target/surefire-reports/`
- Coverage: `target/site/jacoco/index.html`
- Checkstyle: `target/checkstyle-result.xml`

## Lệnh của CLI

| Lệnh | Việc |
|---|---|
| `event create --name <tên> --date <yyyy-MM-dd> --rows <1-26> --cols <1-99>` | Tạo sự kiện với sơ đồ ghế trống |

Ví dụ:

```
./mvnw -q compile exec:java -Dexec.args='event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20'
```
```
Đã tạo sự kiện "Rock Night" ngày 2027-03-01, sơ đồ 10 × 20 (200 ghế).
Mã sự kiện: 86a842e6-a236-438e-9cfb-414e5113541d
```

Mã thoát: `0` thành công, `1` lỗi nghiệp vụ (ví dụ ngày đã qua), `2` sai cú pháp lệnh.

> Dữ liệu chỉ nằm trong bộ nhớ của một lần chạy: lệnh kết thúc thì sự kiện mất. Lưu lâu dài sẽ có ở các story sau.

## Cấu trúc

```
src/main/java/io/tickethub/
├── domain/            # Mô hình nghiệp vụ, Java thuần, không phụ thuộc gì
├── application/       # Use case
│   └── port/
│       └── driven/    # Interface use case cần từ bên ngoài (EventRepository...)
├── infrastructure/    # Cài đặt driven port (in-memory, file JSON)
├── cli/               # Lệnh picocli, REPL
└── TicketHubApp.java  # Điểm vào, nối các đối tượng (DI bằng tay)
```

Quy tắc phụ thuộc: `cli → application → domain`, `infrastructure → application`. `domain` không import package nào khác. Các luật này được test kiến trúc (ArchUnit) kiểm tra mỗi lần build. Chi tiết: [ADR-0002](docs/adr/0002-layered-architecture.md).

## Stack

Java 25 · Maven 3.10 · picocli · JUnit 6 · AssertJ · ArchUnit · Spotless (google-java-format) · Checkstyle · JaCoCo
