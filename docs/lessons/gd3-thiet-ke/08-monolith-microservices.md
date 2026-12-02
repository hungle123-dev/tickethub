# G3.08 — Modular monolith, microservices, event-driven

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M2, M6, M8) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 1,5 giờ |
| **Cần biết trước** | [G3.07 Kiến trúc phân tầng](07-kien-truc-phan-tang.md) (port, adapter) · [G3.09 DDD](09-ddd.md) (aggregate, bounded context, domain event) · nên có [G0.16 Mạng](../gd0-nen-tang/16-mang-may-tinh.md) (HTTP, TCP) |
| **Dùng cho** | **M2** thiết kế modular monolith (chính) · M6 gửi email qua queue · **M8** tách Payment service, Saga + Outbox · ADR chọn modular monolith |
| **Roadmap** | GĐ3 — Kiến trúc: Modular Monolith, Microservices (lợi ích, chi phí, khi nào **không** nên dùng), Event-driven |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** monolith, modular monolith, microservices và "distributed monolith" bằng hai câu hỏi: đơn vị deploy là gì, ranh giới được giữ bằng gì.
2. **Giải thích bằng ví dụ chạy được** vì sao một lời gọi qua mạng có **ba** kết cục (thành công, thất bại, **không biết**), và vì sao thử lại mà không có idempotency key có thể trừ tiền khách hai lần.
3. **Tính** cái giá của việc tách service: độ trễ cộng dồn, độ sẵn sàng nhân dồn, số pipeline và công cụ vận hành phải có.
4. **Mô tả** event-driven ở mức cơ bản: event và command, pub/sub, at-least-once, consumer idempotent, vấn đề "ghi hai nơi" và cách Outbox giải quyết.
5. **Thiết kế** ranh giới module cho TicketHub ở M2, và **lập kế hoạch** tách Payment service ở M8 theo từng bước có thể quay lui, kèm Saga xử lý thất bại.
6. **Phản biện** một đề xuất "tách microservices ngay" bằng số liệu và tiêu chí cụ thể.

## Bản đồ bài học

```
 1. Bài toán: "tách microservices cho scale" ──► 2. Monolith ──► 3. Modular monolith
                                                                         │
 6. Event-driven ◄── 5. Đồng bộ và bất đồng bộ ◄── 4. Microservices và cái giá thật
       │
       ▼
 7. M8: tách Payment service ──► 8. Chia ranh giới ở đâu ──► 9. Luyện tập
                                                                   │
              13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng
```

---

## 1. Bài toán: "Tách microservices đi, cho nó scale"

### 1.1. Tình huống

Cuối M1, bạn đang viết PRD cho bản web của TicketHub. Một người bạn xem qua và khuyên:

> "Bán vé thì phải chịu tải lớn. Tách luôn thành 8 microservice: event, seat, hold, booking, payment, user, notification, report. Mỗi cái một database, deploy riêng, scale riêng. Netflix, Uber đều làm thế."

Nghe hợp lý. Thử đi theo lời khuyên này với **một luồng duy nhất**: khách xác nhận đặt vé.

```
Khách ──► booking-service ──► hold-service ──► seat-service
                 │                  (hold còn hạn?)   (đổi ghế sang BOOKED)
                 ├──► payment-service ──► cổng thanh toán
                 ├──► user-service (lấy email)
                 └──► notification-service (gửi vé)
```

Ở M0, cả luồng này là **vài lời gọi hàm trong cùng một tiến trình**, nằm gọn trong một use case `ConfirmBooking`. Sau khi tách, nó thành **5 lời gọi qua mạng**. Mỗi lời gọi có thể chậm, có thể lỗi, có thể "không biết kết quả". Và "đổi ghế sang BOOKED" với "tạo booking" giờ nằm ở **hai database khác nhau**, không còn transaction chung.

Bài này giải thích từng cái giá đó, rồi trả lời: TicketHub nên làm gì, và khi nào thì tách thật sự đáng.

### 1.2. Hai câu hỏi để phân loại mọi kiến trúc

1. **Đơn vị deploy là gì?** Cả hệ thống deploy một lần (một tiến trình), hay mỗi phần deploy riêng (nhiều tiến trình nói chuyện qua mạng)?
2. **Ranh giới giữa các phần được giữ bằng gì?** Không có gì (ai gọi ai cũng được), quy ước, trình biên dịch, hay mạng?

| | Deploy | Ranh giới | Gọi nhau bằng |
|---|---|---|---|
| Monolith "bùn" (big ball of mud) | Một | Không có | Lời gọi hàm, ai gọi ai cũng được |
| **Modular monolith** | Một | Module có API công khai; kiểm tra bằng trình biên dịch, test kiến trúc | Lời gọi hàm qua API của module; event trong tiến trình |
| **Microservices** | Nhiều, độc lập | Mạng: không thể gọi thẳng code của service khác | HTTP, gRPC, message |
| Distributed monolith (tệ nhất) | Nhiều, nhưng phải deploy **cùng lúc** | Mạng, nhưng vẫn dùng chung database và gọi nhau dày đặc | Mạng, mang mọi nhược điểm của cả hai |

---

## 2. Monolith

### 2.1. Định nghĩa

**Monolith** là một ứng dụng được build và deploy thành **một đơn vị**: một file JAR, một tiến trình, thường một database. TicketHub M0 là một monolith: `./mvnw package` ra một JAR, chạy bằng một lệnh `java`.

"Monolith" **không** có nghĩa là "code lộn xộn". Một monolith có thể rất sạch (như năm package có ranh giới ở [G3.07](07-kien-truc-phan-tang.md)).

### 2.2. Vì sao monolith mạnh: bốn thứ bạn có miễn phí

| Thứ có miễn phí | Vì sao | Mất khi tách service |
|---|---|---|
| **Lời gọi rẻ và luôn có kết quả** | Gọi hàm trong cùng tiến trình: cỡ nano giây, hoặc trả về, hoặc ném exception | Thành lời gọi mạng: cỡ mili giây, có thể "không biết kết quả" (mục 4.2) |
| **Transaction ACID** | Một database: `ConfirmBooking` đổi ghế và tạo booking trong **một** transaction (G3.09 mục 7.3) | Hai database: không còn transaction chung (mục 4.4) |
| **Debug và test đơn giản** | Một stack trace đi từ CLI tới domain; một lệnh chạy toàn bộ test | Một request đi qua 5 tiến trình, cần distributed tracing ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)) |
| **Refactor an toàn** | Đổi tên một method, IDE sửa mọi chỗ gọi, trình biên dịch kiểm tra | Đổi API giữa service phải giữ tương thích với bản cũ đang chạy |

### 2.3. Điểm yếu thật

- **Ranh giới mờ dần** nếu không giữ: sau hai năm, ai cũng gọi ai, đổi một chỗ hỏng mười chỗ ("big ball of mud"). Lưu ý: đây là lỗi của **thiếu module**, không phải lỗi của monolith. Mục 3 sửa nó mà vẫn giữ monolith.
- **Scale theo cả khối**: muốn thêm sức cho phần giữ ghế thì phải chạy thêm cả bản sao của phần báo cáo, phần quản lý tài khoản. Thường chấp nhận được: chạy 4 bản sao của một monolith stateless sau load balancer ([G9.01](../gd9-system-design/01-scale.md)) là cách scale phổ biến.
- **Một lỗi có thể kéo sập tất cả**: một đoạn code báo cáo ngốn hết bộ nhớ làm sập luôn phần bán vé.
- **Nhiều team giẫm chân nhau**: 50 người cùng sửa một codebase, một pipeline, một lịch deploy.

### 2.4. Kết luận cho TicketHub

Một người phát triển, một tiến trình CLI ở M0, sau đó là một ứng dụng web ở M3–M7. Monolith là **lựa chọn đúng**, không phải "tạm chấp nhận". Câu hỏi thật sự là: làm sao để monolith giữ được ranh giới khi lớn lên? Đó là modular monolith.

---

## 3. Modular monolith

### 3.1. Ví dụ đời thường: tòa nhà văn phòng có nhiều công ty

Một tòa nhà (một đơn vị deploy), nhiều công ty thuê (module). Mỗi công ty có **quầy lễ tân** (API công khai) và **phòng làm việc khóa cửa** (code nội bộ). Muốn làm việc với công ty khác, bạn đến quầy lễ tân của họ, không tự mở cửa vào phòng. Mỗi công ty giữ **tủ hồ sơ riêng** (dữ liệu riêng), không ai lục tủ của người khác.

