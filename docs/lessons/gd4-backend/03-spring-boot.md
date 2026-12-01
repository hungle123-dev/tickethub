# G4.03 — Spring Boot cơ bản

> Mức: 🟡 · Đọc trong: 50 phút · Học trước: M3 · Roadmap: GĐ4 (TicketHub tech stack: Java Spring Boot)

## Vì sao cần?

M0 viết tay mọi thứ: lắp đối tượng trong `main`, parse lệnh bằng picocli. Một web backend thật cần thêm: HTTP server, chuyển JSON, kết nối database, transaction, cấu hình theo môi trường, health check, metrics... **Spring Boot** cung cấp tất cả với cấu hình tối thiểu, và là framework Java backend phổ biến nhất.

Mục tiêu của bài: hiểu Spring **làm gì thay bạn**, để không coi nó là phép màu.

## 1. Spring và Spring Boot

- **Spring Framework**: DI container + nhiều module (web, data, security...).
- **Spring Boot**: Spring + **auto-configuration** + **starter** + **server nhúng**: chạy được bằng `java -jar app.jar`, không cần cài Tomcat riêng.

## 2. DI container: thứ bạn đã làm tay ở M0

```java
@Service
public class HoldSeats {
  private final EventRepository events;
  private final Clock clock;

  public HoldSeats(EventRepository events, Clock clock) {   // Spring tự tìm và đưa vào
    this.events = events;
    this.clock = clock;
  }
}

@Configuration
class TimeConfig {
  @Bean Clock clock() { return Clock.systemUTC(); }          // tự định nghĩa bean
}
```

- **Bean** = đối tượng do Spring tạo và quản lý.
- `@Component`, `@Service`, `@Repository`, `@RestController`: đánh dấu để Spring **quét** và tạo bean.
- **Constructor injection** như M0. Chỉ khác: Spring là composition root thay cho `main` ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)).
- Mặc định mỗi bean là **singleton** (một đối tượng dùng chung) → bean **không được giữ trạng thái thay đổi theo request** (nhiều thread dùng cùng lúc, [G0.15](../gd0-nen-tang/15-concurrency.md)).

Giữ domain **không có annotation Spring**: use case ở `application` có thể dùng `@Service`, hoặc khai báo bean bằng `@Bean` trong một class cấu hình ở `infrastructure` để domain/application hoàn toàn sạch.

## 3. Auto-configuration và starter

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-web</artifactId>
</dependency>
```

Starter kéo về một bộ thư viện ăn khớp. **Auto-configuration** nhìn classpath: "có `spring-webmvc` và Tomcat → tự tạo web server cổng 8080, tự cấu hình Jackson cho JSON". Thấy `spring-boot-starter-data-jpa` + driver PostgreSQL + cấu hình URL → tự tạo `DataSource`, connection pool (HikariCP), `EntityManager`.

Muốn biết Spring đã tự cấu hình gì: chạy với `--debug` để xem "conditions evaluation report".

## 4. REST controller

```java
@RestController
@RequestMapping("/events/{eventId}/holds")
class HoldController {
  private final HoldSeats holdSeats;
  HoldController(HoldSeats holdSeats) { this.holdSeats = holdSeats; }

  @PostMapping
  ResponseEntity<HoldResponse> hold(@PathVariable String eventId,
                                    @Valid @RequestBody HoldRequestDto body,
                                    @AuthenticationPrincipal Jwt user) {
    Hold hold = holdSeats.execute(body.toCommand(new EventId(eventId), CustomerId.of(user)));
    return ResponseEntity.created(URI.create("/holds/" + hold.id().value()))
        .body(HoldResponse.from(hold));
  }
}

@RestControllerAdvice
class ApiErrors {
  @ExceptionHandler(SeatNotAvailableException.class)
  ProblemDetail seatTaken(SeatNotAvailableException e) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
  }
}
```

- Controller **mỏng**: chuyển HTTP ↔ command/DTO, gọi use case. Không có luật nghiệp vụ ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)).
- `@Valid` + Bean Validation (`@NotEmpty`, `@Size(max = 8)`) kiểm tra **định dạng** đầu vào; luật nghiệp vụ vẫn ở domain.
- Lỗi domain → HTTP ở **một chỗ** (`@RestControllerAdvice`).

## 5. Dữ liệu

| Cách | Khi nào |
|---|---|
| **Spring Data JPA** (Hibernate) | CRUD nhiều, ánh xạ object ↔ bảng tự động |
| **JdbcClient / JdbcTemplate** | Muốn kiểm soát SQL chính xác (TicketHub: truy vấn giữ ghế có khóa) |
| **Spring Data JDBC** | Ở giữa: đơn giản hơn JPA, hợp với aggregate DDD |

Ánh xạ ở **infrastructure**: `JpaEventEntity` (có annotation) ↔ `Event` (domain sạch). Nhiều code hơn một chút, nhưng domain không bị JPA "kéo" (constructor rỗng, setter, lazy loading).

`@Transactional` trên method use case: mở transaction trước, commit sau, rollback khi có `RuntimeException`. Hoạt động nhờ **proxy** ([G3.04](../gd3-thiet-ke/04-pattern-structural.md)); chi tiết isolation ở [G4.06](06-transaction.md).

## 6. Cấu hình và profile

```yaml
# application.yml
tickethub:
  hold:
    default-ttl: 10m
    max-seats: 8
