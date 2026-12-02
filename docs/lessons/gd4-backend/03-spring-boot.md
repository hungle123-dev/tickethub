# G4.03 — Spring Boot cơ bản

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 90–105 phút · Luyện tập 2 giờ · Áp dụng M3: 1–2 buổi dựng khung |
| **Cần biết trước** | [G3.02 Dependency injection](../gd3-thiet-ke/02-dependency-injection.md) (composition root của DOM-05) · [G3.07 Kiến trúc phân tầng](../gd3-thiet-ke/07-kien-truc-phan-tang.md) · [G3.04 Pattern cấu trúc](../gd3-thiet-ke/04-pattern-structural.md) (Proxy) · [G4.01 REST API](01-rest-api.md) · [G0.15 Concurrency](../gd0-nen-tang/15-concurrency.md) |
| **Dùng cho** | **M3** khung backend của TicketHub (chính) · M4 test · M6 actuator, metrics |
| **Roadmap** | GĐ4 — Backend; mục 4.2 "Tech stack gợi ý: Spring Boot (Java)" |

> ⚠️ **Về code Spring trong bài.** Bài viết theo quy ước **Spring Boot 3.x** (cụ thể 3.5). Môi trường học hiện tại của bạn chưa chạy được Spring, nên hãy coi các đoạn code Spring là **minh họa**. Dù vậy, chúng không phải code "viết đại": người soạn đã biên dịch và chạy chúng trong một project thử với Spring Boot 3.5.5 + Java 21, và các kết quả in trong bài (JSON lỗi, báo cáo điều kiện, thông báo lỗi khởi động) là **kết quả thật** của lần chạy đó. Các bài luyện tập dùng **Java thuần**, chạy được ngay bằng `java File.java`. Spring Boot 4 đã ra từ cuối 2025; mục 12 ghi những khác biệt bạn sẽ gặp.

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** IoC container làm gì bằng cách đối chiếu từng dòng với composition root tự viết ở DOM-05, và **tự cài** một container mini bằng reflection.
2. **Nói rõ** `@Component`, `@Bean`, `@Configuration`, `@Autowired` thực sự làm gì, và **đọc hiểu** các lỗi khởi động như `NoUniqueBeanDefinitionException`, `BeanCurrentlyInCreationException`.
3. **Giải thích** auto-configuration: Spring Boot tìm danh sách cấu hình ở đâu, `@Conditional...` quyết định thế nào, và **đọc** báo cáo điều kiện (`--debug`).
4. **Mô tả** từng bước một request đi từ Tomcat → `DispatcherServlet` → controller → use case → domain → JSON, và đường đi của exception tới `@RestControllerAdvice`.
5. **Dự đoán** khi nào `@Transactional` không có tác dụng (tự gọi qua `this`, class `final`) nhờ hiểu cơ chế proxy.
6. **Cấu hình** bằng `@ConfigurationProperties` + profile, biết thứ tự ưu tiên giữa file, biến môi trường và đối số dòng lệnh.
7. **Chọn** đúng kiểu test: JUnit thuần, `@WebMvcTest`, test slice dữ liệu, `@SpringBootTest`.

## Bản đồ bài học

```
 1. Bài toán: main tự lắp không theo kịp ──► 2. IoC container (tự cài một cái)
                                                       │
 5. Auto-configuration ◄── 4. Proxy & @Transactional ◄── 3. Annotation làm gì
        │
        ▼
 6. Hành trình một request ──► 7. Controller → use case → domain ──► 8. Xử lý lỗi
                                                                          │
 11. Actuator ◄── 10. Test slice ◄── 9. Cấu hình & profile ◄──────────────┘
        │
        ▼
 12. Boot 4 ──► 13–14. Luyện tập, áp dụng M3 ──► 15–17. Sai lầm, phỏng vấn, ôn tập
```

---

## 1. Bài toán: composition root tự viết không theo kịp M3

### 1.1. Nhìn lại DOM-05

Ở M0, bạn lắp mọi thứ bằng tay trong `TicketHubApp.main` ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)). Javadoc của `TicketHubApp` trong repo đã gọi đúng tên: đây là **composition root**, nơi duy nhất tạo và nối các đối tượng.

```java
public static void main(String[] args) {
  Clock clock = Clock.systemUTC();
  EventRepository events = new InMemoryEventRepository();
  HoldSeats holdSeats = new HoldSeats(events, clock, Duration.ofMinutes(10));
  ConfirmBooking confirm = new ConfirmBooking(events, new InMemoryBookingRepository(), clock);
  CommandLine cli = new CommandLine(new TicketHubCommand(holdSeats, confirm));
  System.exit(cli.execute(args));
}
```

Với 5 đối tượng, cách này rõ ràng và tốt. Bạn đã làm nó bằng tay chính là để hiểu Spring sắp làm gì thay bạn.

### 1.2. M3 cần thêm những gì

M3 biến TicketHub thành web backend có PostgreSQL và Redis. Danh sách việc phải có, ngoài nghiệp vụ:

| Việc | Ở Bài 6 của [G4.01](01-rest-api.md) (JDK thuần) bạn đã thấy gì |
|---|---|
| HTTP server, pool thread | `HttpServer` mặc định xử lý tuần tự |
| Định tuyến theo method + path, `404`, `405` | Tự viết regex và `if/else` |
| Đọc/ghi JSON | Regex, dễ vỡ, không escape |
| Validate đầu vào | Không có |
| Ánh xạ lỗi sang Problem Details | Tự ghép chuỗi |
| Pool kết nối database, transaction | Chưa có |
| Cấu hình theo môi trường (dev/staging/prod), bí mật | Hard-code |
| Health check, metrics | Không có |

Nếu tiếp tục tự làm, `main` sẽ phình thành vài trăm dòng `new`, phải **sắp đúng thứ tự** (tạo pool kết nối trước repository, repository trước use case...), và mỗi use case cần transaction lại phải được bọc bằng tay. Mỗi lần thêm một class là một lần sửa `main`.

### 1.3. Ví dụ đời thường: tổng thầu xây dựng

Tự xây nhà, bạn phải tự gọi từng đội thợ, đúng thứ tự: móng trước, tường sau, điện nước trước khi trát. Thuê **tổng thầu**, bạn chỉ đưa **bản vẽ và danh sách vật tư**; tổng thầu tự xếp lịch, tự gọi thợ đúng lúc, và có sẵn các đội "tiêu chuẩn" (điện, nước, sơn) mà bạn không cần thuê riêng, trừ khi bạn muốn tự chọn đội của mình.

| Tổng thầu | Spring Boot |
|---|---|
| Bản vẽ, danh sách vật tư bạn đưa | Các class có `@Component`, các method `@Bean` |
| Tổng thầu tự xếp thứ tự thi công | **IoC container** tạo đối tượng theo thứ tự phụ thuộc |
| Đội thợ tiêu chuẩn có sẵn | **Auto-configuration**: Tomcat, Jackson, pool kết nối... |
| "Tôi muốn tự chọn đội sơn" | Tự khai báo bean, cấu hình mặc định **lùi lại** (mục 5.4) |
| Giám sát viên đứng giữa chủ nhà và thợ | **Proxy**: mở/đóng transaction quanh mỗi lời gọi (mục 4) |

Nguyên lý ở đây có tên: **Inversion of Control (IoC)**, "đảo ngược điều khiển". Ở M0, code của bạn **gọi** `new` và **điều khiển** việc lắp ráp. Với Spring, framework **gọi** code của bạn: nó gọi constructor, gọi method controller khi có request. Người ta hay tóm tắt bằng câu "Đừng gọi chúng tôi, chúng tôi sẽ gọi bạn".

---

## 2. IoC container: thứ bạn đã làm tay, giờ làm tự động

### 2.1. Đối chiếu từng dòng

Đây là cùng một composition root, viết theo kiểu Spring. Code lấy từ project thử của bài:

```java
// infrastructure/UseCaseConfig.java
/** Composition root phiên bản Spring: thay cho các dòng new trong TicketHubApp.main. */
@Configuration
class UseCaseConfig {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  HoldSeats holdSeats(EventRepository events, Clock clock, HoldProperties props) {
    return new HoldSeats(events, clock, props.defaultTtl());
  }
}

// infrastructure/InMemoryEventRepository.java
@Repository
class InMemoryEventRepository implements EventRepository { /* ... */ }

// web/HoldController.java
@RestController
@RequestMapping("/v1/events/{eventId}/holds")
class HoldController {
  private final HoldSeats holdSeats;

  HoldController(HoldSeats holdSeats) { // một constructor: không cần @Autowired
    this.holdSeats = holdSeats;
  }
  // ...
}
```

| DOM-05 (tay) | Spring | Ai làm |
|---|---|---|
| `Clock clock = Clock.systemUTC();` | `@Bean Clock clock()` | Spring gọi method này **một lần**, giữ kết quả |
| `new InMemoryEventRepository()` | `@Repository` trên class | Spring **quét** thấy annotation, tự gọi constructor |
| `new HoldSeats(events, clock, ttl)` | `@Bean HoldSeats holdSeats(EventRepository, Clock, HoldProperties)` | Spring nhìn **kiểu tham số**, tìm bean phù hợp, truyền vào |
| `new TicketHubCommand(holdSeats, ...)` | `@RestController` có constructor nhận `HoldSeats` | Như trên |
| Thứ tự các dòng do bạn sắp | Không cần sắp | Spring tính thứ tự từ **đồ thị phụ thuộc** |
| `cli.execute(args)` | `SpringApplication.run(...)` | Spring khởi động Tomcat, chờ request |

Để ý: `HoldSeats` **không có annotation Spring nào**. Nó vẫn là class Java thuần ở tầng `application`, nhận phụ thuộc qua constructor đúng như ở DOM-05. Spring chỉ thay `main` làm công việc lắp ráp.

### 2.2. Thuật ngữ

- **Bean:** đối tượng do container tạo và quản lý vòng đời. `HoldSeats`, `HoldController`, `Clock` ở trên đều là bean. `Seat`, `SeatCode`, `Hold` **không** phải bean: chúng là đối tượng nghiệp vụ, bạn vẫn `new` chúng bình thường.
- **Bean definition:** "công thức" để tạo một bean: class nào, gọi constructor hay method `@Bean` nào, phạm vi (scope) gì.
- **IoC container / `ApplicationContext`:** đối tượng giữ toàn bộ bean definition và các bean đã tạo.

### 2.3. Bên trong: tự cài một container trong 150 dòng

Cách tốt nhất để thôi thấy Spring là phép màu: tự viết một container nhỏ. Container dưới đây dùng **reflection** (đọc constructor của một class lúc chạy) để làm đúng ba việc cốt lõi của Spring: **tìm** class cài đặt cho một kiểu, **tạo** theo đệ quy các phụ thuộc, **nhớ** đối tượng đã tạo (singleton).