Nếu một ngày công ty nào đó lớn quá, họ **dọn sang tòa nhà riêng** (tách thành service). Vì từ trước tới giờ mọi người chỉ làm việc qua quầy lễ tân của họ, việc dọn đi không làm ai bối rối: chỉ đổi địa chỉ quầy.

### 3.2. Định nghĩa và bốn luật

**Modular monolith** là một monolith (một đơn vị deploy) được chia thành **các module theo nghiệp vụ**, mỗi module có ranh giới rõ ràng:

1. **Mỗi module có một API công khai nhỏ**; mọi thứ khác là nội bộ, module khác không gọi được.
2. **Mỗi module sở hữu dữ liệu của mình**: bảng của module nào chỉ module đó đọc ghi. Module khác cần dữ liệu thì hỏi qua API hoặc nghe event.
3. **Không có phụ thuộc vòng** giữa các module.
4. **Module chia theo nghiệp vụ** (bounded context, [G3.09](09-ddd.md)), không theo tầng kỹ thuật. Bên trong mỗi module vẫn có thể có các tầng domain, application, adapter như [G3.07](07-kien-truc-phan-tang.md).

### 3.3. Giữ ranh giới bằng chính Java

Cách rẻ nhất: đặt mỗi module vào một package, chỉ class API là `public`, còn lại **package-private** (không ghi `public`).

```java
// io/tickethub/inventory/InventoryApi.java
package io.tickethub.inventory;

/** API công khai DUY NHẤT của module inventory. */
public final class InventoryApi {
  private final SeatLedger ledger = new SeatLedger();

  public String hold(String eventId, Set<String> seats) {
    return ledger.hold(eventId, seats);
  }
}

// io/tickethub/inventory/SeatLedger.java
package io.tickethub.inventory;

/** Chi tiết bên trong module: KHÔNG có "public", ngoài package không thấy. */
final class SeatLedger {
  String hold(String eventId, Set<String> seats) { ... }
}
```

Module `booking` cố thò tay vào bên trong:

```java
package io.tickethub.booking;

public final class ConfirmBooking {
  private final InventoryApi inventory = new InventoryApi();   // ✅ đi qua API công khai

  public String run() {
    var ledger = new io.tickethub.inventory.SeatLedger();      // ❌ thò tay vào bên trong
    return inventory.hold("e1", Set.of("A1"));
  }
}
```

Trình biên dịch chặn ngay (mình đã chạy thử):

```
mod\io\tickethub\booking\ConfirmBooking.java:10: error: SeatLedger is not public in
io.tickethub.inventory; cannot be accessed from outside package
```

Giới hạn của cách này: package-private chỉ có tác dụng **trong đúng một package**. Một module lớn thường có nhiều package con (`inventory.domain`, `inventory.adapter`...), và Java coi chúng là các package hoàn toàn riêng biệt, nên class trong package con phải `public` để các package con khác của cùng module dùng được, và khi đó module khác cũng dùng được. Các công cụ mạnh hơn:

| Công cụ | Cách giữ ranh giới | Ghi chú |
|---|---|---|
| Package-private | Trình biên dịch, trong một package | Rẻ nhất, hợp với module nhỏ |
| ArchUnit ([G3.07](07-kien-truc-phan-tang.md)) | Test: "chỉ được gọi `..inventory.api..`" | Hợp mọi kích thước |
| Spring Modulith (M3 trở đi) | Coi mỗi package con trực tiếp của package gốc là một module; test `ApplicationModules.of(App.class).verify()` kiểm tra không ai gọi vào phần nội bộ | Có cả cơ chế event giữa module |
| Maven module | Module này không khai báo phụ thuộc thì không biên dịch được | Mạnh, nhưng nặng |
| JPMS (`module-info.java`) | Chỉ `exports` package API | Mạnh, phức tạp với thư viện dùng reflection |

### 3.4. Dữ liệu riêng: luật khó giữ nhất

Ở M3, mọi module dùng chung **một** PostgreSQL. Rất dễ viết một câu SQL `JOIN` bảng `bookings` (của Booking) với bảng `seats` (của Event) "cho nhanh". Một khi đã có những `JOIN` như vậy, hai module dính vào nhau ở tầng dữ liệu: đổi bảng của module này làm hỏng câu SQL của module kia, và tách service sau này là không thể nếu không viết lại.

Cách giữ: mỗi module một **schema** riêng (PostgreSQL hỗ trợ nhiều schema trong một database), quy ước tên bảng có tiền tố module, và review mọi câu SQL chạm bảng của module khác. **Cái giá thật:** màn hình "lịch sử đặt vé kèm tên sự kiện" giờ phải gọi hai API hoặc dựng một bảng đọc riêng được cập nhật qua event, thay vì một câu `JOIN`. Đó là chi phí của ranh giới, và nên ghi trong ADR.

### 3.5. Modular monolith cho TicketHub ở M2

Roadmap ghi M2: "Thiết kế modular monolith: Event, Booking, Payment, User, Notification". Một phác thảo (tên method là dự kiến):

| Module | Sở hữu | API công khai (ví dụ) | Nghe event gì |
|---|---|---|---|
| `event` | Sự kiện, sơ đồ ghế, hold, hàng chờ (aggregate `Event` của M0) | `hold(...)`, `confirmHold(holdId)`, `releaseSeats(...)`, `seatMap(eventId)` | `PaymentFailed` (để nhả ghế) |
| `booking` | Booking, vé | `confirm(holdId)`, `cancel(bookingId)`, `bookingsOf(customer)` | `PaymentSucceeded` |
| `payment` | Giao dịch thanh toán | `requestPayment(bookingId, amount, key)` | `BookingConfirmationRequested` |
| `user` | Tài khoản, đăng nhập (M7) | `customer(customerId)` | |
| `notification` | Mẫu email, lịch sử gửi | (không có API đồng bộ) | `BookingConfirmed`, `BookingCancelled` |

Để ý cột cuối: `notification` **không cần** API đồng bộ. Không module nào cần chờ email gửi xong mới làm tiếp. Đây là ứng viên tự nhiên cho giao tiếp bất đồng bộ (mục 5, 6), và đó chính là việc của M6.

---

## 4. Microservices và cái giá thật

### 4.1. Định nghĩa

Theo bài viết của James Lewis và Martin Fowler (2014), **microservices** là cách xây một ứng dụng thành **nhiều service nhỏ**, mỗi service:
- chạy trong **tiến trình riêng**, giao tiếp qua mạng (HTTP, gRPC, message);
- xoay quanh **một năng lực nghiệp vụ** (business capability);
- **deploy độc lập**: deploy service này không cần deploy service khác;
- **sở hữu dữ liệu riêng** (database riêng hoặc ít nhất schema riêng không ai khác chạm vào).

### 4.2. Lợi ích, kèm điều kiện để có được

| Lợi ích | Có được khi nào |
|---|---|
| Deploy độc lập, nhanh | API giữa các service ổn định, tương thích ngược; có CI/CD riêng cho từng service |
| Scale riêng phần chịu tải | Phần chịu tải thật sự tách được ra và số đo cho thấy cần |
| Cô lập lỗi | Có timeout, circuit breaker, bulkhead ([G9.04](../gd9-system-design/04-rate-limiting-resilience.md)); không có thì một service chậm kéo chậm tất cả |
| Team tự chủ | Có **nhiều team**; mỗi team sở hữu trọn một service |
| Công nghệ riêng cho từng phần | Có lý do thật (ví dụ một phần cần thư viện chỉ có ở ngôn ngữ khác) |

Cột phải quan trọng hơn cột trái. Không có điều kiện thì không có lợi ích, nhưng **cái giá thì vẫn phải trả**.

### 4.3. Cái giá 1: mạng không đáng tin

Năm 1994, L. Peter Deutsch và các đồng nghiệp ở Sun liệt kê các "ngộ nhận về hệ phân tán" (fallacies of distributed computing). Hai ngộ nhận đầu tiên: **mạng đáng tin cậy**, và **độ trễ bằng 0**.

**Ba kết cục của một lời gọi qua mạng.** Gọi hàm trong cùng tiến trình chỉ có hai kết cục: trả về, hoặc ném exception. Gọi qua mạng có **ba**:

| Kết cục | Ví dụ | Bạn biết gì? |
|---|---|---|
| Thành công | HTTP 201 | Việc đã làm |
| Thất bại rõ ràng | HTTP 400, từ chối kết nối | Việc **chưa** làm (thường vậy) |
| **Không biết** | Timeout, mất kết nối giữa chừng | Việc **có thể** đã làm, **có thể** chưa |

Kết cục thứ ba là thứ khiến hệ phân tán khó. Hãy xem nó gây ra chuyện gì với tiền của khách.