spring:
  datasource:
    url: ${DB_URL}              # đọc từ biến môi trường
    username: ${DB_USER}
    password: ${DB_PASSWORD}
---
spring.config.activate.on-profile: dev
spring.datasource.url: jdbc:postgresql://localhost:5432/tickethub
```

```java
@ConfigurationProperties("tickethub.hold")
record HoldProperties(Duration defaultTtl, int maxSeats) { }
```

- Cấu hình **kiểu chặt** bằng `record` + `@ConfigurationProperties`, không rải `@Value` khắp nơi.
- **Profile** (`dev`, `test`, `prod`) cho từng môi trường; bí mật đọc từ biến môi trường, không commit ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

## 7. Actuator

`spring-boot-starter-actuator` cho sẵn:
- `/actuator/health` (liveness, readiness) ([G7.03](../gd7-giam-sat/03-health-alerting.md));
- `/actuator/metrics`, `/actuator/prometheus` qua Micrometer ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)).

Chỉ mở những endpoint cần thiết; không công khai `/actuator/env` ra Internet.

## 8. Test trong Spring

| Annotation | Tải | Dùng cho |
|---|---|---|
| (không có, JUnit thuần) | Không tải Spring | Domain, use case: **nhanh nhất, nhiều nhất** |
| `@WebMvcTest(HoldController.class)` | Chỉ tầng web | Controller: mapping, validate, mã lỗi |
| `@DataJpaTest` / `@JdbcTest` | Chỉ tầng dữ liệu | Repository với DB thật (Testcontainers) |
| `@SpringBootTest` | Toàn bộ app | Một số test tích hợp đầu-cuối |

Phần lớn test của TicketHub vẫn là JUnit thuần, vì domain không phụ thuộc Spring ([G5.03](../gd5-kiem-thu/03-integration-test.md)).

## 9. Từ M0 sang M3

| M0 | M3 |
|---|---|
| `TicketHubApp.main` lắp đối tượng | Spring DI |
| picocli command | `@RestController` |
| `InMemoryEventRepository` | Adapter JDBC/JPA + PostgreSQL |
| `Clock.systemUTC()` trong `main` | `@Bean Clock` |
| In lỗi ra console | `@RestControllerAdvice` + Problem Details |
| `domain`, `application` | **Gần như không đổi** |

Nếu dòng cuối đúng, kiến trúc M0 đã làm tốt việc của nó.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Field injection `@Autowired private X x;` | Constructor injection |
| Bean singleton giữ trạng thái theo request | Bean không trạng thái; trạng thái ở đối tượng cục bộ |
| Luật nghiệp vụ trong controller | Đưa vào domain |
| Entity JPA = domain model, trả thẳng ra API | Tách domain, entity JPA, DTO |
| Gọi method `@Transactional` từ cùng class | Không qua proxy → không có transaction |
| Mật khẩu DB trong `application.yml` | Biến môi trường / secret manager |
| `@SpringBootTest` cho mọi test | Test thuần cho domain; test slice cho từng tầng |

## Tóm tắt

- Spring Boot = DI container + auto-configuration + starter + server nhúng.
- Controller mỏng, ánh xạ lỗi tập trung, DTO riêng, validate định dạng ở biên.
- Cấu hình kiểu chặt, profile theo môi trường, bí mật từ biến môi trường.
- Domain giữ sạch; Spring chỉ là "vỏ" thay cho CLI và lắp ráp thủ công.

## Bài tập

1. Tạo project ở start.spring.io với Web, Validation, Actuator. Viết `GET /hello` trả `{"message":"xin chào"}` và test bằng `@WebMvcTest`.
2. Vì sao bean singleton có trường `List<String> currentRequestSeats` là lỗi?
3. Viết `@RestControllerAdvice` ánh xạ `InvalidInputException` → 400 và `EventNotFoundException` → 404.

<details>
<summary>Xem đáp án</summary>

1. ```java
   @RestController
   class HelloController {
     @GetMapping("/hello") Map<String, String> hello() { return Map.of("message", "xin chào"); }
   }

   @WebMvcTest(HelloController.class)
   class HelloControllerTest {
     @Autowired MockMvc mvc;
     @Test void sayHello() throws Exception {
       mvc.perform(get("/hello")).andExpect(status().isOk())
          .andExpect(jsonPath("$.message").value("xin chào"));
     }
   }
   ```
2. Một đối tượng được nhiều request (nhiều thread) dùng chung. Request A và B cùng ghi vào một list → dữ liệu lẫn lộn, race condition.
3. ```java
   @RestControllerAdvice
   class ApiErrors {
     @ExceptionHandler(InvalidInputException.class)
     ProblemDetail invalid(InvalidInputException e) { return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage()); }
     @ExceptionHandler(EventNotFoundException.class)
     ProblemDetail notFound(EventNotFoundException e) { return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage()); }
   }
   ```

</details>

## Đọc thêm

- spring.io/guides: "Building a RESTful Web Service", "Accessing Data with JPA"
- docs.spring.io/spring-boot/reference
- *Spring Boot: Up and Running* (Mark Heckler)