```java
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MiniContainer {

  // ===== Phần "ứng dụng": các class bình thường, không biết gì về container =====
  interface EventRepository {}

  static class InMemoryEventRepository implements EventRepository {}

  static class JdbcEventRepository implements EventRepository {}

  static class SystemClock {}

  static class HoldSeats {
    HoldSeats(EventRepository events, SystemClock clock) {}
  }

  static class ConfirmBooking {
    ConfirmBooking(EventRepository events, SystemClock clock) {}
  }

  static class WaitlistService {
    WaitlistService(BookingNotifier notifier) {}
  }

  static class BookingNotifier {
    BookingNotifier(WaitlistService waitlist) {}
  }

  static class HoldController {
    HoldController(HoldSeats holdSeats, ConfirmBooking confirmBooking) {}
  }

  // ===== Phần container: thứ Spring làm thay bạn, viết thật ngắn =====
  static final class Container {
    private final List<Class<?>> definitions; // kết quả "quét": danh sách class được quản lý
    private final Map<Class<?>, Object> singletons = new HashMap<>(); // bean đã tạo
    private final Set<Class<?>> inCreation = new LinkedHashSet<>(); // đang tạo dở
    private int depth;

    Container(Class<?>... classes) {
      this.definitions = List.of(classes);
    }

    <T> T getBean(Class<T> type) {
      Class<?> impl = resolve(type);
      Object existing = singletons.get(impl);
      if (existing != null) {
        log("dùng lại " + impl.getSimpleName() + " (đã có trong cache)");
        return type.cast(existing);
      }
      if (!inCreation.add(impl)) {
        List<String> chain = new ArrayList<>(inCreation.stream().map(Class::getSimpleName).toList());
        chain.add(impl.getSimpleName());
        throw new IllegalStateException("Vòng tròn: " + String.join(" -> ", chain));
      }
      try {
        Constructor<?> ctor = onlyConstructor(impl);
        log("tạo " + impl.getSimpleName() + ", cần " + names(ctor.getParameterTypes()));
        depth++;
        Object[] args;
        try {
          args = Arrays.stream(ctor.getParameterTypes()).map(t -> getBean(t)).toArray();
        } finally {
          depth--;
        }
        ctor.setAccessible(true);
        Object bean = ctor.newInstance(args);
        singletons.put(impl, bean);
        log("xong " + impl.getSimpleName());
        return type.cast(bean);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      } finally {
        inCreation.remove(impl);
      }
    }

    /** Tìm class cài đặt cho một kiểu: phải có đúng một ứng viên. */
    private Class<?> resolve(Class<?> type) {
      List<Class<?>> matches = definitions.stream().filter(type::isAssignableFrom).toList();
      if (matches.isEmpty()) {
        throw new IllegalStateException("Không có bean nào kiểu " + type.getSimpleName());
      }
      if (matches.size() > 1) {
        throw new IllegalStateException(
            "Cần 1 bean kiểu " + type.getSimpleName() + " nhưng có " + names(matches.toArray(Class[]::new)));
      }
      return matches.get(0);
    }

    private static Constructor<?> onlyConstructor(Class<?> c) {
      Constructor<?>[] all = c.getDeclaredConstructors();
      if (all.length != 1) {
        throw new IllegalStateException(c.getSimpleName() + " có " + all.length + " constructor");
      }
      return all[0];
    }

    private static String names(Class<?>[] types) {
      return Arrays.stream(types).map(Class::getSimpleName).toList().toString();
    }

    private void log(String msg) {
      System.out.println("  ".repeat(depth + 1) + msg);
    }
  }

  public static void main(String[] args) {
    System.out.println("Kịch bản 1: lắp HoldController");
    Container c =
        new Container(
            InMemoryEventRepository.class,
            SystemClock.class,
            HoldSeats.class,
            ConfirmBooking.class,
            HoldController.class);
    c.getBean(HoldController.class);

    System.out.println("Kịch bản 2: có hai EventRepository");
    try {
      new Container(
              InMemoryEventRepository.class,
              JdbcEventRepository.class,
              SystemClock.class,
              HoldSeats.class)
          .getBean(HoldSeats.class);
    } catch (IllegalStateException e) {
      System.out.println("  LỖI: " + e.getMessage());
    }

    System.out.println("Kịch bản 3: quên đăng ký SystemClock");
    try {
      new Container(InMemoryEventRepository.class, HoldSeats.class).getBean(HoldSeats.class);
    } catch (IllegalStateException e) {
      System.out.println("  LỖI: " + e.getMessage());
    }

    System.out.println("Kịch bản 4: vòng tròn");
    try {
      new Container(WaitlistService.class, BookingNotifier.class).getBean(WaitlistService.class);
    } catch (IllegalStateException e) {
      System.out.println("  LỖI: " + e.getMessage());
    }
  }
}
```

Chạy `java -Dstdout.encoding=UTF-8 MiniContainer.java` cho kết quả (đã chạy thật):

```
Kịch bản 1: lắp HoldController
  tạo HoldController, cần [HoldSeats, ConfirmBooking]
    tạo HoldSeats, cần [EventRepository, SystemClock]
      tạo InMemoryEventRepository, cần []
      xong InMemoryEventRepository
      tạo SystemClock, cần []
      xong SystemClock
    xong HoldSeats
    tạo ConfirmBooking, cần [EventRepository, SystemClock]
      dùng lại InMemoryEventRepository (đã có trong cache)
      dùng lại SystemClock (đã có trong cache)
    xong ConfirmBooking
  xong HoldController
Kịch bản 2: có hai EventRepository
  tạo HoldSeats, cần [EventRepository, SystemClock]
  LỖI: Cần 1 bean kiểu EventRepository nhưng có [InMemoryEventRepository, JdbcEventRepository]
Kịch bản 3: quên đăng ký SystemClock
  tạo HoldSeats, cần [EventRepository, SystemClock]
    tạo InMemoryEventRepository, cần []
    xong InMemoryEventRepository
  LỖI: Không có bean nào kiểu SystemClock
Kịch bản 4: vòng tròn
  tạo WaitlistService, cần [BookingNotifier]
    tạo BookingNotifier, cần [WaitlistService]
  LỖI: Vòng tròn: WaitlistService -> BookingNotifier -> WaitlistService
```

Đọc kỹ kịch bản 1: container **tự tìm ra thứ tự** (lá trước, gốc sau) bằng đệ quy, giống duyệt đồ thị theo chiều sâu ([G0.11](../gd0-nen-tang/11-graph.md)). Và `ConfirmBooking` nhận **đúng đối tượng** `InMemoryEventRepository` mà `HoldSeats` đã nhận: đó là ý nghĩa của "singleton trong container".

### 2.4. Từ container mini tới Spring thật

| Container mini | Spring | Lỗi tương ứng trong Spring |
|---|---|---|
| `definitions` | Bean definition registry, điền bằng **component scan** và các class `@Configuration` | — |
| `resolve(type)` | Tìm bean theo kiểu | 0 ứng viên: `NoSuchBeanDefinitionException`; nhiều ứng viên: `NoUniqueBeanDefinitionException` |
| `singletons` | Bộ nhớ đệm singleton | — |
| `inCreation` | Tập "bean đang tạo dở" | `BeanCurrentlyInCreationException` |

Đây là thông báo thật Spring in ra khi chạy kịch bản 2 và 4 với `@Component` (thử bằng `AnnotationConfigApplicationContext`; `A`, `B` là hai class phụ thuộc vòng tròn qua constructor):

```
NoUniqueBeanDefinitionException: No qualifying bean of type 'ContextErrors$EventRepository' available:
  expected single matching bean but found 2: contextErrors.InMemoryEventRepository,contextErrors.JdbcEventRepository

BeanCurrentlyInCreationException: Error creating bean with name 'contextErrors.A':
  Requested bean is currently in creation: Is there an unresolvable circular reference
  or an asynchronous initialization dependency?
```

Cùng ý với container mini, chỉ dài dòng hơn. Biết cơ chế bên dưới, bạn đọc những lỗi này trong 5 giây thay vì 30 phút.

Những gì Spring làm **thêm** so với container mini:

- **Quét classpath** tìm annotation, thay vì bạn liệt kê class.
- **Tạo hết singleton lúc khởi động** (eager). Nhờ vậy lỗi lắp ráp lộ ra **ngay khi app chạy**, không phải lúc request đầu tiên tới. Đây là "fail fast", một lợi ích lớn.
- Giải quyết nhiều ứng viên bằng `@Primary`, `@Qualifier` (Bài 1 cho bạn tự cài `@Primary`).
- Inject cả `List<EventRepository>` (mọi ứng viên), `Optional<...>`, kiểu generic.
- **Vòng đời:** gọi method `@PostConstruct` sau khi tạo, `@PreDestroy` trước khi tắt (đóng pool kết nối chẳng hạn).
- **BeanPostProcessor:** "móc" chạy sau khi tạo mỗi bean, có quyền **thay bean bằng một proxy**. Đây là cửa cho `@Transactional` (mục 4).

> ✅ **Tự kiểm tra 2:** (a) Vì sao vòng tròn giữa hai class dùng constructor injection **không bao giờ** giải được, kể cả với Spring? (b) Cách sửa đúng là gì?
> <details><summary>Đáp án</summary>(a) Muốn gọi constructor của A phải có sẵn B, muốn gọi constructor của B phải có sẵn A: không đối tượng nào tạo được trước. (Với field injection, Spring có thể tạo A "rỗng" rồi điền sau, nhưng Spring Boot từ 2.6 mặc định cấm cả vòng tròn kiểu đó.) (b) Vòng tròn là dấu hiệu thiết kế: tách phần dùng chung ra class thứ ba, hoặc cho một bên phát sự kiện (domain event) thay vì gọi trực tiếp bên kia.</details>

---

## 3. Các annotation thực sự làm gì

### 3.1. `@Component` và các "anh em"

`@Component` chỉ có một nghĩa: **"khi quét, hãy thêm class này vào danh sách bean definition"**. Các annotation dưới đây đều là `@Component` cộng thêm một chút:

| Annotation | Thêm gì so với `@Component` |
|---|---|
| `@Service` | Không thêm hành vi; chỉ để người đọc biết đây là service |
| `@Repository` | Bật **dịch exception** của tầng dữ liệu (lỗi riêng của JDBC/JPA) sang `DataAccessException` chung của Spring |
| `@Controller` | Đánh dấu handler web |
| `@RestController` | `@Controller` + `@ResponseBody`: giá trị trả về được ghi thẳng thành body (JSON) |
| `@Configuration` | Class chứa các method `@Bean` (mục 3.2) |

**Quét ở đâu?** Mặc định từ **package của class có `@SpringBootApplication`** trở xuống. Class đó nằm ở `io.tickethub` thì mọi thứ trong `io.tickethub.*` được quét. Đặt một controller ở `com.example` là nó "biến mất" mà không báo lỗi gì; request tới thì `404`.

