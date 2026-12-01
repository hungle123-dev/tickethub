# G5.04 — E2E test, contract test, load test

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M4, M8 · Roadmap: GĐ5 "E2E, contract test, performance/load test (k6, JMeter)"

## Vì sao cần?

Unit và integration test chứng minh các phần chạy đúng. Còn ba câu hỏi chưa được trả lời:
1. **Cả hệ thống** có chạy đúng từ góc nhìn người dùng không? → **E2E test**
2. Backend đổi API có làm **client** (frontend, service khác) hỏng không? → **Contract test**
3. Hệ thống có chịu được **10.000 người cùng lúc** lúc mở bán không? → **Load test**

## 1. E2E test

Chạy **toàn bộ** hệ thống (app + DB + Redis + queue), tương tác như người dùng thật: gọi API, hoặc điều khiển trình duyệt.

```
Kịch bản: Mua vé thành công
1. Tạo sự kiện 2×3 ghế
2. Khách giữ A1, A2               → 201
3. Xác nhận booking từ hold       → 201, booking CONFIRMED
4. Xem sơ đồ ghế                  → A1, A2 là BOOKED
5. (worker) Email xác nhận được gửi (kiểm tra qua MailHog/hộp thư giả)
```

Công cụ:
- API: REST Assured (Java), hoặc `@SpringBootTest(RANDOM_PORT)` + Testcontainers ([G5.03](03-integration-test.md)).
- Trình duyệt: **Playwright**, Cypress, Selenium.

Nguyên tắc:
- **Ít**, chỉ cho **luồng quan trọng nhất** (mua vé, hủy vé, đăng nhập). Xem kim tự tháp ở [G5.01](01-unit-test.md).
- Chạy trên môi trường giống production (staging) sau mỗi lần deploy: gọi là **smoke test**.
- Chống flaky: chờ theo điều kiện, dữ liệu riêng cho mỗi lần chạy, không phụ thuộc thứ tự.

## 2. Contract test

Vấn đề: team backend đổi `startsAt` thành `startTime`. Unit test backend vẫn xanh. Frontend hỏng trên production.

**Contract** = thỏa thuận giữa **consumer** (bên gọi) và **provider** (bên cung cấp) về request/response.

### Consumer-driven contract (Pact)
1. Consumer viết test mô tả **những gì nó thật sự dùng** → sinh file **contract**.
2. Contract được chia sẻ (Pact Broker).
3. CI của provider **chạy lại contract** với API thật → đổi API làm hỏng consumer nào thì CI đỏ **trước khi deploy**.

```
Frontend: "Tôi gọi GET /events/42 và cần các trường id, name, startsAt"
Backend CI: chạy thử → thiếu startsAt → ❌ không được deploy
```

### Dựa trên OpenAPI
Kiểm tra response thật **khớp đặc tả** OpenAPI ([G4.02](../gd4-backend/02-openapi-grpc-graphql.md)); so sánh hai phiên bản đặc tả trong CI để phát hiện thay đổi phá vỡ (oasdiff, openapi-diff).

Contract test thay được phần lớn E2E giữa các service: nhanh hơn, và chỉ ra đúng chỗ vỡ.

## 3. Load test và performance test

| Loại | Câu hỏi |
|---|---|
| **Load test** | Ở tải **dự kiến** (10.000 người dùng), độ trễ và tỉ lệ lỗi có đạt NFR không? |
| **Stress test** | Tăng tải tới khi **gãy**: gãy ở đâu, gãy thế nào (từ từ hay sập hẳn)? |
| **Spike test** | Tải **tăng đột ngột** (mở bán lúc 10:00:00) |
| **Soak test** | Tải vừa trong **nhiều giờ**: có rò rỉ bộ nhớ, rò connection không? |