**Chạy thử.** Chương trình dưới đây dựng một "Payment service" giả bằng `HttpServer` của JDK. Lần gọi đầu tiên service **chậm 2 giây nhưng vẫn trừ tiền**. Client đặt timeout 1 giây và thử lại tối đa 3 lần.

```java
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class RemoteCallDemo {

  /** "Payment service" giả: lần gọi đầu tiên chậm 2 giây, nhưng VẪN trừ tiền. */
  static final class FakePaymentService {
    final AtomicInteger charges = new AtomicInteger();
    final AtomicInteger calls = new AtomicInteger();
    final Map<String, String> byKey = new ConcurrentHashMap<>(); // khóa idempotency → kết quả
    final HttpServer server;

    FakePaymentService() throws Exception {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.setExecutor(Executors.newCachedThreadPool());
      server.createContext("/charges", exchange -> {
        String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
        int status;
        String body;
        if (key != null && byKey.putIfAbsent(key, "PROCESSING") != null) {
          String previous = byKey.get(key);
          status = previous.equals("PROCESSING") ? 409 : 200;   // đang xử lý, hoặc trả lại kết quả cũ
          body = previous;
        } else {
          if (calls.incrementAndGet() == 1) {
            sleep(2000);                                       // mạng/dịch vụ chậm
          }
          body = "charge-" + charges.incrementAndGet();        // TIỀN ĐÃ BỊ TRỪ
          status = 201;
          if (key != null) {
            byKey.put(key, body);
          }
        }
        exchange.sendResponseHeaders(status, body.length());
        try (var os = exchange.getResponseBody()) {
          os.write(body.getBytes());
        }
      });
    }

    String url() {
      return "http://127.0.0.1:" + server.getAddress().getPort() + "/charges";
    }
  }

  static void sleep(long ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Gọi trả tiền, timeout 1 giây, thử lại tối đa 3 lần. */
  static void payWithRetry(HttpClient client, String url, String idempotencyKey) throws Exception {
    for (int attempt = 1; attempt <= 3; attempt++) {
      var builder = HttpRequest.newBuilder(URI.create(url))
          .timeout(Duration.ofSeconds(1))
          .POST(HttpRequest.BodyPublishers.ofString("booking=b1&amount=500000"));
      if (idempotencyKey != null) {
        builder.header("Idempotency-Key", idempotencyKey);
      }
      try {
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        System.out.println("  lần " + attempt + ": HTTP " + response.statusCode() + " " + response.body());
        if (response.statusCode() != 409) {
          return;
        }
        sleep(1500); // đang xử lý: đợi rồi hỏi lại
      } catch (HttpTimeoutException e) {
        System.out.println("  lần " + attempt + ": TIMEOUT, không biết đã trừ tiền hay chưa → thử lại");
      }
    }
  }

  public static void main(String[] args) throws Exception {
    var client = HttpClient.newHttpClient();

    var naive = new FakePaymentService();
    naive.server.start();
    System.out.println("Không có idempotency key:");
    payWithRetry(client, naive.url(), null);
    sleep(2500); // chờ request đầu tiên (bị timeout phía client) chạy xong phía server
    System.out.println("  → số lần trừ tiền: " + naive.charges.get());
    naive.server.stop(0);

    var safe = new FakePaymentService();
    safe.server.start();
    System.out.println("Có idempotency key:");
    payWithRetry(client, safe.url(), "b1-pay-1");
    sleep(2500);
    System.out.println("  → số lần trừ tiền: " + safe.charges.get());
    safe.server.stop(0);
    System.exit(0);
  }
}
```

Kết quả (chạy 5 lần trên JDK 21, lần nào cũng như nhau):

```
Không có idempotency key:
  lần 1: TIMEOUT, không biết đã trừ tiền hay chưa → thử lại
  lần 2: HTTP 201 charge-1
  → số lần trừ tiền: 2
Có idempotency key:
  lần 1: TIMEOUT, không biết đã trừ tiền hay chưa → thử lại
  lần 2: HTTP 409 PROCESSING
  lần 3: HTTP 200 charge-1
  → số lần trừ tiền: 1
```

Đi từng bước kịch bản đầu:

| Thời điểm | Client | Payment service | Số lần trừ tiền |
|---|---|---|---|
| 0 s | Gửi lần 1 | Nhận, bắt đầu xử lý (chậm) | 0 |
| 1 s | Timeout. "Chắc lỗi rồi", gửi lần 2 | Lần 2 xử lý ngay, trả `charge-1` | 1 |
| 1 s | Nhận 201, tưởng mọi thứ ổn | Lần 1 vẫn đang chạy | 1 |
| 2 s | | Lần 1 xong, **trừ tiền lần nữa** (`charge-2`) | **2** |

Khách bị trừ tiền hai lần cho một vé. Client không làm gì "sai" theo nghĩa thông thường: timeout rồi thử lại là phản xạ hợp lý. Cái sai là **thử lại một thao tác không idempotent khi kết cục là "không biết"**.

Kịch bản thứ hai sửa bằng **idempotency key** ([G4.12](../gd4-backend/12-idempotency-retry.md)): client gắn một khóa duy nhất cho **ý định** "trả tiền booking b1", service nhớ khóa. Chú ý một chi tiết hay bị bỏ qua: service phải **đánh dấu khóa ngay khi bắt đầu xử lý** (`PROCESSING`), không đợi xử lý xong. Nếu đợi xong mới ghi khóa, lần 2 đến lúc lần 1 còn đang chạy sẽ không thấy khóa, và lại trừ tiền hai lần.

Trong monolith, "trừ tiền" vẫn là gọi ra cổng thanh toán bên ngoài, nên bài toán idempotency này vẫn có. Nhưng mỗi service bạn tách ra **thêm một chỗ** có kết cục "không biết" vào giữa các phần của chính hệ thống mình.

**Độ trễ cộng dồn.** Bảng số liệu nổi tiếng "Latency numbers every programmer should know" (Jeff Dean phổ biến) cho thấy một vòng đi về trong cùng trung tâm dữ liệu tốn cỡ **0,5 ms**, trong khi một lời gọi hàm chỉ tốn cỡ nano giây. Luồng xác nhận ở mục 1.1 có 5 lời gọi nối tiếp: thêm ít nhất vài mili giây mỗi request chỉ cho mạng, chưa kể chuyển đổi JSON, xác thực, và khi một service chậm thì cả chuỗi chậm theo.

**Độ sẵn sàng nhân dồn.** Giả sử mỗi service sẵn sàng 99,9% thời gian (mỗi tháng 30 ngày ngừng khoảng 43,2 phút). Một request cần **cả 5** service cùng sống:

```
0,999 × 0,999 × 0,999 × 0,999 × 0,999 = 0,999⁵ ≈ 0,99501
→ không sẵn sàng 0,499% thời gian ≈ 215,6 phút ≈ 3,6 giờ mỗi tháng
```

Năm service "tốt", ghép nối tiếp, thành một hệ thống tệ hơn gần **5 lần** so với từng cái. Muốn tránh, phải thiết kế để luồng chính **không cần mọi service cùng sống** (gửi email bất đồng bộ, cache, giảm chức năng khi một phần lỗi), và đó là thêm việc.

### 4.4. Cái giá 2: không còn transaction chung

Ở M3 (monolith, một PostgreSQL), `ConfirmBooking` gói "đổi ghế sang BOOKED" và "tạo booking" trong **một transaction**: hoặc cả hai, hoặc không gì cả ([G3.09](09-ddd.md), mục 7.3). Tách `booking` và `event` thành hai service với hai database: không còn transaction chung.

**Two-phase commit (2PC)** là giao thức để nhiều database cùng commit: một điều phối viên hỏi mọi bên "sẵn sàng chưa?", tất cả trả lời "rồi" thì mới ra lệnh commit. Nó tồn tại, nhưng hiếm khi dùng giữa các microservice: mọi bên phải giữ khóa trong lúc chờ, điều phối viên sập giữa chừng thì các bên bị treo, và nhiều công nghệ (message broker, API bên ngoài như cổng thanh toán) không tham gia 2PC được.

Cách phổ biến thay thế là **Saga**: chia thao tác lớn thành chuỗi **transaction cục bộ**, mỗi bước có **hành động bù** (compensating action) để "hoàn tác về mặt nghiệp vụ" nếu bước sau thất bại.

| Bước | Transaction cục bộ | Nếu bước sau thất bại thì bù bằng |
|---|---|---|
| 1 | Event: hold → chờ thanh toán | Nhả ghế |
| 2 | Payment: trừ tiền | Hoàn tiền (refund) |
| 3 | Booking: tạo booking `CONFIRMED`, Event: ghế → `BOOKED` | (bước cuối) |