### 3.2. `@Configuration` + `@Bean`: khi bạn muốn tự viết `new`

Dùng `@Bean` khi:

- Class **không phải của bạn** nên không gắn annotation được: `Clock`, pool kết nối, client Redis.
- Bạn **muốn giữ class sạch annotation**: `HoldSeats` ở tầng `application` (mục 7.2 giải thích vì sao TicketHub chọn cách này).

Một chi tiết bên trong: class `@Configuration` được Spring **bọc proxy** (tạo một lớp con lúc chạy). Nhờ vậy, nếu method `@Bean` này gọi method `@Bean` kia, bạn vẫn nhận **cùng một singleton**, không phải một đối tượng mới.

### 3.3. `@Autowired`: thường không cần

`@Autowired` đánh dấu chỗ cần inject. Từ Spring 4.3, class **chỉ có một constructor** thì Spring tự dùng constructor đó, không cần `@Autowired`. Ba kiểu inject:

| Kiểu | Ví dụ | Nhận xét |
|---|---|---|
| **Constructor** | `HoldController(HoldSeats holdSeats)` | ✅ Mặc định. Trường `final`, đối tượng luôn đầy đủ, test bằng `new` thường |
| Setter | `@Autowired void setClock(Clock c)` | Cho phụ thuộc tùy chọn |
| Field | `@Autowired private HoldSeats holdSeats;` | ❌ Tránh: không `final` được, phụ thuộc bị giấu, test phải dùng reflection hoặc khởi động Spring |

### 3.4. Scope và chuyện nhiều thread

Mặc định mọi bean là **singleton**: một đối tượng duy nhất trong container. Thử nghiệm thật: lấy bean `Counter` hai lần từ context, constructor chỉ chạy **một lần** và `c1 == c2` là `true`.

Tomcat (server nhúng trong Spring Boot) xử lý request bằng một **pool thread**, mặc định tối đa 200 thread. Vậy **một** `HoldController` được **nhiều thread dùng cùng lúc**. Hệ quả:

```java
@RestController
class BadHoldController {
  private List<String> currentSeats = new ArrayList<>(); // ❌ trạng thái của request trong bean

  @PostMapping("/v1/events/{eventId}/holds")
  void hold(@RequestBody HoldRequest body) {
    currentSeats.clear();
    currentSeats.addAll(body.seats());   // thread A ghi [A1, A2]
    // ... thread B chen vào: clear(), ghi [C5]
    holdSeats.execute(/* dùng currentSeats */); // thread A giữ nhầm C5
  }
}
```

(Trích đoạn minh họa, bỏ qua phần khai báo `holdSeats`.) Đây là race condition ([G0.15](../gd0-nen-tang/15-concurrency.md)), và test chạy tuần tự không bao giờ bắt được. Quy tắc: **bean singleton không giữ trạng thái thay đổi theo request**. Dữ liệu của request đi bằng tham số và biến cục bộ. (Các scope khác như `prototype`, `request` tồn tại nhưng hiếm khi cần.)

---

## 4. Proxy và `@Transactional`

### 4.1. Cơ chế

Ở M3, xác nhận booking phải đổi trạng thái ghế **và** lưu booking trong **cùng một transaction** database ([G4.06](06-transaction.md)): hoặc cả hai thành công, hoặc không gì cả. Bạn viết:

```java
@Transactional
public Booking confirm(HoldId holdId) { ... }
```

Spring không sửa code của bạn. Nó làm thế này: sau khi tạo bean, một BeanPostProcessor thấy `@Transactional` và **thay bean bằng một proxy** (mẫu Proxy ở [G3.04](../gd3-thiet-ke/04-pattern-structural.md)). Mọi bean khác được inject **proxy**, không phải đối tượng thật. Proxy làm: mở transaction → gọi đối tượng thật → commit, hoặc rollback nếu có exception.

```
HoldController ──► [proxy của ConfirmBooking] ──► ConfirmBooking thật
                       BEGIN
                       gọi confirm(...)  ─────────►  chạy nghiệp vụ
                       COMMIT / ROLLBACK ◄─────────  trả về / ném lỗi
```

### 4.2. Tự thấy proxy bằng Java thuần

JDK có sẵn `java.lang.reflect.Proxy` để tạo proxy cho một interface lúc chạy. Chương trình dưới đây đóng vai Spring: annotation `@Tx` đóng vai `@Transactional`.

```java
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;

public class ProxyDemo {

  /** Đóng vai @Transactional. */
  @Retention(RetentionPolicy.RUNTIME)
  @interface Tx {}

  interface BookingService {
    @Tx
    void confirm(String holdId);

    void confirmAll(List<String> holdIds); // KHÔNG có @Tx
  }

  static class BookingServiceImpl implements BookingService {
    @Override
    public void confirm(String holdId) {
      System.out.println("    confirm " + holdId);
    }

    @Override
    public void confirmAll(List<String> holdIds) {
      for (String id : holdIds) {
        confirm(id); // tức là this.confirm(id): gọi thẳng đối tượng thật, không qua proxy
      }
    }
  }

  /** Thứ Spring làm khi thấy @Transactional: bọc bean thật trong một proxy. */
  static <T> T withTransactions(T target, Class<T> iface) {
    InvocationHandler handler =
        (proxy, method, args) -> {
          if (!method.isAnnotationPresent(Tx.class)) {
            return method.invoke(target, args); // chuyển thẳng, không mở transaction
          }
          System.out.println("  BEGIN  " + method.getName());
          try {
            Object result = method.invoke(target, args);
            System.out.println("  COMMIT " + method.getName());
            return result;
          } catch (InvocationTargetException e) {
            System.out.println("  ROLLBACK " + method.getName());
            throw e.getCause();
          }
        };
    Object proxy = Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[] {iface}, handler);
    return iface.cast(proxy);
  }

  public static void main(String[] args) {
    BookingService service = withTransactions(new BookingServiceImpl(), BookingService.class);
    System.out.println("Lớp thật của service: " + service.getClass().getSimpleName());

    System.out.println("1) Gọi từ bên ngoài:");
    service.confirm("h-1");

    System.out.println("2) Gọi confirmAll, bên trong tự gọi confirm:");
    service.confirmAll(List.of("h-2", "h-3"));
  }
}
```

Kết quả thật:

```
Lớp thật của service: $Proxy0
1) Gọi từ bên ngoài:
  BEGIN  confirm
    confirm h-1
  COMMIT confirm
2) Gọi confirmAll, bên trong tự gọi confirm:
    confirm h-2
    confirm h-3
```

Lần 2, `confirm` chạy hai lần mà **không có transaction nào**. Vì sao? `confirmAll` không có `@Tx` nên proxy chuyển thẳng tới đối tượng thật. Bên trong đối tượng thật, `confirm(id)` nghĩa là `this.confirm(id)`, và `this` là **đối tượng thật**, không phải proxy. Lời gọi không bao giờ đi qua "giám sát viên".

Đây chính là lỗi **tự gọi (self-invocation)** kinh điển của Spring: gọi method `@Transactional` từ một method khác **trong cùng class** thì annotation bị bỏ qua, không báo lỗi gì. Hậu quả ở M3: đổi trạng thái ghế xong, lưu booking lỗi, nhưng **không rollback**, ghế kẹt ở `BOOKED` mà không có booking nào.

### 4.3. Những điều suy ra từ cơ chế proxy

- **Self-invocation không qua proxy.** Sửa: đặt `@Transactional` ở method được gọi **từ bên ngoài** (Bài 2), hoặc tách method kia sang bean khác.
- **Class `final` không proxy được.** Spring Boot mặc định tạo proxy bằng **lớp con** sinh lúc chạy (CGLIB), để proxy được cả class không có interface. Lớp con không kế thừa được class `final`, nên Spring báo lỗi khi khởi động; còn method `final` thì không bị chặn, lặng lẽ chạy ngoài transaction. Repo TicketHub hay viết `public final class` (như `Seat`): điều đó đúng cho domain (domain không phải bean), nhưng đừng đặt `final` lên class có `@Transactional`.
- **Rollback mặc định chỉ với `RuntimeException` và `Error`.** Exception checked thì commit. `DomainException` của TicketHub kế thừa `RuntimeException`, nên ném `SeatNotAvailableException` giữa chừng sẽ rollback. Đó là lựa chọn tốt.
- **Mọi thứ "bọc quanh" khác cũng theo cơ chế này:** `@Cacheable`, `@Async`, phân quyền theo method (M7). Cùng bẫy self-invocation.

---

## 5. Auto-configuration: "đội thợ tiêu chuẩn" của Spring Boot

### 5.1. `@SpringBootApplication` là ba annotation

```java
@SpringBootApplication
@ConfigurationPropertiesScan
public class TicketHubApiApplication {
  public static void main(String[] args) {
    SpringApplication.run(TicketHubApiApplication.class, args);
  }
}
```

`@SpringBootApplication` = `@SpringBootConfiguration` (class này là một `@Configuration`) + `@ComponentScan` (quét từ package này trở xuống) + `@EnableAutoConfiguration` (bật auto-configuration).

### 5.2. Khởi động, từng bước

```
1. main() gọi SpringApplication.run(...)
2. Chuẩn bị Environment: đọc application.yml, biến môi trường, đối số dòng lệnh, chọn profile
3. Tạo ApplicationContext (loại cho ứng dụng web servlet)
4. Nạp bean definition từ hai nguồn:
   (a) component scan: các class @Component trong io.tickethub..
   (b) danh sách auto-configuration trong file
       META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
       (jar spring-boot-autoconfigure 3.5.5 liệt kê 156 lớp như vậy)
5. Đánh giá điều kiện @Conditional... của từng auto-configuration: khớp thì giữ, không khớp thì bỏ
6. Tạo mọi singleton theo thứ tự phụ thuộc; BeanPostProcessor thay bean bằng proxy khi cần
7. Khởi động Tomcat nhúng
8. Log: "Tomcat started on port 8080" ... "Started TicketHubApiApplication in 7.61 seconds"
```

(Con số 7,61 giây là của lần chạy thử trên máy người soạn; máy bạn sẽ khác.)

### 5.3. `@Conditional`: auto-configuration tự hỏi "có nên làm không?"

Một auto-configuration là một class `@Configuration` bình thường, có thêm điều kiện. Đây là các annotation thật trên `DataSourceAutoConfiguration` (lớp tạo pool kết nối database), đọc từ file `.class` trong jar Spring Boot 3.5.5:

```java
@AutoConfiguration(before = SqlInitializationAutoConfiguration.class)
@ConditionalOnClass({ DataSource.class, EmbeddedDatabaseType.class })
@ConditionalOnMissingBean(type = "io.r2dbc.spi.ConnectionFactory")
@EnableConfigurationProperties(DataSourceProperties.class)
// ... (thân class: các cấu hình con, tạo pool kết nối HikariCP...)
```