### k6
```javascript
import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    flash_sale: {
      executor: 'ramping-arrival-rate',
      startRate: 100, timeUnit: '1s',
      stages: [ { target: 5000, duration: '30s' }, { target: 5000, duration: '2m' } ],
      preAllocatedVUs: 2000,
    },
  },
  thresholds: {
    http_req_duration: ['p(99)<300'],     // NFR: p99 < 300ms
    http_req_failed: ['rate<0.01'],       // < 1% lỗi (409 được khai báo là hợp lệ bên dưới)
  },
};

export default function () {
  const seat = `${String.fromCharCode(65 + Math.floor(Math.random() * 20))}${1 + Math.floor(Math.random() * 30)}`;
  const res = http.post(`${__ENV.BASE}/events/42/holds`, JSON.stringify({ seats: [seat] }),
    { headers: { 'Content-Type': 'application/json' }, responseCallback: http.expectedStatuses(201, 409) });
  check(res, { 'giữ được hoặc bị từ chối đúng': r => r.status === 201 || r.status === 409 });
}
```

### Đọc kết quả
- Dùng **percentile** (p50, p95, p99), **không** dùng trung bình. Trung bình che mất 1% người dùng phải chờ 10 giây.
- **Throughput** (request/giây) và **tỉ lệ lỗi**.
- Xem đồng thời **metrics hệ thống** (CPU, connection pool, khóa DB) để tìm nút cổ chai ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)).
- **Tính đúng** dưới tải: sau test, kiểm tra **không có ghế nào bị bán hai lần**. Hệ thống nhanh mà sai thì vô dụng.

### Nguyên tắc
- Môi trường test **giống production** (cấu hình, dữ liệu đủ lớn). Không load test production khi chưa thống nhất với đội vận hành.
- Mỗi lần chỉ thay đổi **một biến**; ghi lại kết quả làm mốc (baseline) để so sánh.
- **Coordinated omission**: dùng kiểu "arrival rate" (tốc độ đến cố định) thay vì chờ response rồi mới gửi tiếp, để đo đúng độ trễ khi hệ thống chậm.

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M4 | E2E API cho 3 luồng: mua vé, hết hạn hold, hủy vé; kiểm tra OpenAPI trong CI |
| M5 | Smoke test sau mỗi lần deploy staging |
| M8 | k6 mô phỏng flash sale 10.000 người dùng; tìm nút cổ chai; so sánh trước/sau khi dùng Redis; kiểm tra không bán trùng |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Hàng trăm E2E chậm, flaky | Đẩy xuống unit/integration/contract |
| Báo cáo độ trễ trung bình | Dùng p95, p99 |
| Load test từ laptop yếu | Máy tạo tải đủ mạnh; theo dõi cả chính máy tạo tải |
| Chỉ đo tốc độ, quên kiểm tra tính đúng | Kiểm tra bất biến sau test |
| Đổi API không ai biết | Contract test / so sánh OpenAPI trong CI |

## Tóm tắt

- E2E: ít, chỉ cho luồng quan trọng; smoke test sau mỗi lần deploy.
- Contract test: bắt thay đổi API làm hỏng client trước khi deploy.
- Load/stress/spike/soak: đo p99, throughput, tỉ lệ lỗi; tìm nút cổ chai; kiểm tra tính đúng dưới tải.

## Bài tập

1. Viết kịch bản E2E (dạng từng bước) cho "hold hết hạn thì ghế trở lại trống".
2. Thêm trường mới vào response có làm hỏng contract test không? Xóa trường thì sao?
3. Kết quả load test: trung bình 80ms, p99 4.200ms. Bạn kết luận gì và điều tra tiếp thế nào?

<details>
<summary>Xem đáp án</summary>

1. Tạo sự kiện → giữ A1 với TTL ngắn (môi trường test cấu hình được TTL, hoặc điều khiển đồng hồ qua endpoint chỉ có ở môi trường test) → chờ job hết hạn chạy → `GET /events/{id}/seats` thấy A1 AVAILABLE → xác nhận hold cũ thì nhận 409.
2. Thêm trường: không hỏng (consumer chỉ kiểm tra trường nó dùng). Xóa trường mà consumer đang dùng: **có**, CI của provider đỏ.
3. Phần lớn request nhanh nhưng 1% rất chậm, không đạt NFR p99 < 300ms. Điều tra: tranh chấp khóa trên ghế "hot", connection pool cạn (request phải xếp hàng chờ), GC pause, truy vấn thiếu index ở một số trường hợp. Xem metrics và tracing của các request chậm.

</details>

## Đọc thêm

- grafana.com/docs/k6; playwright.dev
- docs.pact.io
- Gil Tene: "How NOT to Measure Latency" (về percentile và coordinated omission)