Cái giá của Saga, nói thật:
- **Có những khoảng thời gian dữ liệu chưa nhất quán** mà người dùng nhìn thấy được: tiền đã trừ nhưng vé chưa hiện. Giao diện phải có trạng thái "đang xử lý".
- **Hành động bù không phải "undo"**: hoàn tiền là một giao dịch mới, có phí, có thể mất vài ngày mới về tài khoản khách, và bản thân nó cũng có thể thất bại.
- **Code nhiều hơn hẳn**: mỗi bước cần xử lý thành công, thất bại, timeout, trùng lặp.

Mục 7 đi chi tiết Saga cho M8.

### 4.5. Cái giá 3: vận hành

Một monolith cần: một pipeline CI/CD, một artifact, một cấu hình deploy, một bộ log. Năm service cần **năm** của mỗi thứ, cộng thêm những thứ trước đây không cần:

| Cần thêm | Vì sao |
|---|---|
| Service discovery, cấu hình địa chỉ | Service phải tìm được nhau khi địa chỉ thay đổi |
| Distributed tracing ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)) | Một request đi qua nhiều tiến trình; không có trace thì không biết chậm ở đâu |
| Quản lý phiên bản API, contract test ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)) | Deploy độc lập nghĩa là bản mới của A phải chạy được với bản cũ của B |
| Timeout, retry, circuit breaker ở mọi lời gọi | Mục 4.3 |
| Môi trường dev chạy được 5 service | Muốn thử một tính năng phải dựng cả cụm (Docker Compose, [G6.01](../gd6-devops/01-docker.md)) |
| Message broker (nếu dùng event) | Một hệ thống nữa phải vận hành, giám sát, sao lưu |

Với một người làm TicketHub, mỗi giờ dành cho những thứ này là một giờ không dành cho tính năng.

### 4.6. Distributed monolith: tệ nhất của cả hai

Dấu hiệu bạn đã tạo ra một distributed monolith:
- Muốn ra một tính năng nhỏ phải sửa và **deploy cùng lúc** 3–4 service.
- Các service **dùng chung một database** và đọc bảng của nhau.
- Chuỗi gọi đồng bộ dài A → B → C → D cho mỗi request.

Bạn trả mọi chi phí của microservices (mạng, vận hành) mà không có lợi ích nào (deploy độc lập, cô lập lỗi). Nguyên nhân thường gặp: tách **trước khi** hiểu ranh giới nghiệp vụ, hoặc chia theo tầng kỹ thuật.

### 4.7. Vậy khi nào microservices đáng giá?

| Tín hiệu | Ví dụ |
|---|---|
| **Nhiều team** giẫm chân nhau trên một codebase | Nhiều team, mỗi team muốn deploy theo nhịp riêng |
| Một phần có **nhu cầu scale hoặc độ tin cậy rất khác** phần còn lại, **có số đo** | Load test cho thấy phần giữ ghế cần gấp nhiều lần tài nguyên |
| Một phần có **ràng buộc riêng** (bảo mật, tuân thủ, công nghệ) | Phần thanh toán cần cô lập để giới hạn phạm vi phải kiểm toán |
| Đã có **nền tảng vận hành** vững | CI/CD, giám sát, tracing, container orchestration đã chạy tốt |

**Định luật Conway** (Melvin Conway, 1968): tổ chức thiết kế hệ thống sẽ tạo ra những thiết kế sao chép cấu trúc giao tiếp của chính tổ chức đó. Hệ quả thực tế: số service hợp lý thường gần với số team, không phải số danh từ trong nghiệp vụ. Một người thì một deployable là tự nhiên.

Lời khuyên phổ biến của Martin Fowler ("MonolithFirst", 2015): **bắt đầu bằng monolith có module tốt**, tách khi có lý do cụ thể. Chiều ngược lại cũng xảy ra: năm 2023, đội Prime Video của Amazon kể lại việc chuyển một công cụ giám sát chất lượng video từ nhiều thành phần phân tán (serverless) về **một tiến trình**, và giảm chi phí hạ tầng của công cụ đó khoảng 90%. Bài học không phải "microservices xấu", mà là **chọn theo bài toán, có số đo**.

> ✅ **Tự kiểm tra 4.** Bạn tách `notification` thành service riêng, và `ConfirmBooking` gọi nó **đồng bộ** để gửi email trước khi trả kết quả cho khách. Notification sẵn sàng 99%. Điều gì xảy ra với độ sẵn sàng của chức năng đặt vé? Sửa thế nào?
> <details><summary>Đáp án</summary>Đặt vé giờ chỉ thành công khi notification cũng sống, nên độ sẵn sàng của đặt vé không vượt quá 99%, tức có thể hỏng tới khoảng 7,2 giờ mỗi tháng (1% của 720 giờ) chỉ vì email. Sửa: gửi email <b>bất đồng bộ</b>: đặt vé xong thì phát event <code>BookingConfirmed</code>; notification nghe và gửi khi nó sống lại. Đặt vé không còn phụ thuộc vào notification. Đây chính là việc của M6.</details>

---

## 5. Giao tiếp đồng bộ và bất đồng bộ

### 5.1. Hai kiểu

| | Đồng bộ (REST, gRPC) | Bất đồng bộ (message, event qua broker) |
|---|---|---|
| Ví dụ đời thường | **Gọi điện thoại**: phải chờ người kia nghe máy và trả lời | **Gửi tin nhắn**: gửi xong làm việc khác, người kia đọc khi rảnh |
| Phụ thuộc thời gian | Bên nhận **phải sống** đúng lúc gọi | Bên nhận có thể đang tắt; tin nhắn chờ trong broker |
| Kết quả | Có ngay | Đến sau; bên gửi có thể không bao giờ biết kết quả |
| Nhất quán | Dễ đạt nhất quán ngay | **Nhất quán sau** (eventual consistency) |
| Dùng khi | Cần câu trả lời để làm tiếp | Việc phụ, có thể trễ, nhiều bên cùng quan tâm |

### 5.2. Áp dụng cho luồng xác nhận của TicketHub

| Việc | Đồng bộ hay bất đồng bộ | Vì sao |
|---|---|---|
| Kiểm tra hold còn hạn, đổi ghế sang `BOOKED` | **Đồng bộ** (và ở trong monolith) | Khách đang chờ; sai là bán trùng |
| Tạo booking | **Đồng bộ** | Khách cần mã booking ngay |
| Gửi email vé | **Bất đồng bộ** (M6) | Trễ 30 giây không sao; email lỗi không được làm hỏng việc đặt vé |
| Cập nhật báo cáo doanh thu | **Bất đồng bộ** | Không ai chờ nó |
| Thanh toán (M8) | **Bất đồng bộ** từ góc nhìn hệ thống | Khách được chuyển sang trang cổng thanh toán; kết quả về sau qua webhook (M7) |

---

## 6. Event-driven: những điều cơ bản

### 6.1. Event, command, message

- **Command**: yêu cầu **làm** một việc, gửi tới **một** bên cụ thể, có thể bị từ chối. Tên ở thể mệnh lệnh: `SendTicketEmail`, `RequestPayment`.
- **Event**: thông báo một việc **đã xảy ra**, bên phát không biết (và không cần biết) ai nghe. Tên ở thì quá khứ: `BookingConfirmed`, `PaymentSucceeded`. (Domain event ở [G3.09](09-ddd.md) là event bên trong một bounded context; event đi qua broker sang context khác thường gọi là integration event.)
- **Message**: cái phong bì chở command hoặc event qua broker.

**Message broker** (RabbitMQ, Kafka, [G4.11](../gd4-backend/11-message-queue.md)) nhận message từ bên phát (publisher, producer) và chuyển cho bên nhận (subscriber, consumer). Mô hình **pub/sub**: một event, nhiều bên nghe.

```
Booking ──"BookingConfirmed"──► [broker] ──► Notification (gửi email vé)
                                         ├─► Report (cập nhật doanh thu)
                                         └─► (M9) Loyalty (cộng điểm)
```

Thêm một bên nghe mới (Loyalty) **không phải sửa** Booking. Đó là lợi ích lớn nhất: giảm coupling. Cái giá: đọc code Booking không còn thấy "sau khi đặt vé thì chuyện gì xảy ra"; luồng bị rải ra nhiều nơi.

### 6.2. Event mang gì?

Martin Fowler ("What do you mean by Event-Driven?", 2017) phân biệt vài kiểu, hai kiểu hay gặp nhất:

| Kiểu | Event chứa | Ưu | Nhược |
|---|---|---|---|
| **Event notification** | Chỉ ID và loại: `BookingConfirmed{bookingId=b1}` | Nhỏ, ít lộ dữ liệu | Bên nghe phải gọi ngược lại để lấy chi tiết, tạo phụ thuộc đồng bộ |
| **Event-carried state transfer** | Đủ dữ liệu: khách, ghế, tổng tiền, thời điểm | Bên nghe tự đủ, không gọi ngược | Event to hơn; định dạng event thành một hợp đồng phải giữ tương thích |

### 6.3. Bảo đảm giao nhận và consumer idempotent

Một message có thể được giao:
- **at-most-once** (tối đa một lần): có thể mất, không bao giờ trùng;
- **at-least-once** (ít nhất một lần): không mất, nhưng **có thể trùng**;
- "exactly-once": khó đạt trọn vẹn giữa các hệ thống; thực tế thường làm bằng at-least-once **cộng** consumer idempotent.

Đa số hệ thống chọn **at-least-once**, vì mất một email vé tệ hơn nhận hai lần. Hệ quả bắt buộc: **consumer phải idempotent**: nhận cùng một event hai lần thì kết quả như nhận một lần. Cách thường dùng: mỗi event có một `eventId` duy nhất; consumer nhớ các `eventId` đã xử lý.

Message cũng có thể đến **sai thứ tự** (`BookingCancelled` đến trước `BookingConfirmed`). Consumer cần kiểm tra trạng thái hiện tại thay vì tin vào thứ tự đến.

### 6.4. Vấn đề "ghi hai nơi" và Transactional Outbox

Booking lưu booking vào database **và** phát `BookingConfirmed` lên broker. Hai hệ thống, hai thao tác, không có transaction chung. Nếu tiến trình sập **giữa** hai thao tác:

| Thứ tự | Sập giữa chừng thì |
|---|---|
| Lưu DB, rồi phát event | Booking có, event mất: khách không bao giờ nhận email vé |
| Phát event, rồi lưu DB | Event có, booking không: khách nhận email cho một vé không tồn tại |

Không thứ tự nào an toàn. Đây gọi là vấn đề **dual write** (ghi hai nơi).

**Transactional Outbox** sửa bằng cách biến "ghi hai nơi" thành "ghi một nơi":
1. Trong **cùng transaction** lưu booking, ghi thêm một dòng vào bảng `outbox` của chính database đó: "cần phát `BookingConfirmed` cho b1".
2. Một tiến trình riêng (**relay**) đọc các dòng chưa gửi trong `outbox`, phát lên broker, rồi đánh dấu đã gửi.
3. Relay sập sau khi phát mà trước khi đánh dấu? Khởi động lại, nó phát **lần nữa**. Event không bao giờ mất, nhưng có thể trùng, nên consumer phải idempotent (mục 6.3).

Chạy thử bản mô phỏng (database, broker, relay đều là đối tượng trong bộ nhớ, để thấy logic):

```java
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class OutboxDemo {

  record Message(String eventId, String type, String bookingId) {}

  /** Database của module Booking. Mọi thay đổi trong commit() là một transaction: cùng thành công. */
  static final class BookingDb {
    final List<String> bookings = new ArrayList<>();
    final List<Message> outbox = new ArrayList<>();
    final Set<String> sentIds = new HashSet<>();

    void commit(String bookingId, Message eventOrNull) {
      bookings.add(bookingId);
      if (eventOrNull != null) {
        outbox.add(eventOrNull); // cùng transaction với dòng booking
      }
    }
  }

  /** Message broker (RabbitMQ, Kafka...) rút gọn: chuyển thẳng cho consumer. */
  static final class Broker {
    final NotificationConsumer consumer;
    int published;

    Broker(NotificationConsumer consumer) {
      this.consumer = consumer;
    }

    void publish(Message m) {
      published++;
      consumer.on(m);
    }
  }

  /** Module Notification: consumer idempotent, nhớ eventId đã xử lý. */
  static final class NotificationConsumer {
    final Set<String> processed = new HashSet<>();
    int emailsSent;

    void on(Message m) {
      if (!processed.add(m.eventId())) {
        System.out.println("    [notification] bỏ qua bản trùng " + m.eventId());
        return;
      }
      emailsSent++;
      System.out.println("    [notification] gửi email vé cho " + m.bookingId());
    }
  }

  /** Relay: đọc outbox, phát lên broker, rồi đánh dấu đã gửi. */
  static void relayOnce(BookingDb db, Broker broker, boolean crashBeforeMarking) {
    for (Message m : db.outbox) {
      if (db.sentIds.contains(m.eventId())) {
        continue;
      }
      broker.publish(m);
      if (crashBeforeMarking) {
        System.out.println("    [relay] SẬP sau khi publish, trước khi đánh dấu đã gửi");
        return;
      }
      db.sentIds.add(m.eventId());
    }
  }

  public static void main(String[] args) {
    System.out.println("A. Ghi hai nơi (dual write), sập giữa chừng:");
    var consumerA = new NotificationConsumer();
    var brokerA = new Broker(consumerA);
    var dbA = new BookingDb();
    dbA.commit("b1", null); // 1) lưu booking: thành công
    // 2) brokerA.publish(...) → tiến trình sập trước dòng này
    System.out.println("    booking đã lưu: " + dbA.bookings + ", message đã phát: " + brokerA.published
        + ", email đã gửi: " + consumerA.emailsSent);

    System.out.println("B. Outbox + consumer idempotent:");
    var consumerB = new NotificationConsumer();
    var brokerB = new Broker(consumerB);
    var dbB = new BookingDb();
    dbB.commit("b1", new Message("evt-1", "BookingConfirmed", "b1")); // booking + outbox, một transaction
    relayOnce(dbB, brokerB, true);  // relay sập giữa chừng
    relayOnce(dbB, brokerB, false); // khởi động lại, chạy tiếp
    System.out.println("    message đã phát: " + brokerB.published + ", email đã gửi: " + consumerB.emailsSent);
  }
}
```

Kết quả (đã chạy):

```
A. Ghi hai nơi (dual write), sập giữa chừng:
    booking đã lưu: [b1], message đã phát: 0, email đã gửi: 0
B. Outbox + consumer idempotent:
    [notification] gửi email vé cho b1
    [relay] SẬP sau khi publish, trước khi đánh dấu đã gửi
    [notification] bỏ qua bản trùng evt-1
    message đã phát: 2, email đã gửi: 1
```

Kịch bản A: booking có, email không bao giờ đến, và không ai biết. Kịch bản B: message được phát **hai lần** (at-least-once), nhưng khách nhận **đúng một** email nhờ consumer idempotent. Outbox và consumer idempotent luôn đi thành cặp.

Lưu ý: ở **monolith một database**, nếu cả Booking lẫn Notification ghi chung một database thì có thể bỏ qua broker và dùng chính bảng outbox làm hàng đợi. Outbox chỉ thật sự bắt buộc khi có hai hệ thống lưu trữ (database + broker).

### 6.5. Saga: dàn nhạc hay vũ đoàn?

Có hai cách điều khiển một Saga:

| | **Choreography** (vũ đoàn) | **Orchestration** (dàn nhạc) |
|---|---|---|
| Cách làm | Mỗi service nghe event và tự biết bước tiếp theo | Một bộ điều phối ra lệnh từng bước, nhận kết quả, quyết định bù |
| Ví dụ đời thường | Vũ công nghe nhạc, tự biết lúc nào tới lượt mình | Nhạc trưởng chỉ huy từng bè |
| Ưu | Không có điểm trung tâm, coupling thấp | Luồng nằm ở một chỗ, dễ đọc, dễ thêm bước bù |
| Nhược | Luồng rải rác, khó trả lời "đơn này đang ở bước nào?" | Bộ điều phối là thêm một thành phần phải viết và vận hành |

Với 2–3 bước (như M8), choreography thường đủ. Luồng dài, nhiều nhánh bù thì orchestration dễ kiểm soát hơn. Chi tiết ở [G9.05](../gd9-system-design/05-pattern-phan-tan.md).

---

## 7. M8: tách Payment service

Roadmap M8: "Tách Payment service, Saga + Outbox, cache, load test flash sale". Phần này giải thích **vì sao chọn Payment**, **tách theo từng bước nào**, và **xử lý thất bại ra sao**. Chi tiết cài đặt để dành cho M8.

### 7.1. Vì sao Payment, mà không phải phần giữ ghế?

Phần chịu tải nặng nhất lúc flash sale là **giữ ghế**, nên trực giác bảo "tách nó ra để scale". Nhưng:

| | Tách phần giữ ghế (Event) | Tách **Payment** |
|---|---|---|
| Vị trí trên luồng | Nằm **giữa** luồng nóng nhất: mọi request giữ ghế phải qua thêm một bước mạng | Vốn đã **bất đồng bộ**: khách chuyển sang trang cổng thanh toán, kết quả về sau qua webhook (M7) |
| Ràng buộc nhất quán | Rất chặt: không bán trùng, all-or-nothing, nằm trọn trong aggregate `Event` | Lỏng hơn: chấp nhận "đang xử lý" vài giây |
| Lý do tách | Scale (nhưng scale monolith stateless theo chiều ngang cũng được) | Cô lập phần nhạy cảm (tiền, thông tin thanh toán, khóa bí mật của cổng thanh toán); nhịp thay đổi riêng theo nhà cung cấp; lỗi của cổng thanh toán không kéo sập phần bán vé |
| Rủi ro khi tách | Cao | Trung bình |

Và một điều quan trọng: vấn đề tải của phần giữ ghế (mục 6.3 của [G3.09](09-ddd.md): một khóa mỗi `Event`) **không được giải quyết bằng cách tách service**. Tách ra thì nó vẫn là một khóa, chỉ là ở tiến trình khác. Cách giải thật nằm ở thiết kế giữ ghế (hàng đợi ảo, thao tác nguyên tử trên Redis...), là việc của design doc M8 ([G3.10](10-adr-design-doc.md)).

### 7.2. Tách theo từng bước: kiểu "cây si bóp nghẹt" (strangler fig)

Sam Newman (*Monolith to Microservices*) mô tả cách tách dần một phần ra khỏi monolith, gọi là **strangler fig** theo hình ảnh cây si mọc bám quanh cây chủ rồi thay thế nó. Mỗi bước nhỏ, chạy được, và **quay lui được**:

```
Bước 1  Trong monolith: module payment có API riêng, bảng riêng (schema payment),
        mọi chỗ khác chỉ gọi PaymentApi.                               ← làm từ M2–M3
Bước 2  Module booking và payment nói chuyện qua event trong tiến trình
        (PaymentRequested / PaymentSucceeded / PaymentFailed) + bảng outbox.
Bước 3  Dựng Payment service riêng (code của module payment, chuyển sang),
        database riêng. Monolith gửi event qua broker thay vì trong tiến trình.
Bước 4  Bật dần bằng feature flag: 1% → 10% → 100% giao dịch đi sang service mới.
        Có vấn đề thì tắt flag, quay về module cũ.
Bước 5  Xóa module payment cũ trong monolith.
```

Bước 1 và 2 là **giá trị nhất** và **rẻ nhất**: chúng làm cho bước 3 gần như chỉ là "đổi adapter" ([G3.07](07-kien-truc-phan-tang.md)). Nếu bỏ qua chúng mà tách thẳng, bạn sẽ phải gỡ những `JOIN` chéo và lời gọi lung tung giữa lúc đang chuyển hạ tầng.

### 7.3. Luồng Saga cho xác nhận đặt vé ở M8

Giả định của bài: ở M8, booking có thêm trạng thái "chờ thanh toán" (`PENDING_PAYMENT`); mô hình M0 hiện chỉ có `CONFIRMED` và `CANCELLED`.

```mermaid
sequenceDiagram
    actor K as Khách
    participant M as Monolith (Event + Booking)
    participant O as Outbox và broker
    participant P as Payment service
    participant G as Cổng thanh toán
    K->>M: confirm(holdId)
    M->>M: hold còn hạn, tạo Booking PENDING_PAYMENT
    M->>O: ghi PaymentRequested trong cùng transaction
    O->>P: PaymentRequested(bookingId, amount, key)
    P->>G: charge kèm Idempotency-Key
    alt Thanh toán thành công
        G-->>P: OK
        P->>O: PaymentSucceeded
        O->>M: PaymentSucceeded
        M->>M: ghế HELD sang BOOKED, Booking CONFIRMED
    else Thanh toán thất bại
        G-->>P: từ chối
        P->>O: PaymentFailed
        O->>M: PaymentFailed
        M->>M: bù - nhả ghế, Booking CANCELLED
    end
```

### 7.4. Bảng thất bại: phần mà design doc M8 phải trả lời

| Tình huống | Nếu không xử lý | Cách xử lý |
|---|---|---|
| Gọi cổng thanh toán bị timeout | Không biết đã trừ tiền chưa; thử lại thì trừ hai lần (mục 4.3) | Idempotency key theo ý định thanh toán; hỏi lại trạng thái trước khi thử lại |
| `PaymentSucceeded` đến **hai lần** (at-least-once) | Xác nhận hai lần, có thể tạo hai booking | Consumer idempotent theo `eventId` hoặc theo `bookingId` + trạng thái |
| Thanh toán thành công **sau khi** hold đã hết hạn và ghế đã bán cho người khác | Khách mất tiền, không có ghế | Hành động bù: hoàn tiền tự động và thông báo; hoặc "khóa" hold không cho hết hạn khi đang chờ thanh toán (cần giới hạn thời gian) |
| Monolith sập sau khi lưu booking, trước khi phát `PaymentRequested` | Booking treo ở `PENDING_PAYMENT` mãi | Outbox (mục 6.4) |
| Payment service chết hẳn 10 phút | Mọi xác nhận bị kẹt | Message chờ trong broker; giao diện hiện "đang xử lý"; giám sát độ dài hàng đợi ([G7.03](../gd7-giam-sat/03-health-alerting.md)) |

Đếm lại: luồng xác nhận ở M0 là **một use case vài chục dòng**. Ở M8 nó thành một Saga với ít nhất năm tình huống thất bại phải thiết kế, mỗi cái cần test. Đó là cái giá cụ thể của "tách một service".

---

## 8. Chia ranh giới ở đâu?

### 8.1. Theo năng lực nghiệp vụ, không theo tầng kỹ thuật

- ✅ `event`, `booking`, `payment`, `notification`: mỗi cái là một bounded context ([G3.09](09-ddd.md)), có ngôn ngữ và dữ liệu riêng.
- ❌ `database-service`, `validation-service`, `controller-service`: mọi tính năng đều phải đi qua cả ba, nên mọi thay đổi đụng cả ba.

### 8.2. Dấu hiệu chia sai

| Dấu hiệu | Nghĩa là |
|---|---|
| Một tính năng nhỏ phải sửa 3–4 module/service cùng lúc | Ranh giới cắt ngang một khái niệm nghiệp vụ |
| Hai module gọi qua lại liên tục ("chatty") | Chúng thực ra là một context |
| Một module chỉ toàn chuyển tiếp lời gọi | Module thừa |
| Phụ thuộc vòng: A gọi B, B gọi A | Thiếu một khái niệm chung, hoặc nên dùng event cho một chiều |

### 8.3. Ranh giới aggregate gợi ý ranh giới module

Aggregate là ranh giới nhất quán **mạnh nhất**: mọi thứ trong một aggregate phải đổi cùng nhau. **Không bao giờ** cắt một aggregate ra hai module hay hai service. Ví dụ: tách "ghế" và "hold" thành hai service (như lời khuyên ở mục 1) là cắt ngang aggregate `Event`, phá luật "mọi ghế `HELD` thuộc đúng một hold". Đây là lý do bảng ở mục 3.5 giữ ghế, hold, hàng chờ trong cùng module `event`.

---

## 9. Luyện tập

### Bài 1: phản biện đề xuất ở mục 1

Viết một đoạn phản hồi (8–12 dòng) cho người bạn đề xuất tách 8 microservice. Phải có: ít nhất một con số (độ sẵn sàng hoặc độ trễ), ít nhất một chỗ cắt ngang aggregate, đề xuất thay thế, và **điều kiện cụ thể** để xem xét tách sau này.

<details>
<summary>Đáp án mẫu</summary>

"Cảm ơn bạn. Mình chưa tách lúc này, vì ba lý do. (1) Tách `seat` và `hold` thành hai service là cắt ngang aggregate `Event`: luật 'mọi ghế HELD thuộc đúng một hold' và 'giữ nhiều ghế tất cả hoặc không' sẽ phải giữ qua mạng, không còn transaction chung. (2) Luồng xác nhận đặt vé sẽ cần 5 service cùng sống; nếu mỗi cái sẵn sàng 99,9% thì cả luồng chỉ còn khoảng 99,5%, tức hỏng thêm khoảng 3,6 giờ mỗi tháng. (3) Dự án có một người; 8 pipeline, tracing, broker là thời gian không dành cho tính năng. Mình sẽ làm modular monolith với 5 module (event, booking, payment, user, notification), mỗi module có API và schema riêng, gửi email bất đồng bộ ở M6. Mình sẽ cân nhắc tách khi: load test cho thấy một phần cần tài nguyên khác hẳn phần còn lại và scale ngang cả monolith không đủ; hoặc có từ 2–3 team; hoặc có yêu cầu cô lập (thanh toán, M8). Mình sẽ ghi lại trong một ADR."