Đọc thành lời: "chỉ cấu hình database khi trên classpath **có** các class JDBC của Spring, **và** chưa ai khai báo kết nối kiểu reactive; đọc thuộc tính `spring.datasource.*`".

| Điều kiện | Hỏi gì | Ví dụ |
|---|---|---|
| `@ConditionalOnClass` | Thư viện X có trên classpath không? | Có Tomcat thì dựng web server Tomcat |
| `@ConditionalOnMissingBean` | Người dùng đã tự khai báo bean kiểu này chưa? | Bạn tự khai báo `ObjectMapper` thì Boot không tạo nữa |
| `@ConditionalOnProperty` / `@ConditionalOnBooleanProperty` | Thuộc tính cấu hình có giá trị X không? | `spring.mvc.problemdetails.enabled=true` |
| `@ConditionalOnWebApplication` | Có phải ứng dụng web không? | Cấu hình `DispatcherServlet` |

Nghĩa là: **thêm một starter vào `pom.xml` (đổi classpath) là đổi hành vi app**. Đó là "phép màu" của Spring Boot, và giờ bạn biết nó chỉ là một loạt câu `if`.

### 5.4. Đọc báo cáo điều kiện

Chạy app với `--debug`, Spring Boot in **CONDITIONS EVALUATION REPORT**. Trích đoạn thật từ project thử (chỉ có starter web, validation, actuator, chưa có starter JDBC):

```
============================
CONDITIONS EVALUATION REPORT
============================

Positive matches:
-----------------
   DispatcherServletAutoConfiguration matched:
      - @ConditionalOnClass found required class 'org.springframework.web.servlet.DispatcherServlet' (OnClassCondition)
      - found 'session' scope (OnWebApplicationCondition)

   JacksonAutoConfiguration.JacksonObjectMapperConfiguration#jacksonObjectMapper matched:
      - @ConditionalOnMissingBean (types: com.fasterxml.jackson.databind.ObjectMapper; SearchStrategy: all) did not find any beans (OnBeanCondition)

Negative matches:
-----------------
   DataSourceAutoConfiguration:
      Did not match:
         - @ConditionalOnClass did not find required class 'org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType' (OnClassCondition)
```

Ba mục này kể cả câu chuyện:

- Có `DispatcherServlet` trên classpath (nhờ starter web), nên Spring MVC được dựng.
- Chưa ai khai báo `ObjectMapper`, nên Boot tạo một cái. Nếu bạn khai báo `@Bean ObjectMapper`, mục này chuyển sang "Negative matches": Boot **lùi lại** nhường chỗ cho bạn. Nguyên tắc này gọi là cấu hình mặc định **back off** khi người dùng tự định nghĩa.
- Không có database vì chưa có class JDBC. Ở M3, thêm `spring-boot-starter-jdbc` (hoặc `data-jdbc`/`data-jpa`) + driver PostgreSQL + `spring.datasource.url`, mục này chuyển sang "matched" và bạn có pool kết nối HikariCP mà không viết dòng nào.

Khi app làm điều gì đó bạn không hiểu ("sao lại có cái này?", "sao không có cái kia?"), báo cáo điều kiện là chỗ đầu tiên cần nhìn. Có actuator thì xem được cùng nội dung qua endpoint `/actuator/conditions` (phải bật lộ endpoint đó, mục 11).

### 5.5. Starter là gì

Starter chỉ là một **file POM** gom sẵn một bộ thư viện ăn khớp nhau. `spring-boot-starter-web` kéo về Spring MVC, Tomcat nhúng, Jackson. Phiên bản của mọi thư viện do BOM `spring-boot-dependencies` quản lý (thông qua parent `spring-boot-starter-parent`), nên bạn không ghi phiên bản cho từng thư viện ([G1.04](../gd1-cong-cu/04-maven.md)).

> ✅ **Tự kiểm tra 5:** Bạn thêm `@Bean Clock clock()` trong `UseCaseConfig`. Nếu một thư viện nào đó cũng tự tạo một bean `Clock` mà **không** dùng `@ConditionalOnMissingBean`, chuyện gì xảy ra?
> <details><summary>Đáp án</summary>Có hai bean cùng kiểu <code>Clock</code>, và mọi chỗ inject <code>Clock</code> báo <code>NoUniqueBeanDefinitionException</code> (kịch bản 2 ở mục 2.3). Auto-configuration viết đúng luôn dùng <code>@ConditionalOnMissingBean</code> để tránh chuyện này: thấy bạn đã có <code>Clock</code> thì nó không tạo nữa.</details>

---

## 6. Hành trình một request

Request `POST /v1/events/42/holds` với body `{"customerId":"u1","seats":["A1","A2"]}` đi qua những bước sau:

```
① Tomcat nhận kết nối, lấy một thread trong pool (mặc định tối đa 200)
② Chuỗi Filter (M7: xác thực; INF-07: gắn correlation ID vào log)
③ DispatcherServlet tìm handler theo method + path
      không path nào khớp            → 404
      path khớp nhưng sai method     → 405 + Allow
   → HoldController#create
④ Chuẩn bị tham số
      @PathVariable eventId = "42"
      @RequestBody: HttpMessageConverter (Jackson) đọc JSON → record HoldRequest
         JSON hỏng / sai kiểu         → HttpMessageNotReadableException → 400
         Content-Type không phải JSON → 415
⑤ @Valid: Bean Validation kiểm tra @NotEmpty, @Size(max = 8)
         vi phạm                      → MethodArgumentNotValidException → 400
⑥ Gọi controller: body.toCommand() (SeatCode.parse) → HoldSeats.execute() → Event.hold()
         SeatCode.parse lỗi           → InvalidInputException     → 422
         ghế không trống              → SeatNotAvailableException → 409
⑦ Trả ResponseEntity 201 + Location; Jackson ghi HoldResponse thành JSON
         (Instant → "2027-03-01T13:10:00Z": Boot cấu hình Jackson ghi thời điểm dạng ISO-8601)
⑧ Mọi exception ở ④–⑥ đi tới HandlerExceptionResolver → @RestControllerAdvice (mục 8)
   → ProblemDetail → body application/problem+json
```

Các phản hồi lỗi ở ③–⑤ là thứ Spring sinh sẵn (khi bạn bật Problem Details, mục 8). Kết quả thật từ project thử:

```
JSON hỏng        → 400 {"type":"about:blank","title":"Bad Request","status":400,"detail":"Failed to read request","instance":"/v1/events/42/holds"}
seats rỗng       → 400 {"type":"about:blank","title":"Bad Request","status":400,"detail":"Invalid request content.","instance":"/v1/events/42/holds"}
Content-Type sai → 415 {"type":"about:blank","title":"Unsupported Media Type","status":415,"detail":"Content-Type 'text/plain;charset=UTF-8' is not supported.","instance":"/v1/events/42/holds"}
GET thay vì POST → 405, header Allow: POST, {"type":"about:blank","title":"Method Not Allowed","status":405,"detail":"Method 'GET' is not supported.",...}
```

So với Bài 6 của G4.01, bạn không viết dòng nào cho các trường hợp này. Nhưng để ý: body có trường lạ (`{"customerId":"u1","seats":["A3"],"extra":1}`) vẫn được nhận và trả `201`, vì Spring Boot cấu hình Jackson **bỏ qua trường lạ** theo mặc định. Đó là lý do [G4.02](02-openapi-grpc-graphql.md) (mục 3.2) cảnh báo spec và code có thể lệch nhau.

**Về thread:** một request chiếm một thread từ ① đến ⑦. Use case chờ database 50 ms thì thread đó ngồi chờ 50 ms. 200 request chậm cùng lúc là hết thread, request thứ 201 phải xếp hàng. Từ Spring Boot 3.2 (với Java 21 trở lên), đặt `spring.threads.virtual.enabled=true` để dùng **virtual thread**: mỗi request một thread ảo rất rẻ, chờ I/O không chiếm thread hệ điều hành ([G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)). Ở M3 chưa cần; nhắc lại ở M8 khi đo tải.

---

## 7. Controller → use case → domain trong TicketHub

### 7.1. Bố cục package

```
io.tickethub
├── TicketHubApiApplication      @SpringBootApplication (composition root mới)
├── domain/                      KHÔNG có annotation Spring. Dùng lại nguyên vẹn từ M0
│   ├── Event, Seat, SeatCode, Hold, ...
│   └── error/                   DomainException và các lớp con
├── application/                 KHÔNG có annotation Spring
│   ├── HoldSeats, HoldSeatsCommand
│   └── port/EventRepository
├── infrastructure/              Spring được phép ở đây
│   ├── UseCaseConfig            @Configuration: lắp use case
│   ├── HoldProperties           @ConfigurationProperties
│   └── InMemoryEventRepository  @Repository (M3: thay bằng JDBC + PostgreSQL)
├── web/                         Spring MVC: thay cho gói cli của M0
│   ├── HoldController, HoldRequest, HoldResponse
│   └── ApiExceptionHandler      @RestControllerAdvice
└── cli/                         (nếu giữ CLI) cùng dùng các use case trên
```

Backlog M0 đã hứa: *"Domain viết bằng Java thuần (không annotation Spring) sẽ dùng lại nguyên vẹn ở M3"*. Bố cục này giữ lời hứa đó.

### 7.2. Quyết định: use case có gắn `@Service` không?

| Phương án | Ưu | Nhược |
|---|---|---|
| A. `@Service` trên `HoldSeats` | Ít code lắp ráp; cách phổ biến nhất trên mạng | Tầng `application` import Spring; DOM-05 yêu cầu `application` không phụ thuộc framework |
| **B. `@Bean` trong `UseCaseConfig` ở `infrastructure`** (chọn) | `application` vẫn là Java thuần; CLI và REST dùng chung use case; lắp ráp **tường minh**, đọc một file là thấy | Thêm vài dòng cho mỗi use case |

TicketHub chọn **B**, vì nó nhất quán với quyết định tách lớp ở DOM-05 và giá phải trả rất nhỏ. Đây là đánh đổi thật: nhiều đội chọn A và chấp nhận một annotation trong `application`. Điều quan trọng là **chọn có chủ đích và ghi vào ADR**.

Câu hỏi khó hơn là **transaction**. `@Transactional` là annotation Spring; đặt lên `HoldSeats` là phá phương án B. Ba cách:

1. Bọc use case bằng một **decorator** ở `infrastructure` dùng `TransactionTemplate` (mở transaction bằng code, không cần annotation).
2. Đặt `@Transactional` trên một lớp mỏng ở `infrastructure` gọi use case.
3. Chấp nhận `@Transactional` trong `application` (thực dụng, rất phổ biến).

Quyết định cụ thể để tới [G4.06](06-transaction.md), khi bạn đã học transaction. Ở đây chỉ cần thấy: kiến trúc sạch có giá, và giá đó lộ ra đúng ở những chỗ như thế này.

### 7.3. Code minh họa

DTO chỉ kiểm tra **hình dạng**; luật nghiệp vụ vẫn ở domain (`SeatCode.parse`, `Event.hold`):

```java
/** Body của POST /v1/events/{eventId}/holds. Chỉ kiểm tra HÌNH DẠNG, không kiểm tra luật. */
record HoldRequest(
    @NotBlank String customerId, @NotEmpty @Size(max = 8) List<@NotBlank String> seats) {

  HoldSeatsCommand toCommand(EventId eventId) {
    var codes = seats.stream().map(SeatCode::parse).collect(Collectors.toSet());
    return new HoldSeatsCommand(eventId, new CustomerId(customerId), codes);
  }
}

/** Hình dạng JSON trả về cho client. Tách khỏi domain để domain đổi thoải mái. */
record HoldResponse(String id, String eventId, List<String> seats, Instant expiresAt) {

  static HoldResponse from(Hold hold) {
    List<String> seats = hold.seats().stream().sorted().map(SeatCode::toString).toList();
    return new HoldResponse(hold.id().value(), hold.eventId().value(), seats, hold.expiresAt());
  }
}
```

Controller **mỏng**: chuyển HTTP thành command, gọi use case, chuyển kết quả thành HTTP. Không có `if` nghiệp vụ nào:

```java
@RestController
@RequestMapping("/v1/events/{eventId}/holds")
class HoldController {

  private final HoldSeats holdSeats;

  HoldController(HoldSeats holdSeats) {
    this.holdSeats = holdSeats;
  }

  @PostMapping
  ResponseEntity<HoldResponse> create(
      @PathVariable String eventId, @Valid @RequestBody HoldRequest body) {
    Hold hold = holdSeats.execute(body.toCommand(new EventId(eventId)));
    URI location = URI.create("/v1/holds/" + hold.id().value());
    return ResponseEntity.created(location).body(HoldResponse.from(hold));
  }
}
```

Use case: Java thuần, y hệt kiểu DOM-05.

```java
/** Use case giữ ghế. Không có annotation Spring nào. */
public class HoldSeats {
  private final EventRepository events;
  private final Clock clock;
  private final Duration ttl;

  public HoldSeats(EventRepository events, Clock clock, Duration ttl) {
    this.events = events;
    this.clock = clock;
    this.ttl = ttl;
  }

  public Hold execute(HoldSeatsCommand cmd) {
    Event event =
        events
            .findById(cmd.eventId())
            .orElseThrow(() -> new EventNotFoundException(cmd.eventId().value()));
    return event.hold(cmd.customer(), cmd.seats(), clock.instant(), ttl);
  }
}
```

(Trong project thử, `Event`, `Hold`, các ID record là bản rút gọn chỉ đủ để chạy; bản thật làm ở các story SEAT của M0.) Câu hỏi kiểm tra của [G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md) áp dụng ở đây: *"Nếu thay REST bằng CLI, đoạn code này có phải viết lại không?"* Controller và DTO: có (chúng là adapter). Use case và domain: không.

---

## 8. Xử lý lỗi tập trung với `@RestControllerAdvice`

### 8.1. Cơ chế

Khi controller (hoặc thứ nó gọi) ném exception, Spring MVC hỏi lần lượt các `HandlerExceptionResolver`. Resolver quan trọng nhất tìm method có `@ExceptionHandler` phù hợp trong controller đó, rồi trong các class `@ControllerAdvice`/`@RestControllerAdvice` (áp cho **mọi** controller). Nếu nhiều handler cùng khớp, Spring chọn handler có kiểu exception **gần nhất** trong cây kế thừa: handler cho `SeatNotAvailableException` thắng handler cho `DomainException`, handler cho `DomainException` thắng handler cho `Exception`.

Trả về `ProblemDetail` (lớp có sẵn từ Spring Framework 6) thì Spring tự ghi body dạng `application/problem+json`, và tự điền `instance` bằng đường dẫn request nếu bạn không điền.

### 8.2. Hai cách nhận lỗi của chính Spring MVC dưới dạng Problem Details

Các lỗi `400`/`405`/`415` ở mục 6 không phải exception của bạn. Muốn chúng cũng ra Problem Details:

- Đặt `spring.mvc.problemdetails.enabled=true`: Spring Boot đăng ký sẵn một advice cho việc này. Nhưng advice đó có `@ConditionalOnMissingBean(ResponseEntityExceptionHandler.class)`, tức nó **lùi lại** nếu bạn tự có.
- **Kế thừa `ResponseEntityExceptionHandler`** trong advice của bạn (chọn cho TicketHub): một chỗ duy nhất cho cả lỗi Spring lẫn lỗi domain.

### 8.3. Code: bảng ánh xạ của G4.01 thành code

```java
/** Nơi DUY NHẤT dịch lỗi (domain + Spring MVC) sang HTTP theo RFC 9457. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
  private static final String BASE = "https://tickethub.example/problems/";

  @ExceptionHandler(DomainException.class)
  ProblemDetail handleDomain(DomainException e) {
    ProblemDetail p =
        switch (e) {
          case SeatNotAvailableException s -> {
            var pd = problem(HttpStatus.CONFLICT, "seat-not-available", "Ghế không còn trống", e);
            pd.setProperty("seat", s.seat().toString());
            pd.setProperty("seatStatus", s.status().name());
            yield pd;
          }
          case HoldExpiredException h -> {
            var pd = problem(HttpStatus.CONFLICT, "hold-expired", "Lần giữ đã hết hạn", e);
            pd.setProperty("holdId", h.holdId());
            yield pd;
          }
          case InvalidSeatTransitionException t ->
              problem(HttpStatus.CONFLICT, "invalid-seat-transition", "Trạng thái ghế không cho phép", e);
          case EventNotFoundException n ->
              problem(HttpStatus.NOT_FOUND, "event-not-found", "Không tìm thấy sự kiện", e);
          case InvalidInputException i ->
              problem(HttpStatus.UNPROCESSABLE_ENTITY, "invalid-input", "Dữ liệu không hợp lệ", e);
          default -> {
            log.warn("DomainException chưa được ánh xạ: {}", e.getClass().getName());
            yield problem(HttpStatus.UNPROCESSABLE_ENTITY, "domain-error", "Yêu cầu bị từ chối", e);
          }
        };
    return p;
  }

  @ExceptionHandler(Exception.class)
  ProblemDetail handleUnexpected(Exception e) {
    log.error("Lỗi không lường trước", e); // stack trace chỉ nằm trong log
    ProblemDetail p =
        ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Đã có lỗi phía máy chủ.");
    p.setTitle("Lỗi máy chủ");
    return p;
  }

  private static ProblemDetail problem(
      HttpStatus status, String slug, String title, DomainException e) {
    ProblemDetail p = ProblemDetail.forStatusAndDetail(status, e.getMessage());
    p.setType(URI.create(BASE + slug));
    p.setTitle(title);
    return p;
  }
}
```

(Trong project thử, `HoldExpiredException` và `EventNotFoundException` được viết thêm theo glossary vì code M0 chưa có. `UNPROCESSABLE_ENTITY` là tên hằng số cho mã 422 trong Spring 6; xem mục 12 về tên mới trong Spring 7.)

Kết quả thật khi giữ A2 đang bị giữ:

```
HTTP/1.1 409
Content-Type: application/problem+json

{"type":"https://tickethub.example/problems/seat-not-available","title":"Ghế không còn trống","status":409,
 "detail":"Ghế A2 không còn trống (trạng thái: HELD)","instance":"/v1/events/42/holds","seat":"A2","seatStatus":"HELD"}
```

Ba điều đáng chú ý trong code:

1. **Nhánh `default` tồn tại vì `DomainException` chưa `sealed`.** Ở M3, khi đổi thành `sealed ... permits ...` ([G4.01](01-rest-api.md), mục 6.3), xóa nhánh `default`: thêm exception mới mà quên ánh xạ thì trình biên dịch báo lỗi ngay.
2. **Handler `Exception.class` không làm hỏng lỗi của Spring MVC.** `ResponseEntityExceptionHandler` có handler riêng cho từng exception của Spring, cụ thể hơn `Exception`, nên chúng thắng (quy tắc "gần nhất" ở 8.1). Kết quả thật ở mục 6 xác nhận điều đó.
3. **`500` chỉ có câu chung chung**, chi tiết nằm trong log. Ở INF-07/M6, thêm `traceId` vào body để tra log.

---

## 9. Cấu hình và profile

### 9.1. Cấu hình kiểu chặt bằng `record`

```yaml
# application.yml
tickethub:
  hold:
    default-ttl: 10m
    max-seats: 8
```

```java
/** Cấu hình giữ ghế, đọc từ các khóa tickethub.hold.* */
@Validated
@ConfigurationProperties("tickethub.hold")
public record HoldProperties(@NotNull Duration defaultTtl, @Min(1) @Max(20) int maxSeats) {}
```

- `default-ttl: 10m` tự chuyển thành `Duration` 10 phút. Trong lần chạy thử, hold tạo lúc `02:15:41` có `expiresAt` là `02:25:41`.
- `record` một constructor được bind qua constructor; class được đăng ký nhờ `@ConfigurationPropertiesScan` trên class ứng dụng.
- `@Validated` kiểm tra cấu hình **lúc khởi động**. Chạy thử với `--tickethub.hold.max-seats=50`, app **không khởi động** và in:

```
APPLICATION FAILED TO START
***************************

Description:

Binding to target io.tickethub.infrastructure.HoldProperties failed:

    Property: tickethub.hold.maxSeats
    Value: "50"
    Origin: "tickethub.hold.max-seats" from property source "commandLineArgs"
    Reason: must be less than or equal to 20
```

Lỗi cấu hình lộ ra lúc deploy, không phải lúc 20:00 tối mở bán. Đó là lý do chọn `@ConfigurationProperties` thay vì rải `@Value("${tickethub.hold.max-seats}")` khắp nơi: một chỗ, có kiểu, có kiểm tra, dễ test (`new HoldProperties(Duration.ofMinutes(1), 8)`).

### 9.2. Nguồn cấu hình và thứ tự ưu tiên

Cùng một khóa có thể được đặt ở nhiều nơi. Nguồn **ưu tiên cao hơn thắng**. Rút gọn những nguồn bạn hay dùng, từ cao xuống thấp:

```
1. Đối số dòng lệnh            --tickethub.hold.default-ttl=2m
2. Biến môi trường             TICKETHUB_HOLD_DEFAULTTTL=2m
3. application-{profile}.yml   (file theo profile)
4. application.yml             (file mặc định)
```