</details>

### Bài 2: đồng bộ hay bất đồng bộ?

Với từng việc, chọn đồng bộ hay bất đồng bộ và giải thích: (a) xem sơ đồ ghế; (b) khách vào hàng chờ, gửi xác nhận "bạn ở vị trí số 7"; (c) khi ghế được trả lại, giữ ghế cho người đầu hàng chờ; (d) xuất báo cáo doanh thu cuối ngày cho ban tổ chức; (e) hủy booking.

<details>
<summary>Đáp án</summary>

- (a) **Đồng bộ**: khách cần thấy ngay. (Có thể cache, nhưng vẫn là đọc đồng bộ.)
- (b) Vào hàng chờ: **đồng bộ** (khách cần biết đã vào chưa). Gửi thông báo vị trí: **bất đồng bộ**.
- (c) **Đồng bộ và trong cùng aggregate** `Event` (bất biến I6 ở [G3.09](09-ddd.md)). Không dùng event ở đây.
- (d) **Bất đồng bộ**, chạy nền theo lịch.
- (e) Đổi trạng thái booking và trả ghế: **đồng bộ** (khách cần biết đã hủy). Hoàn tiền (M8) và email xác nhận hủy: **bất đồng bộ**.

</details>

### Bài 3: chạy và sửa `RemoteCallDemo`

1. Chạy `RemoteCallDemo.java` ở mục 4.3 và đối chiếu kết quả.
2. Sửa service để **chỉ ghi khóa sau khi xử lý xong** (bỏ bước ghi `PROCESSING` lúc đầu, chỉ `put` khi đã có `body`). Dự đoán số lần trừ tiền trong kịch bản "có idempotency key", rồi chạy để kiểm tra.

<details>
<summary>Đáp án</summary>

Với thay đổi ở bước 2, lần 2 đến lúc lần 1 còn đang "ngủ" 2 giây, nên khóa chưa có trong `byKey`, service xử lý lần 2 như request mới: **2 lần trừ tiền**, dù có idempotency key. Bài học: idempotency key chỉ chống trùng khi service **giữ chỗ cho khóa ngay từ đầu** (ở đây bằng `putIfAbsent(key, "PROCESSING")`, một thao tác nguyên tử của `ConcurrentHashMap`). Ở database thật, việc này thường làm bằng ràng buộc `UNIQUE` trên cột khóa: request thứ hai `INSERT` thất bại ngay.

Một cách sửa hợp lệ (giữ nguyên phần còn lại):

```java
String previous = key == null ? null : byKey.putIfAbsent(key, "PROCESSING");
if (previous != null) {
  status = previous.equals("PROCESSING") ? 409 : 200;
  body = previous;
} else {
  // ... xử lý, trừ tiền ...
  if (key != null) {
    byKey.put(key, body);
  }
}
```

Viết như trên còn tránh được một lỗi nhỏ trong bản ở mục 4.3: bản đó gọi `byKey.get(key)` sau `putIfAbsent`, tức là đọc hai lần; giữa hai lần đọc, giá trị có thể đổi từ `PROCESSING` sang kết quả. Ở đây không gây sai (chỉ trả về kết quả mới hơn), nhưng thói quen dùng luôn giá trị `putIfAbsent` trả về là an toàn hơn.

</details>

### Bài 4: tính độ sẵn sàng

Luồng xác nhận ở M8 (mục 7.3) dùng monolith (99,9%), broker (99,95%), Payment service (99,9%), cổng thanh toán (99,5%). (a) Nếu luồng cần **cả bốn** cùng sống đồng bộ, độ sẵn sàng là bao nhiêu, tương đương bao nhiêu giờ hỏng mỗi tháng 30 ngày? (b) Thiết kế bất đồng bộ ở mục 7.3 thay đổi câu trả lời thế nào?

<details>
<summary>Đáp án</summary>

(a) 0,999 × 0,9995 × 0,999 × 0,995 ≈ 0,99252, tức khoảng 0,748% thời gian, ≈ 0,00748 × 720 giờ ≈ **5,4 giờ mỗi tháng**. Cổng thanh toán (99,5%) chiếm phần lớn.
(b) Với Saga bất đồng bộ, bước "khách bấm xác nhận" chỉ cần **monolith** sống (và ghi được outbox): khách nhận "đang xử lý thanh toán". Broker, Payment service, cổng thanh toán lỗi tạm thời thì message chờ, xử lý sau. Độ sẵn sàng của việc **nhận** yêu cầu gần bằng của monolith (99,9%); cái giá là thời gian **hoàn tất** có thể dài hơn, và cần giới hạn (hold không thể chờ mãi).

</details>

### Bài 5: vẽ ranh giới module

Ban tổ chức muốn thêm **check-in bằng mã QR** tại cửa (glossary: "Vé... Có mã vé duy nhất, sau này in thành QR để check-in"). Nhân viên quét mã, hệ thống báo hợp lệ hay không, và không cho một vé vào hai lần. (a) Đặt tính năng này vào module nào ở bảng mục 3.5, hay tạo module mới? (b) Lúc quét, cần dữ liệu gì từ module khác, lấy bằng cách nào? (c) Nếu mạng ở cổng sân vận động chập chờn thì sao?

<details>
<summary>Đáp án gợi ý</summary>

(a) Hai lựa chọn hợp lý: đặt trong `booking` (vé là entity của aggregate `Booking`, luật "không vào hai lần" là trạng thái của vé); hoặc module mới `checkin` nếu nó có ngôn ngữ và người dùng riêng (nhân viên cửa, thiết bị quét, ca trực). Bắt đầu trong `booking` là đơn giản hơn; tách khi nó lớn lên.
(b) Cần biết vé có hợp lệ không (booking chưa hủy) và đã check-in chưa. Nếu ở trong `booking` thì là dữ liệu nội bộ. Nếu là module `checkin` riêng: nghe `BookingConfirmed`, `BookingCancelled` để dựng sẵn bảng vé hợp lệ của riêng nó (event-carried state transfer), nhờ vậy lúc quét không phải gọi đồng bộ sang `booking`.
(c) Đây là lúc bất đồng bộ phát huy: thiết bị quét tải trước danh sách vé hợp lệ, kiểm tra tại chỗ, ghi lại lượt quét, đồng bộ lên khi có mạng. Cái giá: hai cổng khác nhau có thể cùng chấp nhận một vé trong lúc mất mạng; cần quyết định nghiệp vụ (chấp nhận rủi ro, hay mỗi khu chỉ có một cổng). Đây là đánh đổi nhất quán và sẵn sàng ([G9.03](../gd9-system-design/03-cap-consistency.md)).

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. Lộ trình kiến trúc theo mốc

| Mốc | Kiến trúc | Việc cụ thể |
|---|---|---|
| M0 | Monolith, phân tầng ([G3.07](07-kien-truc-phan-tang.md)) | Năm package, ArchUnit |
| M2 | **Thiết kế modular monolith** | Bảng module như mục 3.5; C4 container; ADR "chọn modular monolith thay vì microservices" (roadmap mục 4.5 có mẫu) |
| M3 | Modular monolith + PostgreSQL + Redis | Mỗi module một schema; kiểm tra ranh giới bằng ArchUnit hoặc Spring Modulith |
| M6 | Thêm message queue | Gửi email bất đồng bộ; consumer idempotent; cân nhắc outbox |
| M8 | **Tách Payment service** | Strangler fig (mục 7.2), Saga (7.3), Outbox (6.4), bảng thất bại (7.4); ADR tách Payment; design doc flash sale |

### 10.2. Ghi chú cho ADR ở M2