Tên biến môi trường theo quy tắc **relaxed binding**: chữ hoa, dấu `.` thành `_`, bỏ dấu `-`. Chạy thử với `TICKETHUB_HOLD_DEFAULTTTL=2m`, hold tạo lúc `02:41:48` có `expiresAt` `02:43:48`: biến môi trường đã đè giá trị `10m` trong file.

Đây là nền của nguyên tắc 12-Factor "cấu hình nằm trong môi trường" ([G6.03](../gd6-devops/03-moi-truong-12factor.md)): cùng một file jar chạy ở dev, staging, prod, chỉ khác biến môi trường.

### 9.3. Profile

```yaml
# application.yml — giá trị chung
spring:
  datasource:
    url: ${DB_URL}            # bắt buộc lấy từ môi trường
    username: ${DB_USER}
    password: ${DB_PASSWORD}  # KHÔNG bao giờ ghi mật khẩu thật vào file
---
spring:
  config:
    activate:
      on-profile: dev
  datasource:
    url: jdbc:postgresql://localhost:5432/tickethub
    username: tickethub
    password: tickethub       # chỉ cho database trên máy bạn
```

Bật profile bằng `--spring.profiles.active=dev` hoặc biến môi trường `SPRING_PROFILES_ACTIVE=dev`. Dấu `---` tách file YAML thành nhiều tài liệu; tài liệu có `on-profile` chỉ áp dụng khi profile đó bật. Cũng có thể tách thành file `application-dev.yml`. Bí mật của staging/prod lấy từ biến môi trường hoặc kho bí mật ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

---

## 10. Test với Spring: chọn đúng tầng

### 10.1. Tháp test của một app Spring

| Kiểu | Khởi động gì | Thời gian | Dùng cho | Tỷ lệ |
|---|---|---|---|---|
| **JUnit thuần** | Không có Spring | Mili giây | Domain, use case (với fake repository, `Clock.fixed`) | **Nhiều nhất** |
| **`@WebMvcTest(HoldController.class)`** | Chỉ tầng web: controller, advice, Jackson, validation. **Không** tạo `@Service`, `@Repository` | Vài giây | Mapping URL, status, header, JSON, lỗi `4xx` | Mỗi controller vài test |
| **`@JdbcTest` / `@DataJdbcTest` / `@DataJpaTest`** | Chỉ tầng dữ liệu | Vài giây (+ Testcontainers) | Repository với PostgreSQL thật | Mỗi repository vài test |
| **`@SpringBootTest`** | Toàn bộ app | Lâu nhất | Vài luồng đầu-cuối | Ít |

Vì domain và application của TicketHub không phụ thuộc Spring, phần lớn test vẫn là JUnit thuần như ở M0 ([G5.01](../gd5-kiem-thu/01-unit-test.md)). Spring chỉ xuất hiện ở test của adapter.

### 10.2. `@WebMvcTest`: test controller mà không cần use case thật

```java
@WebMvcTest(HoldController.class)
class HoldControllerTest {

  @Autowired MockMvc mvc;

  @MockitoBean HoldSeats holdSeats; // use case giả; Spring đặt nó vào context thay bean thật

  @Test
  void seatTakenBecomes409ProblemDetail() throws Exception {
    when(holdSeats.execute(any()))
        .thenThrow(new SeatNotAvailableException(SeatCode.parse("A1"), SeatStatus.HELD));

    mvc.perform(
            post("/v1/events/42/holds")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":\"u1\",\"seats\":[\"A1\"]}"))
        .andExpect(status().isConflict())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("https://tickethub.example/problems/seat-not-available"))
        .andExpect(jsonPath("$.seat").value("A1"));
  }

  @Test
  void emptySeatListIs400() throws Exception {
    mvc.perform(
            post("/v1/events/42/holds")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":\"u1\",\"seats\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }
}
```

(Bỏ qua các dòng `import`. Bộ test trong project thử có 5 test như vậy: `201` + `Location`, `409`, `400` mảng rỗng, `400` JSON hỏng, `422` mã ghế sai. Cả 5 đều xanh.)

- **`MockMvc`** gửi request **giả** vào `DispatcherServlet` mà không mở cổng mạng: nhanh, nhưng vẫn đi qua đúng các bước ③–⑧ ở mục 6.
- **`@MockitoBean`** (Spring Framework 6.2, dùng được từ Spring Boot 3.4) đặt một mock Mockito vào context thay cho bean thật. Tài liệu cũ dùng `@MockBean`: annotation này **bị khuyến cáo ngừng dùng từ Boot 3.4** và **đã bị xóa ở Boot 4**.
- Test này không cần biết `Event.hold` cài thế nào: luật nghiệp vụ đã có test JUnit thuần riêng. Ở đây chỉ kiểm tra **phần dịch HTTP**.

### 10.3. Test dữ liệu và test toàn app

Với PostgreSQL ở M3, dùng test slice dữ liệu cộng **Testcontainers** (một PostgreSQL thật chạy trong Docker cho mỗi lần test). Từ Spring Boot 3.1, annotation `@ServiceConnection` trên container giúp Spring tự lấy URL, user, mật khẩu của container đó. Các slice dữ liệu có thể thay database bằng database nhúng; muốn chắc chắn dùng database thật thì đánh dấu `@AutoConfigureTestDatabase(replace = Replace.NONE)`. Chi tiết ở [G5.03](../gd5-kiem-thu/03-integration-test.md).

**Một chi tiết hiệu năng:** Spring **lưu lại context** giữa các test có cùng cấu hình. Mỗi tổ hợp `@MockitoBean` khác nhau là một context mới phải khởi động lại. Rải `@MockitoBean` lung tung trong 50 class test thì bộ test chậm đi rõ rệt.

---

## 11. Actuator: app tự báo tình trạng

Thêm `spring-boot-starter-actuator`, app có sẵn các endpoint quản trị:

- `/actuator/health`: trong lần chạy thử trả `{"status":"UP"}`. Ở M5–M6, load balancer và Kubernetes dùng nó để biết app còn sống, đã sẵn sàng nhận request chưa ([G7.03](../gd7-giam-sat/03-health-alerting.md)). Khi có database, health tự kiểm tra cả kết nối database.
- `/actuator/metrics`, `/actuator/prometheus` (cần thêm thư viện Micrometer Prometheus): số request, thời gian phản hồi, số thread, pool kết nối ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)).

Mặc định, qua HTTP chỉ lộ `health`. Mở thêm bằng `management.endpoints.web.exposure.include`. **Không bao giờ** mở `env`, `heapdump`, `configprops` ra Internet: chúng có thể lộ cấu hình và dữ liệu trong bộ nhớ.

---

## 12. Spring Boot 4: những gì khác

Spring Boot 4.0 ra cuối 2025, dựa trên Spring Framework 7. Các khái niệm trong bài (IoC, bean, auto-configuration, `@Conditional`, proxy, `ProblemDetail`, profile, test slice) **không đổi**. Những thay đổi bạn sẽ gặp khi đọc tài liệu mới (đã đối chiếu với các jar Boot 4.2.0):

| Chủ đề | Boot 3.x (bài này) | Boot 4.x |
|---|---|---|
| Auto-configuration | Phần lớn trong một jar `spring-boot-autoconfigure` | Tách thành nhiều module nhỏ theo công nghệ (ví dụ `spring-boot-webmvc`), có starter mới như `spring-boot-starter-webmvc` |
| Package của `@WebMvcTest` | `org.springframework.boot.test.autoconfigure.web.servlet` | `org.springframework.boot.webmvc.test.autoconfigure` |
| `@MockBean` | Bị khuyến cáo bỏ, dùng `@MockitoBean` | Đã xóa |
| Jackson | Jackson 2 (`com.fasterxml.jackson`) | Jackson 3 (package `tools.jackson`) |
| Hằng số cho mã 422 | `HttpStatus.UNPROCESSABLE_ENTITY` | Có thêm `HttpStatus.UNPROCESSABLE_CONTENT` (tên theo RFC 9110) |

Khi bắt đầu M3, hãy chọn phiên bản Boot mới nhất có hỗ trợ và đọc ghi chú di chuyển (migration guide) của phiên bản đó.

---

## 13. Luyện tập

Tất cả bài chạy bằng Java thuần trong thư mục nháp **ngoài repo**. Trên Windows, thêm `-Dstdout.encoding=UTF-8` nếu tiếng Việt hiện sai dấu.

### Bài 1. Container mini

(a) **Trước khi chạy** `MiniContainer.java` ở mục 2.3, che phần kết quả lại và tự viết ra giấy trace của kịch bản 1. Rồi chạy và so.

(b) Thêm hỗ trợ `@Primary`: khai báo annotation `@Primary` (giữ lại lúc chạy, `RetentionPolicy.RUNTIME`), gắn nó lên `JdbcEventRepository`. Khi `resolve` gặp nhiều ứng viên, nếu **đúng một** ứng viên có `@Primary` thì chọn nó; nếu không thì vẫn báo lỗi như cũ.

**Kết quả mong đợi** cho kịch bản 2 sau khi làm (b):

```
Kịch bản 2: có hai EventRepository
  tạo HoldSeats, cần [EventRepository, SystemClock]
    tạo JdbcEventRepository, cần []
    xong JdbcEventRepository
    tạo SystemClock, cần []
    xong SystemClock
  xong HoldSeats
```

<details>
<summary>💡 Gợi ý</summary>

`Class.isAnnotationPresent(Primary.class)` chỉ trả `true` nếu annotation được giữ lại lúc chạy. Quên `@Retention(RetentionPolicy.RUNTIME)` thì mặc định là `CLASS`: annotation có trong file `.class` nhưng reflection không thấy, và bạn sẽ mất 20 phút tự hỏi vì sao.

</details>

<details>
<summary>🔑 Lời giải (b)</summary>

Thêm import và annotation:

```java
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

// trong class MiniContainer
@Retention(RetentionPolicy.RUNTIME)
@interface Primary {}

@Primary
static class JdbcEventRepository implements EventRepository {}
```

Sửa `resolve`:

```java
private Class<?> resolve(Class<?> type) {
  List<Class<?>> matches = definitions.stream().filter(type::isAssignableFrom).toList();
  if (matches.isEmpty()) {
    throw new IllegalStateException("Không có bean nào kiểu " + type.getSimpleName());
  }
  if (matches.size() > 1) {
    List<Class<?>> primaries =
        matches.stream().filter(c -> c.isAnnotationPresent(Primary.class)).toList();
    if (primaries.size() == 1) {
      return primaries.get(0);
    }
    throw new IllegalStateException(
        "Cần 1 bean kiểu " + type.getSimpleName() + " nhưng có " + names(matches.toArray(Class[]::new)));
  }
  return matches.get(0);
}
```

Spring làm gần đúng như vậy, cộng thêm `@Qualifier` (chọn theo tên) và một số quy tắc ưu tiên khác. Ở TicketHub M3, cách dùng thực tế thường là **profile** hoặc **điều kiện**: profile `test` có `InMemoryEventRepository`, profile mặc định có repository JDBC, nên lúc nào cũng chỉ có một ứng viên.

</details>

### Bài 2. Proxy và tự gọi

(a) **Trước khi chạy** `ProxyDemo.java` ở mục 4.2, đoán kết quả lần gọi 2. (b) Sửa **một dòng** trong interface để lần gọi 2 nằm trong **một** transaction bao cả hai lần `confirm`. Kết quả mong đợi:

```
2) Gọi confirmAll, bên trong tự gọi confirm:
  BEGIN  confirmAll
    confirm h-2
    confirm h-3
  COMMIT confirmAll
```

(c) Giả sử bạn muốn **mỗi** hold được xác nhận trong transaction **riêng** (hold này lỗi không làm hỏng hold kia). Cách sửa ở (b) có đạt được không? Phải làm gì?

<details>
<summary>🔑 Lời giải</summary>

(a) Hai dòng `confirm h-2`, `confirm h-3` mà không có `BEGIN`/`COMMIT` nào (giải thích ở mục 4.2).

(b) Gắn `@Tx` lên `confirmAll` trong interface: `@Tx void confirmAll(List<String> holdIds);`. Lời gọi từ ngoài vào `confirmAll` đi qua proxy, nên được bọc. Hai lần `confirm` bên trong vẫn không qua proxy, nhưng chúng đã nằm trong transaction của `confirmAll`.

(c) Không: (b) cho **một** transaction chung, một hold lỗi thì rollback tất cả. Muốn transaction riêng cho từng hold, mỗi lời gọi `confirm` phải **đi qua proxy**: chuyển vòng lặp ra một bean khác (ví dụ use case `ConfirmMany` nhận `BookingService` đã được proxy qua constructor và gọi `service.confirm(id)` trong vòng lặp). Trong Spring thật còn cần chú ý cách lan truyền transaction (propagation), sẽ học ở [G4.06](06-transaction.md).

</details>

### Bài 3. Đọc báo cáo điều kiện

Dựa vào trích đoạn báo cáo ở mục 5.4, trả lời: (a) Vì sao app chưa có pool kết nối database? (b) Bạn cần thêm những gì để có? (c) Bạn tự khai báo một `@Bean ObjectMapper` để đổi cách ghi ngày. Mục nào trong báo cáo thay đổi, và nó chuyển sang đâu?

<details>
<summary>Lời giải</summary>

(a) `DataSourceAutoConfiguration` nằm ở "Negative matches" vì `@ConditionalOnClass` không tìm thấy `EmbeddedDatabaseType`, một class của thư viện JDBC của Spring, tức là chưa có starter JDBC trên classpath.

(b) Thêm starter dữ liệu (`spring-boot-starter-jdbc`, hoặc `data-jdbc`/`data-jpa`), driver PostgreSQL, và cấu hình `spring.datasource.url`, `username`, `password` (từ biến môi trường). Khi đó auto-configuration khớp và tạo pool HikariCP.

(c) Mục `JacksonAutoConfiguration.JacksonObjectMapperConfiguration#jacksonObjectMapper` chuyển từ "Positive matches" sang "Negative matches", vì `@ConditionalOnMissingBean` giờ **tìm thấy** bean `ObjectMapper` của bạn. Boot lùi lại. Lưu ý: tự khai báo `ObjectMapper` là bỏ luôn các tinh chỉnh mặc định của Boot (như ghi thời điểm dạng ISO-8601); thường nên dùng bean kiểu `Jackson2ObjectMapperBuilderCustomizer` để **chỉnh thêm** thay vì thay thế.

</details>

### Bài 4. Tìm lỗi trong controller

Đoạn sau có ít nhất **5** vấn đề. Tìm và sửa.

```java
@RestController
public class BookingController {
  @Autowired private ConfirmBooking confirmBooking;
  private Booking lastBooking;

  @PostMapping("/confirmBooking")
  public Booking confirm(@RequestBody Map<String, String> body) {
    if (body.get("holdId") == null) {
      throw new RuntimeException("thiếu holdId");
    }
    try {
      lastBooking = confirmBooking.execute(new HoldId(body.get("holdId")));
      return lastBooking;
    } catch (HoldExpiredException e) {
      return null;
    }
  }
}
```

<details>
<summary>Lời giải</summary>

1. **Field injection** `@Autowired private`: đổi sang constructor injection, trường `final`.
2. **Trạng thái theo request trong bean singleton** (`lastBooking`): race condition giữa các thread (mục 3.4). Xóa, dùng biến cục bộ.
3. **Động từ trong URL** `/confirmBooking`: theo [G4.01](01-rest-api.md) là `POST /v1/bookings`, trả `201` + `Location`.
4. **`Map<String, String>` thay cho DTO**: không có kiểu, không validate được. Dùng `record ConfirmBookingRequest(@NotBlank String holdId)` + `@Valid`; thiếu `holdId` tự thành `400`.
5. **`throw new RuntimeException`** cho lỗi đầu vào: rơi vào handler `Exception`, thành `500`. Để Bean Validation lo, hoặc ném exception có ánh xạ rõ.
6. **Bắt `HoldExpiredException` rồi trả `null`**: client nhận `200` với body rỗng, mất thông tin lỗi. Bỏ `try/catch`, để advice ánh xạ thành `409` `.../hold-expired`.
7. **Trả thẳng entity domain `Booking`**: dùng DTO `BookingResponse` (G4.01, mục 7.1).

</details>

### Bài 5. Chọn kiểu test

Chọn JUnit thuần, `@WebMvcTest`, slice dữ liệu + Testcontainers, hay `@SpringBootTest` cho: (a) giữ 3 ghế mà 1 ghế đang `HELD` thì không ghế nào bị giữ; (b) `POST .../holds` với `seats: []` trả `400` dạng `problem+json`; (c) repository JDBC lưu rồi đọc lại một hold có 3 ghế; (d) `Instant` trong response ghi dạng `...Z`; (e) chạy thật từ HTTP tới PostgreSQL: giữ ghế rồi xác nhận; (f) `HoldProperties` từ chối `max-seats: 50`.

<details>
<summary>Lời giải</summary>

(a) **JUnit thuần**: luật domain của `Event.hold`. (b) **`@WebMvcTest`**: mapping lỗi tầng web. (c) **Slice dữ liệu + Testcontainers**: SQL thật, kiểu dữ liệu thật của PostgreSQL. (d) **`@WebMvcTest`** (Jackson được cấu hình trong slice web) hoặc `@JsonTest`. (e) **`@SpringBootTest`** + Testcontainers, chỉ vài test cho luồng chính. (f) Có thể test thuần bằng Bean Validation `Validator` trên `new HoldProperties(...)`; hoặc một test khởi động context với thuộc tính đó và kiểm tra context **không** khởi động được (Spring Boot có `ApplicationContextRunner` cho việc này).

</details>

### Bài 6 (tùy chọn, khi có Internet và IDE). Dựng lại project thử

Vào start.spring.io, tạo project Maven, Java 21 trở lên, Spring Boot 3.5.x, dependency: Spring Web, Validation, Spring Boot Actuator. Chép các class ở mục 7.3, 8.3, 9.1 cùng bản rút gọn của `Event`, `Hold`, các ID record vào đúng package ở mục 7.1. Chạy, rồi dùng lại các lệnh `curl` của Bài 6 trong [G4.01](01-rest-api.md) (thêm `customerId` vào body). Kết quả phải khớp các JSON trong bài này. Nếu bạn chọn Boot 4, đối chiếu bảng ở mục 12 khi gặp lỗi import.

---

## 14. Áp dụng vào TicketHub: khung backend của M3

### 14.1. Các quyết định cần chốt (ghi vào ADR)

| # | Quyết định | Lựa chọn đề xuất | Phương án đã cân nhắc |
|---|---|---|---|
| 1 | Phiên bản | Spring Boot mới nhất được hỗ trợ lúc bắt đầu M3; Java 25 như M0 | Giữ Boot 3.x vì tài liệu nhiều hơn |
| 2 | Annotation trong `domain`/`application` | Không có; lắp use case bằng `@Bean` ở `infrastructure` | `@Service` trên use case (mục 7.2) |
| 3 | Kiểu inject | Chỉ constructor injection | Field injection (loại) |
| 4 | Ranh giới transaction | Quyết ở G4.06; ứng viên: decorator dùng `TransactionTemplate` | `@Transactional` trong `application` |
| 5 | Xử lý lỗi | Một `@RestControllerAdvice` kế thừa `ResponseEntityExceptionHandler`; `DomainException` `sealed` | Mỗi controller tự `try/catch` (loại) |
| 6 | Cấu hình | `@ConfigurationProperties` + `@Validated`; profile `dev`, `test`; bí mật từ biến môi trường | `@Value` rải rác (loại) |
| 7 | Server | Tomcat mặc định; virtual thread để dành tới khi đo tải ở M8 | Bật virtual thread ngay |
| 8 | Test | JUnit thuần cho domain/use case; `@WebMvcTest` cho controller; slice dữ liệu + Testcontainers cho repository; vài `@SpringBootTest` | `@SpringBootTest` cho mọi thứ (loại: chậm, khó chẩn đoán) |
| 9 | Actuator | Chỉ lộ `health` (và `prometheus` ở M6) | Lộ hết (loại: rủi ro bảo mật) |

### 14.2. Test case cho khung M3

| # | Tầng | Kiểm tra |
|---|---|---|
| 1 | Kiến trúc | Không class nào trong `io.tickethub.domain` hoặc `io.tickethub.application` import `org.springframework` (một test quét package, hoặc ArchUnit) |
| 2 | Khởi động | Context khởi động được với profile `test` (một `@SpringBootTest` rỗng) |
| 3 | Cấu hình | `max-seats: 50` làm context không khởi động được |
| 4 | Web | Mỗi exception trong bảng ánh xạ G4.01 ra đúng status và `type` (`@WebMvcTest`, use case là `@MockitoBean`) |
| 5 | Web | `500` không chứa tên class hay stack trace |
| 6 | Web | `405` có header `Allow`; `415` khi `Content-Type: text/plain` |
| 7 | Actuator | `/actuator/health` trả `UP`; `/actuator/env` trả `404` |
| 8 | Transaction | (sau G4.06) lưu booking lỗi thì trạng thái ghế được rollback |

### 14.3. Ghi chú cho PR đầu tiên của M3

```markdown
### Khung Spring Boot
- Thêm TicketHubApiApplication, UseCaseConfig (@Bean cho use case), ApiExceptionHandler.
- domain/ và application/ không đổi so với M0; test kiến trúc đảm bảo không import Spring.
- Cấu hình: tickethub.hold.* qua HoldProperties (@Validated). Profile dev dùng PostgreSQL local.
- Đã cân nhắc: @Service trên use case (loại để giữ application độc lập framework, xem ADR).
```