Khi viết ADR "chọn modular monolith" ([G3.10](10-adr-design-doc.md)):
- **Bối cảnh** nên có sự thật: số người, NFR từ M1 (ví dụ 1.000 request/giây khi mở bán), chưa có nền tảng vận hành (M5 mới có Docker, CI/CD deploy).
- **Các lựa chọn**: monolith không module; modular monolith; microservices ngay. Ghi cả cái giá thật của microservices (mục 4.3–4.5), không chỉ "phức tạp".
- **Điều kiện xem lại**: đo được, ví dụ "khi load test cho thấy scale ngang monolith không đạt NFR", "khi có từ 2 team", "khi tích hợp thanh toán thật cần cô lập (M8)".

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chọn microservices vì "công ty lớn dùng" | Họ có nhiều team và nền tảng vận hành; bạn trả cái giá mà không có lợi ích | Chọn theo tín hiệu ở mục 4.7, có số đo |
| Monolith không có ranh giới module | Thành "big ball of mud", không tách được về sau | Modular monolith ngay từ M2 |
| Các service dùng chung database | Distributed monolith: đổi bảng là hỏng service khác | Mỗi service sở hữu dữ liệu |
| `JOIN` chéo bảng của module khác "cho nhanh" | Dính nhau ở tầng dữ liệu, không tách được | API hoặc bảng đọc riêng cập nhật qua event |
| Chuỗi gọi đồng bộ dài A → B → C → D | Độ sẵn sàng nhân dồn, độ trễ cộng dồn | Bất đồng bộ cho việc không cần chờ |
| Thử lại khi timeout mà không có idempotency key | Trừ tiền hai lần (mục 4.3) | Idempotency key, giữ chỗ cho khóa ngay từ đầu |
| Lưu DB rồi phát event "trực tiếp" | Sập giữa chừng thì mất event (dual write) | Transactional Outbox |
| Consumer giả định mỗi message chỉ đến một lần, đúng thứ tự | At-least-once gây trùng; message có thể đảo thứ tự | Consumer idempotent; kiểm tra trạng thái hiện tại |
| Cắt một aggregate ra hai service | Bất biến cụm phải giữ qua mạng | Ranh giới service bao trọn aggregate |
| Chia theo tầng kỹ thuật | Mọi tính năng đụng mọi service | Chia theo năng lực nghiệp vụ |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Monolith và microservices: bạn chọn cái nào cho một dự án mới?</summary>

Mặc định là modular monolith: một đơn vị deploy, module chia theo nghiệp vụ, mỗi module có API và dữ liệu riêng. Lý do: giữ được lời gọi rẻ, transaction ACID, debug và refactor dễ, trong khi ranh giới module chuẩn bị sẵn cho việc tách sau này. Tách một phần thành service khi có tín hiệu cụ thể: nhiều team giẫm chân nhau, một phần có nhu cầu scale hoặc ràng buộc bảo mật khác hẳn (có số đo), và đã có nền tảng vận hành. Nên nêu một ví dụ: "trong dự án của tôi, tôi định tách Payment trước vì nó vốn bất đồng bộ và cần cô lập, chứ không tách phần giữ ghế dù nó chịu tải nặng nhất".

</details>

<details>
<summary><b>Q2.</b> Làm sao đảm bảo nhất quán dữ liệu giữa các microservice?</summary>

Không có transaction chung, nên dùng Saga: chuỗi transaction cục bộ, mỗi bước có hành động bù. Để không mất event giữa database và broker, dùng Transactional Outbox. Broker thường giao at-least-once nên consumer phải idempotent. Hệ thống chấp nhận nhất quán sau, giao diện phải thể hiện trạng thái trung gian. 2PC tồn tại nhưng ít dùng vì khóa lâu, điều phối viên là điểm lỗi, và nhiều hệ thống không hỗ trợ.

</details>

<details>
<summary><b>Q3.</b> Distributed monolith là gì? Làm sao nhận ra?</summary>

Là hệ thống tách thành nhiều service nhưng vẫn dính nhau: phải deploy cùng lúc, dùng chung database, gọi đồng bộ dày đặc. Nó mang chi phí mạng và vận hành của microservices mà không có deploy độc lập hay cô lập lỗi. Nhận ra khi một tính năng nhỏ phải sửa và deploy nhiều service cùng lúc, hoặc một service sập kéo theo tất cả.

</details>

<details>
<summary><b>Q4.</b> Gọi một service khác bị timeout. Bạn xử lý thế nào?</summary>

Timeout là kết cục "không biết": việc có thể đã làm. Chỉ thử lại nếu thao tác idempotent hoặc có idempotency key (bên nhận giữ chỗ cho khóa ngay khi bắt đầu xử lý). Thử lại có giới hạn, có backoff và jitter để không dồn tải lên bên đang yếu; khi bên kia lỗi liên tục thì circuit breaker ngắt để thất bại nhanh. Với thao tác quan trọng như thanh toán, hỏi lại trạng thái trước khi thử lại, và có quy trình đối soát.

</details>

<details>
<summary><b>Q5.</b> Event-driven có ưu nhược điểm gì?</summary>

Ưu: bên phát không biết bên nghe nên coupling thấp; thêm bên nghe không phải sửa bên phát; bên nghe tạm sập thì message chờ, không làm hỏng luồng chính. Nhược: luồng khó theo dõi vì rải nhiều nơi; nhất quán sau; message có thể trùng hoặc sai thứ tự nên consumer phải idempotent; thêm một hệ thống (broker) phải vận hành; định dạng event thành hợp đồng phải giữ tương thích.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Hai câu hỏi phân loại: đơn vị deploy là gì, ranh giới giữ bằng gì.
- Monolith cho miễn phí: lời gọi rẻ, transaction ACID, debug và refactor dễ. Điểm yếu "bùn" là do thiếu module, không phải do monolith.
- Modular monolith: một deploy, module theo nghiệp vụ, API công khai nhỏ, dữ liệu riêng, không phụ thuộc vòng. Lựa chọn mặc định cho TicketHub từ M2.
- Microservices trả giá bằng: mạng (ba kết cục, độ trễ cộng dồn, độ sẵn sàng nhân dồn), mất transaction chung (Saga, hành động bù), vận hành (pipeline, tracing, contract, broker).
- Thử lại khi timeout cần idempotency key, và bên nhận phải giữ chỗ cho khóa ngay từ đầu.
- Event-driven: event (quá khứ) khác command (mệnh lệnh); at-least-once nên consumer phải idempotent; dual write → Outbox.
- M8 tách Payment trước (vốn bất đồng bộ, cần cô lập), theo strangler fig, có bảng thất bại; không cắt aggregate `Event`.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ba kết cục của lời gọi qua mạng? | Thành công, thất bại, không biết (timeout) |
| 5 service 99,9% nối tiếp cho độ sẵn sàng bao nhiêu? | ≈ 99,5%, hỏng thêm ≈ 3,6 giờ/tháng |
| Distributed monolith là gì? | Nhiều service nhưng phải deploy cùng lúc, dùng chung DB |
| Saga thay transaction bằng gì? | Chuỗi transaction cục bộ + hành động bù |
| Vì sao cần Outbox? | Tránh mất event khi sập giữa lúc ghi DB và phát lên broker |
| At-least-once đòi hỏi gì ở consumer? | Idempotent (nhớ eventId đã xử lý) |
| Choreography khác orchestration? | Mỗi bên tự phản ứng theo event vs một bộ điều phối ra lệnh |
| Định luật Conway nói gì? | Thiết kế hệ thống sao chép cấu trúc giao tiếp của tổ chức |
| Vì sao M8 tách Payment mà không tách phần giữ ghế? | Payment vốn bất đồng bộ và cần cô lập; giữ ghế nằm giữa luồng nóng, tách ra không giải quyết vấn đề khóa |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao khi chia một hệ thống ra nhiều phần chạy ở nhiều máy, khách có thể bị trừ tiền hai lần cho một vé?"** Nếu bạn kể được câu chuyện "gọi điện bị rớt mạng, không biết bên kia đã nghe hay chưa, gọi lại", và nói được cách "ghi số thứ tự đơn" để chống trùng, là bạn đã hiểu.

### 13.4. Luyện thêm

- Vẽ C4 container cho TicketHub M3 (modular monolith) và M8 (có Payment service, broker) ([G3.06](06-uml-c4-erd.md)), đánh dấu mũi tên nào đồng bộ, mũi tên nào bất đồng bộ.
- Đọc bài "What do you mean by Event-Driven?" của Martin Fowler và xếp từng event của TicketHub vào một trong các kiểu ông mô tả.

## Đọc thêm

- James Lewis, Martin Fowler, "Microservices" (2014), martinfowler.com: định nghĩa gốc.
- Martin Fowler, "MonolithFirst" (2015) và "Microservice Premium" (2015), martinfowler.com.
- Martin Fowler, "What do you mean by Event-Driven?" (2017), martinfowler.com.
- Sam Newman, *Building Microservices*, 2nd edition (2021): chương đầu về khi nào nên và không nên dùng.
- Sam Newman, *Monolith to Microservices* (2019): các pattern tách dần, gồm strangler fig.
- Chris Richardson, *Microservices Patterns* (2018) và microservices.io: Saga, Transactional Outbox.
- Tài liệu Spring Modulith (spring.io/projects/spring-modulith): modular monolith trong Spring Boot.
- Danh sách "Fallacies of distributed computing" (L. Peter Deutsch và cộng sự).