<details>
<summary>🔑 Tham khảo: <code>application.yml</code> khung cho M3 (chỉ mở sau khi tự viết)</summary>

```yaml
tickethub:
  hold:
    default-ttl: 10m
    max-seats: 8

spring:
  application:
    name: tickethub
  datasource:
    url: ${DB_URL}
    username: ${DB_USER}
    password: ${DB_PASSWORD}

management:
  endpoints:
    web:
      exposure:
        include: health

---
spring:
  config:
    activate:
      on-profile: dev
  datasource:
    url: jdbc:postgresql://localhost:5432/tickethub
    username: tickethub
    password: tickethub
```

Profile `test` thường không cần khai báo `datasource` ở đây, vì Testcontainers + `@ServiceConnection` cung cấp kết nối lúc chạy test.

</details>

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Field injection `@Autowired private X x;` | Không `final`, phụ thuộc bị giấu, khó test | Constructor injection |
| Bean singleton giữ trạng thái theo request | Nhiều thread dùng chung, race condition (mục 3.4) | Tham số và biến cục bộ |
| Luật nghiệp vụ trong controller | Thay REST bằng CLI là mất luật | Controller mỏng; luật ở domain |
| Gọi method `@Transactional` từ method khác cùng class | Không qua proxy, không có transaction (mục 4.2) | Gọi từ bean khác; đặt annotation ở method được gọi từ ngoài |
| `@Transactional` trên class/method `final` | CGLIB không tạo được lớp con / không chặn được method | Bỏ `final` cho bean có proxy |
| Ném exception checked trong `@Transactional` và mong rollback | Mặc định chỉ rollback `RuntimeException`/`Error` | Dùng exception unchecked (như `DomainException`) hoặc khai báo `rollbackFor` |
| Đặt class ngoài package của `@SpringBootApplication` | Không được quét, im lặng không báo lỗi | Mọi class dưới `io.tickethub` |
| Hai bean cùng kiểu, không rõ dùng cái nào | `NoUniqueBeanDefinitionException` | Profile, `@Primary`, `@Qualifier` |
| Vòng tròn phụ thuộc | Không tạo được (mục 2.3, kịch bản 4) | Tách lớp thứ ba, hoặc domain event |
| Tự khai báo `ObjectMapper` mới hoàn toàn | Mất cấu hình mặc định của Boot | Dùng customizer để chỉnh thêm |
| Mật khẩu database trong `application.yml` commit lên Git | Lộ bí mật | Biến môi trường, kho bí mật |
| Rải `@Value` khắp nơi | Không kiểu, không kiểm tra, khó tìm | `@ConfigurationProperties` + `@Validated` |
| `@SpringBootTest` cho mọi test | Chậm, lỗi khó khoanh vùng | Đúng slice cho đúng tầng |
| Vẫn dùng `@MockBean` | Bị khuyến cáo bỏ ở 3.4, bị xóa ở 4.0 | `@MockitoBean` |
| Mở mọi endpoint actuator | Lộ cấu hình, heap dump | Chỉ lộ `health` (và metrics cần thiết) |

---

## 16. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Inversion of Control và Dependency Injection khác nhau thế nào?</summary>

IoC là nguyên lý rộng: framework điều khiển luồng và gọi code của bạn, thay vì code của bạn gọi framework. DI là một cách cụ thể để thực hiện IoC cho việc **tạo và nối đối tượng**: đối tượng không tự `new` phụ thuộc mà nhận từ bên ngoài (thường qua constructor). Spring là IoC container dùng DI. Bạn vẫn có thể làm DI không cần container, như composition root tự viết ở DOM-05.

</details>

<details>
<summary><b>Q2.</b> Auto-configuration của Spring Boot hoạt động thế nào?</summary>

`@EnableAutoConfiguration` nạp danh sách lớp auto-configuration từ file `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` trong các jar. Mỗi lớp là một `@Configuration` có điều kiện `@ConditionalOnClass`, `@ConditionalOnMissingBean`, `@ConditionalOnProperty`... Spring đánh giá điều kiện lúc khởi động: thư viện có trên classpath và người dùng chưa tự khai báo thì tạo bean mặc định. Người dùng tự khai báo thì cấu hình mặc định lùi lại. Xem kết quả đánh giá bằng `--debug` (conditions evaluation report) hoặc `/actuator/conditions`.

</details>

<details>
<summary><b>Q3.</b> Vì sao @Transactional đôi khi không có tác dụng?</summary>

Vì nó chạy bằng proxy bọc quanh bean. Các trường hợp thường gặp: (1) gọi từ method khác trong cùng class (`this.method()` không qua proxy); (2) method `private` hoặc `final`, class `final` (proxy lớp con không ghi đè được); (3) đối tượng tự `new` thay vì lấy từ container (không có proxy); (4) exception checked không gây rollback theo mặc định; (5) bắt exception bên trong method nên proxy không thấy lỗi để rollback.

</details>

<details>
<summary><b>Q4.</b> Bean mặc định có scope gì? Hệ quả với đa luồng?</summary>

Singleton: một đối tượng trong container, dùng chung cho mọi request trên mọi thread của server. Vì vậy bean phải không có trạng thái thay đổi theo request (hoặc trạng thái đó phải an toàn đa luồng). Dữ liệu của request đi qua tham số và biến cục bộ.

</details>

<details>
<summary><b>Q5.</b> @WebMvcTest khác @SpringBootTest thế nào? Khi nào dùng cái nào?</summary>

`@WebMvcTest` chỉ khởi động tầng web (controller, advice, converter JSON, validation), không tạo service/repository; các phụ thuộc của controller được thay bằng mock (`@MockitoBean`); dùng `MockMvc` gửi request giả mà không mở cổng mạng. Nhanh, dùng để kiểm tra mapping, status, JSON, lỗi. `@SpringBootTest` khởi động toàn bộ context (có thể cả server thật), chậm, dùng cho số ít test luồng đầu-cuối. Luật nghiệp vụ thì test bằng JUnit thuần, không cần Spring.

</details>

<details>
<summary><b>Q6.</b> Spring Boot tìm giá trị cấu hình theo thứ tự nào?</summary>

Nhiều nguồn, nguồn ưu tiên cao thắng. Những nguồn hay dùng, từ cao xuống thấp: đối số dòng lệnh, thuộc tính hệ thống Java, biến môi trường, file cấu hình theo profile (`application-{profile}.yml`), file mặc định (`application.yml`); file nằm ngoài jar thắng file trong jar. Biến môi trường dùng relaxed binding (`TICKETHUB_HOLD_DEFAULTTTL` cho `tickethub.hold.default-ttl`). Nhờ vậy cùng một jar chạy ở mọi môi trường, chỉ khác biến môi trường.

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt (đọc lại sau 1 ngày)

- Spring IoC container làm đúng việc của `TicketHubApp.main` ở DOM-05: tìm class cài đặt theo kiểu, tạo theo thứ tự phụ thuộc, giữ singleton. "Không có / nhiều hơn một / vòng tròn" là ba lỗi lắp ráp cơ bản.
- `@Component` = "đưa vào danh sách khi quét"; `@Bean` = "tôi tự viết `new`"; `@Autowired` thường không cần với một constructor.
- Bean singleton dùng chung cho mọi thread: không giữ trạng thái theo request.
- `@Transactional` là proxy: không qua proxy (tự gọi, `final`, tự `new`) thì không có transaction.
- Auto-configuration = danh sách `@Configuration` có `@Conditional`; người dùng tự khai báo thì nó lùi lại; xem bằng `--debug`.
- Request: Tomcat thread → `DispatcherServlet` → chuẩn bị tham số (Jackson, `@Valid`) → controller mỏng → use case → domain → JSON; lỗi → `@RestControllerAdvice` → `ProblemDetail`.
- Cấu hình bằng `@ConfigurationProperties` + `@Validated`; biến môi trường đè file; bí mật không bao giờ vào Git.
- Test: JUnit thuần nhiều nhất; `@WebMvcTest` + `@MockitoBean` cho controller; slice dữ liệu + Testcontainers; ít `@SpringBootTest`.

### 17.2. Flashcard

| Hỏi | Đáp |
|---|---|
| `@SpringBootApplication` gồm những gì? | `@SpringBootConfiguration` + `@ComponentScan` + `@EnableAutoConfiguration` |
| Auto-configuration được liệt kê ở file nào? | `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` |
| Annotation nào làm cấu hình mặc định "lùi lại"? | `@ConditionalOnMissingBean` |
| Xem vì sao một auto-configuration không chạy? | `--debug` → conditions evaluation report |
| Lỗi khi có hai bean cùng kiểu? | `NoUniqueBeanDefinitionException` |
| Tomcat mặc định tối đa bao nhiêu thread? | 200 |
| `@Transactional` rollback mặc định với loại exception nào? | `RuntimeException` và `Error` |
| Annotation thay `@MockBean`? | `@MockitoBean` |
| Biến môi trường cho `tickethub.hold.default-ttl`? | `TICKETHUB_HOLD_DEFAULTTTL` |
| Endpoint actuator lộ mặc định qua HTTP? | `health` |

### 17.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn biết Java nhưng chưa biết Spring: **"Khi tôi viết `@Transactional` trên một method, ai mở transaction, lúc nào, và vì sao gọi method đó từ một method khác cùng class thì transaction biến mất?"** Nếu bạn vẽ được hình "giám sát viên đứng giữa" và chỉ ra `this` trỏ vào đâu, bạn đã hiểu phần khó nhất của bài.

### 17.4. Luyện thêm

- Các hướng dẫn chính thức ở spring.io/guides, bắt đầu với "Building a RESTful Web Service" và "Validating Form Input". Làm xong mỗi hướng dẫn, chạy với `--debug` và tìm trong báo cáo điều kiện những auto-configuration mà hướng dẫn đó đã kích hoạt.
- Mở mã nguồn một auto-configuration bạn dùng (Ctrl+Click vào tên class trong IDE, [G1.07](../gd1-cong-cu/07-ide-debugger.md)), đọc các `@Conditional...` và đoán khi nào nó chạy.

## Đọc thêm

- Tài liệu Spring Framework (docs.spring.io/spring-framework/reference): phần "Core Technologies → The IoC Container" và "Data Access → Transaction Management" (mục về proxy và self-invocation).
- Tài liệu Spring Boot (docs.spring.io/spring-boot/reference): "Auto-configuration", "Externalized Configuration", "Testing", "Actuator".
- Release notes và migration guide của phiên bản Spring Boot bạn chọn ở M3 (wiki GitHub của dự án spring-projects/spring-boot).
- Craig Walls, *Spring in Action* (Manning), ấn bản mới nhất.
- Mark Heckler, *Spring Boot: Up and Running* (O'Reilly, 2021).
