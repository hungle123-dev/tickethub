# G5.04 — E2E test, contract test, load test

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M4, M8) |
| **Thời lượng** | Đọc 90–110 phút · Luyện tập 2–3 giờ · Áp dụng: rải rác ở M4, M5, M8 |
| **Cần biết trước** | [G5.01 Unit test](01-unit-test.md) (kim tự tháp test) · [G5.03 Integration test](03-integration-test.md) · [G0.16 Mạng](../gd0-nen-tang/16-mang-may-tinh.md) (HTTP, status code) · [G4.12 Idempotency](../gd4-backend/12-idempotency-retry.md) |
| **Dùng cho** | M4 (E2E API cho 3 luồng chính) · M5 (smoke test sau deploy) · M8 (contract test khi tách Payment service, load test flash sale) |
| **Roadmap** | GĐ5 — E2E (Playwright/Cypress), contract testing (Pact), load/stress test (k6, JMeter) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** E2E test, contract test và load test: mỗi loại trả lời câu hỏi gì, tốn bao nhiêu, bắt được lỗi gì mà unit/integration test không bắt được.
2. **Viết kịch bản E2E** cho một luồng TicketHub kèm bảng trạng thái sau từng bước, và **chỉ ra** 5 nguồn gây flaky cùng cách chặn từng nguồn.
3. **Mô tả từng bước** luồng consumer-driven contract với Pact: consumer test sinh file pact, provider kiểm chứng, broker trả lời "có deploy được không".
4. **Viết** một kịch bản k6 mô phỏng flash sale có ngưỡng (threshold) đo được, và **giải thích** vì sao phải dùng mô hình "mở" (arrival rate).
5. **Đọc** p50/p95/p99 đúng cách, **tính** được percentile bằng tay, và **phát hiện** khi nào trung bình đang nói dối.
6. **Thiết kế** chiến lược E2E/contract/load cho TicketHub ở M4–M8 và bảo vệ được lựa chọn trước các phương án khác.

## Bản đồ bài học

```
 1. Bài toán: 3 câu hỏi unit test không trả lời được
        │
        ├──► Phần A: E2E ──────► 2. E2E là gì ─► 3. Flaky ─► 4. Playwright (web UI tương lai)
        │
        ├──► Phần B: Contract ─► 5. Vì sao cần ─► 6. Pact từng bước ─► 7. Matcher, OpenAPI
        │
        └──► Phần C: Load ─────► 8. Các loại test tải ─► 9. Percentile ─► 10. Mô hình mở/đóng
                                       │
                                       ▼
                     11. k6 bên trong ─► 12. Kịch bản flash sale ─► 13. Đọc kết quả
                                       │
            14. Luyện tập ─► 15. Áp dụng TicketHub ─► 16. Sai lầm ─► 17. Phỏng vấn ─► 18. Ôn tập
```

---

## 1. Bài toán: ba câu hỏi mà unit test không trả lời được

Đến M4, TicketHub có REST API, PostgreSQL, Redis, và hàng trăm unit test cùng integration test xanh. Hãy tưởng tượng ba chuyện sau xảy ra trong cùng một tuần.

**Chuyện 1: "mọi mảnh đều đúng, nhưng cả hệ thống thì sai".** Use case giữ ghế đúng. Job hết hạn hold đúng. Endpoint xác nhận đúng. Nhưng job hết hạn đọc cấu hình TTL theo **giây**, còn API ghi TTL theo **phút**. Mỗi test riêng lẻ đều xanh, vì mỗi test tự dựng dữ liệu theo đúng đơn vị nó nghĩ. Chỉ khi chạy cả chuỗi "giữ ghế → chờ → xem sơ đồ" mới thấy ghế được nhả sau 10 giây thay vì 10 phút.

**Chuyện 2: "backend xanh, frontend sập".** Team backend đổi tên trường `startsAt` thành `startTime` trong `GET /events/{id}` cho "nhất quán". Mọi test backend được sửa theo và đều xanh. Trang web chọn ghế (do người khác viết) vẫn đọc `startsAt`, nhận `undefined`, và hiện "Invalid Date" trên production.

**Chuyện 3: "10 người thì chạy, 10.000 người thì không".** 20:00 tối 01/03/2027, Rock Night mở bán. Trong 10 giây đầu có hơn 1.000 lượt giữ ghế mỗi giây. Connection pool của PostgreSQL có 10 kết nối. Request xếp hàng chờ kết nối, độ trễ tăng từ 30 ms lên 8 giây, client hết thời gian chờ và **thử lại**, làm hàng đợi càng dài. Không test chức năng nào phát hiện được chuyện này, vì test chức năng chỉ gửi vài request.

Ba chuyện ứng với ba câu hỏi, và ba loại test:

| Câu hỏi | Loại test | Phần trong bài |
|---|---|---|
| Ghép **toàn bộ** lại, nhìn từ phía người dùng, luồng quan trọng có chạy đúng không? | **E2E test** | A |
| Bên gọi (consumer) và bên cung cấp (provider) có còn **hiểu nhau** sau mỗi thay đổi không? | **Contract test** | B |
| Ở **tải thật** (nhiều người cùng lúc), hệ thống có đủ nhanh, đủ ổn, và vẫn **đúng** không? | **Load test** | C |

### 1.1. Thử cách ngây thơ: "cứ viết thật nhiều E2E là đủ"

Nghe hợp lý: E2E chạy cả hệ thống, vậy nó bắt được cả ba chuyện. Nhưng:

- **Chậm.** Một unit test domain chạy dưới 1 ms. Một E2E qua API (khởi động app, PostgreSQL, Redis, dữ liệu mẫu) mất từ vài trăm mili giây đến vài giây; E2E qua trình duyệt thường 5–30 giây. 300 E2E trình duyệt × 10 giây = 50 phút mỗi lần chạy CI.
- **Mong manh (flaky).** Giả sử mỗi E2E chỉ "đỏ oan" 1% số lần chạy. Bộ 50 E2E xanh trọn vẹn với xác suất 0,99⁵⁰ ≈ **60,5%**. Tức cứ 5 lần chạy CI thì 2 lần đỏ mà code không có lỗi gì. Sau vài tuần, cả team quen tay bấm "chạy lại", và một lần đỏ thật cũng bị bấm chạy lại.
- **Chỉ chỗ hỏng rất mơ hồ.** E2E báo "không thấy chữ *Đặt vé thành công*". Lỗi nằm ở frontend, API, database, hay job nền? Phải đi dò.
- **Không bắt được chuyện 3.** E2E gửi một request mỗi bước. Muốn biết hệ thống chịu được 1.000 request/giây thì phải **gửi** 1.000 request/giây.
- **Chuyện 2 chỉ bắt được nếu hai bên được deploy cùng lúc** vào chung một môi trường. Khi frontend và backend phát hành độc lập, E2E chạy sau khi đã deploy, tức là quá muộn.

Kết luận: mỗi câu hỏi cần **công cụ riêng, đúng liều lượng**. Phần còn lại của bài đi qua từng công cụ.

### 1.2. Ví dụ đời thường: xưởng lắp ráp xe hơi

| Ở xưởng xe | Trong phần mềm |
|---|---|
| Kiểm tra từng con ốc, từng bugi | Unit test |
| Chạy thử động cơ trên bàn thử | Integration test |
| Bản vẽ kỹ thuật chung giữa hãng xe và nhà cung cấp lốp: lốp phải vừa vành 17 inch, chịu 600 kg | **Contract test** |
| Một tài xế lái thử chiếc xe hoàn chỉnh một vòng | **E2E test** |
| Chạy xe 24 giờ liền trên đường thử, chở đầy tải, ở 40 °C | **Load / soak test** |

Hãng xe không lái thử mỗi chiếc 10.000 km để kiểm tra từng con ốc. Họ kiểm ốc ở bàn kiểm ốc, và lái thử vài vòng để chắc mọi thứ ghép đúng. Phần mềm cũng vậy.

---

# Phần A — E2E test

## 2. E2E test là gì, và nên có bao nhiêu

**E2E test** (end-to-end, đầu-cuối) chạy hệ thống **đã ghép hoàn chỉnh**, gần giống production nhất có thể (app thật, database thật, cache thật, queue thật), và tương tác với nó **từ bên ngoài**, như người dùng hoặc client thật làm. Test không gọi thẳng class bên trong, không mock thành phần nào của chính hệ thống.

Có hai kiểu:

| Kiểu | Đi vào từ đâu | Công cụ | Khi nào dùng |
|---|---|---|---|
| **E2E qua API** | Gửi HTTP request tới API công khai | REST Assured, Java `HttpClient`, Postman/Newman | Từ M3–M4, khi TicketHub có REST API mà chưa có giao diện web |
| **E2E qua trình duyệt** | Điều khiển trình duyệt thật: bấm nút, gõ chữ | **Playwright**, Cypress, Selenium | Khi có web UI (frontend React/Next.js theo [SWE Roadmap](../../SWE-Roadmap.md), mục 4.2) |

### 2.1. Một kịch bản E2E, từng bước, có trạng thái

Luồng quan trọng nhất của TicketHub: **mua vé thành công**. Viết kịch bản trước khi viết code test giúp bạn thấy test cần kiểm tra **gì ở mỗi bước**, không chỉ ở bước cuối.

Giả định API của M3 (tên endpoint sẽ chốt trong OpenAPI ở M3):

| Bước | Hành động | Mong đợi | Trạng thái hệ thống sau bước |
|---|---|---|---|
| 0 | Tạo sự kiện "Rock Night E2E-7f3a" 2 hàng × 3 ghế | `201`, có `eventId` | 6 ghế `AVAILABLE` |
| 1 | `POST /events/{id}/holds` cho khách `u1`, ghế A1, A2 | `201`, có `holdId`, `expiresAt` ≈ now + 10 phút | A1, A2 `HELD`; 4 ghế còn lại `AVAILABLE`; 1 hold `ACTIVE` |
| 2 | Khách `u2` giữ A2, A3 | `409 SEAT_NOT_AVAILABLE` | **Không đổi gì** (all-or-nothing: A3 không bị giữ) |
| 3 | `POST /holds/{holdId}/confirm` với `Idempotency-Key: k1` | `201`, booking `CONFIRMED`, tổng tiền đúng | A1, A2 `BOOKED`; hold `CONFIRMED`; 1 booking |
| 4 | Gửi lại **đúng** request bước 3 (cùng key `k1`) | `201`, **cùng** `bookingId` | Vẫn đúng 1 booking (idempotent) |
| 5 | `GET /events/{id}/seats` | A1, A2 là `BOOKED`; A3 là `AVAILABLE` | Không đổi |
| 6 | (M6) Kiểm tra hộp thư giả (MailHog hoặc tương tự) | Có đúng 1 email xác nhận gửi `u1` | Không đổi |

Để ý ba điều:

- **Bước 2 và 4 là bước "phá".** Một E2E chỉ đi đường vui (happy path) bỏ sót hai bất biến quan trọng nhất: all-or-nothing và idempotent.
- **Mỗi bước kiểm tra cả kết quả trả về lẫn trạng thái.** Bước 2 trả `409` là chưa đủ; còn phải chắc A3 không bị giữ dở.
- **Tên sự kiện có hậu tố ngẫu nhiên** (`E2E-7f3a`). Lý do nằm ở mục 3.

### 2.2. Nên có bao nhiêu E2E?

Nguyên tắc: **E2E chỉ dành cho những luồng mà nếu hỏng thì doanh nghiệp mất tiền hoặc mất uy tín ngay lập tức.** Ở TicketHub đó là:

1. Mua vé thành công (giữ → xác nhận → thấy ghế đã bán).
2. Hold hết hạn thì ghế trở lại trống, và xác nhận hold cũ bị từ chối.
3. Hủy vé thì ghế trở lại trống (từ khi có hàng chờ: người đầu hàng chờ được giữ ghế).

Ba đến mười E2E là con số hợp lý cho TicketHub ở M4. Mọi trường hợp biên khác (mã ghế sai, TTL âm, giữ 9 ghế...) thuộc về unit test, nơi chúng chạy trong vài mili giây.

> 💬 **Nói thật:** ở M0 (CLI chạy trong bộ nhớ), "E2E" chính là chạy `TicketHubApp` với tham số dòng lệnh rồi đọc output, như `TicketHubAppTest` đang làm với `--help`. Nó rẻ vì không có mạng hay database. Bài này dạy E2E cho hệ thống có nhiều tiến trình (M3 trở đi), nơi E2E mới thật sự đắt và khó.

### 2.3. Smoke test: E2E rút gọn sau mỗi lần deploy

**Smoke test** là vài E2E rất nhanh chạy **ngay sau khi deploy** lên một môi trường (staging, production), chỉ để trả lời "bản vừa deploy có sống không?". Tên gọi đến từ ngành điện tử: cắm điện mạch mới, nếu bốc khói thì khỏi test tiếp.

Smoke test cho TicketHub (M5): gọi health check, lấy danh sách sự kiện, giữ rồi nhả một ghế của **sự kiện thử nghiệm riêng**. Nếu đỏ thì rollback ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)).

---

## 3. Vì sao E2E hay flaky, và cách chặn từng nguồn

**Flaky test** là test lúc xanh lúc đỏ dù code **không đổi**. Với E2E, flaky là kẻ thù số một: như mục 1.1 đã tính, vài phần trăm flaky đủ làm cả team mất niềm tin vào bộ test.

Có năm nguồn chính. Với mỗi nguồn: triệu chứng, nguyên nhân, cách chặn.

**Nguồn 1: thời gian (timing).**
- Triệu chứng: "trên máy em xanh, trên CI đỏ".
- Nguyên nhân: test giả định một việc bất đồng bộ đã xong. Ví dụ `sleep(2000)` rồi mới kiểm tra email; CI chậm hơn máy bạn nên 2 giây chưa đủ.
- Cách chặn: **chờ theo điều kiện**, không chờ theo giờ: "kiểm tra lại mỗi 100 ms cho tới khi đúng, tối đa 10 giây". Playwright làm sẵn việc này (mục 4.2); với API, thư viện Awaitility cho Java làm đúng việc đó.

**Nguồn 2: dữ liệu dùng chung.**
- Triệu chứng: test A đỏ khi chạy chung với test B, xanh khi chạy một mình.
- Nguyên nhân: cả hai dùng sự kiện "Rock Night" có sẵn. B giữ ghế A1 trước, A nhận `409`.
- Cách chặn: **mỗi test tự tạo dữ liệu riêng** có mã ngẫu nhiên (bước 0 của mục 2.1), không phụ thuộc dữ liệu có sẵn.

**Nguồn 3: thứ tự chạy.**
- Triệu chứng: đổi thứ tự hoặc chạy song song thì đỏ.
- Nguyên nhân: test 2 dựa vào thứ test 1 để lại.
- Cách chặn: mỗi test **độc lập**, tự chuẩn bị và tự dọn (hoặc không cần dọn vì dữ liệu riêng).

**Nguồn 4: thời gian thực của hệ thống.**
- Triệu chứng: test hold hết hạn phải chờ thật 10 phút, hoặc đỏ lúc nửa đêm vì "ngày mai" đổi.
- Cách chặn: cho môi trường test **điều khiển được đồng hồ của server**. Đây chính là lý do từ M0 ta đã inject `Clock` ([G0.09](../gd0-nen-tang/09-heap.md), SEAT-03). Mục 15.3 bàn các phương án.

**Nguồn 5: phụ thuộc bên ngoài.**
- Triệu chứng: đỏ khi cổng thanh toán sandbox chậm hoặc bảo trì.
- Cách chặn: trong E2E của **chính mình**, thay dịch vụ bên ngoài bằng bản giả chạy cục bộ (WireMock, MailHog). Còn câu hỏi "dịch vụ bên ngoài có đổi API không" là việc của **contract test** (phần B).

> ✅ **Tự kiểm tra 3:** Một E2E kiểm tra "hủy vé thì người đầu hàng chờ được giữ ghế" thỉnh thoảng đỏ trên CI với lỗi "không tìm thấy hold của u2". Việc tự động giữ ghế cho người chờ do một job nền chạy mỗi giây. Nguồn flaky nào? Sửa thế nào?
> <details><summary>Đáp án</summary>Nguồn 1 (timing). Test kiểm tra ngay sau khi hủy, nhưng job nền có thể chưa chạy (tới 1 giây sau mới chạy, CI chậm thì lâu hơn). Sửa: chờ theo điều kiện, ví dụ thử lại <code>GET /holds?customer=u2</code> mỗi 100 ms, tối đa 10 giây. Không sửa bằng <code>sleep(1500)</code>: vẫn có lúc không đủ, và lần nào cũng mất 1,5 giây.</details>

---

## 4. Playwright: E2E cho web UI tương lai của TicketHub

TicketHub chưa có web UI. Phần này chuẩn bị cho lúc có (frontend React/Next.js), để bạn hiểu E2E trình duyệt **chạy thế nào bên trong** chứ không chỉ chép mẫu.

### 4.1. Bên trong: Playwright điều khiển trình duyệt ra sao?

```
 Test (TypeScript)                 Playwright                     Trình duyệt thật
 ┌────────────────────┐   gọi API  ┌────────────────────┐ giao thức ┌──────────────────┐
 │ await page.click() │ ─────────► │ thư viện + driver  │ ────────► │ Chromium/Firefox/│
 │ await expect(...)  │ ◄───────── │ (tiến trình riêng) │ ◄──────── │ WebKit           │
 └────────────────────┘   kết quả  └────────────────────┘ sự kiện   └──────────────────┘
```

- Playwright **không** giả lập trình duyệt. Nó mở trình duyệt thật (Chromium, Firefox, WebKit) và điều khiển qua giao thức gỡ lỗi của trình duyệt (với Chromium là Chrome DevTools Protocol).
- Mỗi test chạy trong một **browser context** riêng: giống một cửa sổ ẩn danh mới, có cookie và localStorage riêng. Tạo context rất rẻ, nên các test cách ly với nhau mà không phải mở lại trình duyệt.

### 4.2. Auto-wait: cách Playwright chặn nguồn flaky số 1

Khi bạn viết `await page.getByRole('button', { name: 'Giữ ghế' }).click()`, Playwright không bấm ngay. Nó **kiểm tra lặp lại** cho tới khi nút: đã gắn vào trang, đang hiện, đứng yên (không còn trong hiệu ứng chuyển động), đang bật (không `disabled`), và không bị phần tử khác che. Hết thời gian chờ mới báo lỗi.

Tương tự, **web-first assertion** như `await expect(locator).toHaveText('Đã đặt')` không kiểm tra một lần rồi thôi, mà thử lại liên tục cho tới khi đúng hoặc hết thời gian chờ (mặc định 5 giây). Nhờ vậy bạn gần như không bao giờ cần `waitForTimeout(...)` (tức `sleep`).

### 4.3. Một test mẫu (minh họa, chưa chạy được vì chưa có web UI)

```typescript
// tests/e2e/buy-ticket.spec.ts
import { test, expect } from '@playwright/test';

test('khách giữ ghế A1 rồi xác nhận, ghế hiện là đã bán', async ({ page, request }) => {
  // Bước 0: tạo dữ liệu riêng cho test qua API (nhanh hơn bấm qua giao diện quản trị)
  const res = await request.post('/api/events', {
    data: { name: `Rock Night E2E-${Date.now()}`, rows: 2, cols: 3, startsAt: '2027-03-01T13:00:00Z' },
  });
  expect(res.status()).toBe(201);
  const { id } = await res.json();

  // Bước 1: chọn ghế và giữ
  await page.goto(`/events/${id}`);
  await page.getByTestId('seat-A1').click();
  await page.getByRole('button', { name: 'Giữ ghế' }).click();
  await expect(page.getByText('Đang giữ A1')).toBeVisible();

  // Bước 2: xác nhận
  await page.getByRole('button', { name: 'Xác nhận đặt vé' }).click();
  await expect(page.getByRole('heading', { name: 'Đặt vé thành công' })).toBeVisible();

  // Bước 3: quay lại sơ đồ, ghế A1 phải là đã bán
  await page.goto(`/events/${id}`);
  await expect(page.getByTestId('seat-A1')).toHaveAttribute('data-status', 'BOOKED');
});
```

Các lựa chọn trong test này, và lý do:

| Lựa chọn | Vì sao |
|---|---|
| Tìm phần tử bằng `getByRole` (vai trò + nhãn) | Giống cách người dùng (và trình đọc màn hình) nhận ra nút. Đổi CSS class không làm test gãy. |
| `getByTestId('seat-A1')` cho ô ghế | Ô ghế không có nhãn văn bản rõ ràng; thuộc tính `data-testid` là "hợp đồng" ổn định giữa test và giao diện. |
| Tạo sự kiện bằng `request.post` | Bước chuẩn bị không phải thứ ta đang test; đi qua API nhanh và ít gãy hơn đi qua giao diện. |
| Kiểm tra `data-status` thay vì màu ô | Màu là chi tiết trình bày, dễ đổi; trạng thái mới là điều ta cần chắc. |

Cấu hình đáng biết trong `playwright.config.ts`: `retries: process.env.CI ? 2 : 0` (trên CI cho chạy lại tối đa 2 lần) và `use: { trace: 'on-first-retry' }` (lần chạy lại đầu tiên ghi **trace**: ảnh chụp từng bước, request mạng, log console; mở bằng `npx playwright show-trace`).

> ⚠️ `retries` là con dao hai lưỡi. Nó giúp CI không đỏ vì lỗi mạng hiếm gặp, nhưng cũng **che** test flaky. Playwright đánh dấu test "xanh sau khi chạy lại" là **flaky** trong báo cáo. Hãy đọc mục đó mỗi tuần và sửa tận gốc.

### 4.4. Đồng hồ trong trình duyệt khác đồng hồ của server

Playwright có API `page.clock` để điều khiển thời gian **trong trình duyệt** (ví dụ tua nhanh bộ đếm ngược "Còn 09:59" trên giao diện). Nhưng việc hold hết hạn xảy ra ở **server**. Tua đồng hồ trình duyệt không làm server nhả ghế. Muốn E2E "hold hết hạn" thì phải điều khiển `Clock` của server (mục 15.3).

---

# Phần B — Contract test

## 5. Vì sao cần contract test

### 5.1. Quay lại chuyện 2

Backend đổi `startsAt` thành `startTime`. Thử xem từng loại test có bắt được không:

| Loại test | Bắt được? | Vì sao |
|---|---|---|
| Unit test backend | ❌ | Được sửa cùng lúc với code, nên luôn khớp với code mới |
| Integration test backend | ❌ | Như trên |
| Unit test frontend (mock API) | ❌ | Mock vẫn trả `startsAt` như cũ; mock không biết backend đã đổi |
| E2E chạy cả hai | ✅ nhưng muộn | Chỉ khi cả hai đã deploy chung một môi trường. Nếu frontend phát hành độc lập, lỗi lộ ra trên production |

Vấn đề cốt lõi: **mock ở phía consumer là một lời hứa mà không ai kiểm tra xem provider có giữ không.** Contract test biến lời hứa đó thành thứ được kiểm tra tự động, **ở cả hai phía**.

### 5.2. Ví dụ đời thường: ổ cắm và phích cắm

Nhà sản xuất ổ cắm và nhà sản xuất nồi cơm không bao giờ ngồi chung phòng thí nghiệm. Họ cùng tuân theo một **tiêu chuẩn** (khoảng cách chân cắm, điện áp). Nhà sản xuất nồi cơm kiểm tra phích cắm **với bản mẫu của tiêu chuẩn**. Nhà sản xuất ổ cắm kiểm tra ổ cắm **với cùng tiêu chuẩn đó**. Cả hai đều đạt thì cắm vào nhau sẽ vừa, dù chưa từng thử trực tiếp.

Contract test làm đúng như vậy, với "tiêu chuẩn" là một file mô tả request và response.

### 5.3. Thuật ngữ

| Thuật ngữ | Nghĩa | Trong TicketHub M8 |
|---|---|---|
| **Consumer** | Bên **gọi** API | Module Booking (gọi Payment để thu tiền); hoặc web UI (gọi API sự kiện) |
| **Provider** | Bên **cung cấp** API | Payment service; hoặc TicketHub API |
| **Interaction** | Một cặp "khi consumer gửi request này, nó mong nhận response như kia" | "Thu tiền booking B-42 → `201` có `paymentId` và `status`" |
| **Contract / pact** | File JSON gom mọi interaction giữa một cặp consumer–provider | `booking-payment-service.json` |
| **Provider state** | Điều kiện dữ liệu cần có ở provider trước khi chạy một interaction | "cổng thanh toán đang chấp nhận giao dịch" |
| **Pact Broker** | Máy chủ lưu pact và kết quả kiểm chứng, theo phiên bản | Pact Broker tự host, hoặc dịch vụ PactFlow |

**Consumer-driven** (hướng theo consumer) nghĩa là: consumer viết ra **chỉ những gì nó thật sự dùng**. Provider được tự do đổi mọi thứ khác. Nếu không consumer nào đọc trường `fee`, provider xóa `fee` thoải mái.

---

## 6. Luồng Pact, từng bước

Ví dụ của M8: **Booking** (consumer) gọi **Payment service** (provider) để thu tiền. Code dưới đây đã được chạy thử với Pact JVM 4.7.7 và JUnit 5 trong một project nháp; các đoạn output trích từ lần chạy đó.

### Bước 1: consumer viết test, Pact dựng một provider giả

Code consumer cần kiểm tra là `PaymentClient`, một class dùng `java.net.http.HttpClient` gửi `POST /payments` rồi đọc `paymentId`, `status` từ response.

```java
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "payment-service")
class PaymentClientPactTest {

  @Pact(consumer = "booking")
  V4Pact chargeBooking(PactDslWithProvider builder) {
    return builder
        .given("payment gateway accepts charges")          // provider state
        .uponReceiving("charge booking B-42")              // tên interaction
        .method("POST")
        .path("/payments")
        .headers("Content-Type", "application/json")
        .body(
            new PactDslJsonBody()
                .stringValue("bookingId", "B-42")          // phải đúng giá trị này
                .integerType("amount", 1_000_000)          // chỉ cần là số nguyên
                .stringValue("currency", "VND"))
        .willRespondWith()
        .status(201)
        .body(
            new PactDslJsonBody()
                .stringType("paymentId", "pay-123")        // chuỗi bất kỳ
                .stringMatcher("status", "AUTHORIZED|DECLINED", "AUTHORIZED"))
        .toPact(V4Pact.class);
  }

  @Test
  @PactTestFor(pactMethod = "chargeBooking")
  void chargesBooking(MockServer mockServer) throws Exception {
    var client = new PaymentClient(URI.create(mockServer.getUrl()));

    var result = client.charge("B-42", 1_000_000);

    assertThat(result.paymentId()).isEqualTo("pay-123");
    assertThat(result.status()).isEqualTo("AUTHORIZED");
  }
}
```

(Dependency `au.com.dius.pact.consumer:junit5`. Import: `au.com.dius.pact.consumer.MockServer`, `au.com.dius.pact.consumer.dsl.PactDslJsonBody`, `au.com.dius.pact.consumer.dsl.PactDslWithProvider`, `au.com.dius.pact.consumer.junit5.PactConsumerTestExt`, `au.com.dius.pact.consumer.junit5.PactTestFor`, `au.com.dius.pact.core.model.V4Pact`, `au.com.dius.pact.core.model.annotations.Pact`.)

Chuyện gì xảy ra khi test chạy:

```
  ┌──────────────────────┐   POST /payments    ┌───────────────────────────────┐
  │ PaymentClient (thật) │ ──────────────────► │ Mock provider của Pact        │
  │                      │                     │ (cổng ngẫu nhiên, vd 54321)   │
  │                      │ ◄────────────────── │ 1. request có khớp kỳ vọng?   │
  └──────────────────────┘   201 {paymentId,   │ 2. khớp → trả response mẫu    │
                                  status}      │ 3. ghi lại: đã được gọi chưa? │
                                               └───────────────────────────────┘
```

1. Pact khởi động một **HTTP server giả** trên cổng ngẫu nhiên, đã nạp sẵn interaction ở trên.
2. Code **thật** của consumer (`PaymentClient`) gửi request tới server giả.
3. Server giả so request với kỳ vọng. Sai method, sai path, thiếu `bookingId`... thì trả lỗi và test đỏ: **consumer phát hiện chính nó gọi sai**.
4. Khớp thì trả response mẫu. Consumer test kiểm tra code đọc response đúng.
5. Cuối test, Pact kiểm tra mọi interaction **đã được gọi** (khai báo mà không gọi cũng là lỗi).
6. Test xanh thì Pact **ghi file** `target/pacts/booking-payment-service.json`.

**Trạng thái sau bước 1:** có một file pact trên máy consumer. Provider chưa biết gì.

Trích file pact thật sinh ra (rút gọn):

```json
{
  "consumer": { "name": "booking" },
  "provider": { "name": "payment-service" },
  "interactions": [{
    "description": "charge booking B-42",
    "providerStates": [{ "name": "payment gateway accepts charges" }],
    "request": {
      "method": "POST", "path": "/payments",
      "body": { "content": { "amount": 1000000, "bookingId": "B-42", "currency": "VND" } },
      "matchingRules": { "body": { "$.amount": { "matchers": [{ "match": "integer" }] } } }
    },
    "response": {
      "status": 201,
      "body": { "content": { "paymentId": "pay-123", "status": "AUTHORIZED" } },
      "matchingRules": { "body": {
        "$.paymentId": { "matchers": [{ "match": "type" }] },
        "$.status": { "matchers": [{ "match": "regex", "regex": "AUTHORIZED|DECLINED" }] }
      } }
    }
  }]
}
```

Để ý `matchingRules`: file không chỉ lưu **giá trị mẫu** mà còn lưu **luật so khớp**. Mục 7.1 giải thích vì sao điều này quan trọng.

### Bước 2: consumer xuất bản pact lên broker

CI của consumer, sau khi test xanh, đẩy file lên Pact Broker kèm **phiên bản** (thường là git SHA) và **nhánh**:

```bash
pact-broker publish target/pacts --consumer-app-version "$GIT_SHA" --branch main
```

**Trạng thái sau bước 2:** broker biết "booking phiên bản `a1b2c3` (nhánh main) mong đợi payment-service trả lời như thế này".

### Bước 3: CI của provider kiểm chứng pact với provider thật

Provider viết một test kiểm chứng. Test này không tự chứa kỳ vọng nào; mọi kỳ vọng đến từ file pact. (Trích đoạn: `port` là cổng của Payment service thật đang chạy trong test, ví dụ Spring Boot với `RANDOM_PORT`.)

```java
@Provider("payment-service")
@PactFolder("pacts") // ở project thật: @PactBroker, lấy pact từ broker
class PaymentProviderPactTest {

  @BeforeEach
  void setTarget(PactVerificationContext context) {
    context.setTarget(new HttpTestTarget("localhost", port)); // provider THẬT
  }

  @TestTemplate
  @ExtendWith(PactVerificationInvocationContextProvider.class)
  void verifyPact(PactVerificationContext context) {
    context.verifyInteraction(); // phát lại từng interaction trong pact
  }

  @State("payment gateway accepts charges")
  void gatewayAccepts() {
    // Chuẩn bị dữ liệu cho provider state: vd. cấu hình cổng thanh toán giả luôn chấp nhận
  }
}
```

Với **mỗi** interaction trong pact:

1. Gọi method `@State` có tên trùng provider state để chuẩn bị dữ liệu.
2. **Phát lại** đúng request trong pact tới provider thật.
3. So response thật với response trong pact, **theo matchingRules**.

Lần chạy thật trong project nháp: provider trả `{"paymentId":"pay-9f1c","status":"AUTHORIZED","fee":0}`. Khác giá trị mẫu (`pay-123`), lại có thêm trường `fee` mà consumer không khai báo. Kết quả:

```
Verifying a pact between booking and payment-service
    returns a response which
      has status code 201 (OK)
      has a matching body (OK)
```

Xanh, vì `paymentId` chỉ cần là chuỗi (luật `type`), và **trường thừa được phép**.

**Trạng thái sau bước 3:** broker ghi "payment-service phiên bản `d4e5f6` **đã kiểm chứng thành công** pact của booking `a1b2c3`".

### Bước 4: provider phá hợp đồng, CI đỏ trước khi deploy

Ai đó đổi tên `status` thành `state` trong Payment service. Chạy lại bước 3 (output thật, rút gọn):

```
  Given payment gateway accepts charges
  charge booking B-42
    returns a response which
      has status code 201 (OK)
      has a matching body (FAILED)

1) Verifying a pact between booking and payment-service - charge booking B-42 has a matching body
    1.1) body: $ Actual map is missing the following keys: status
```

Thông báo chỉ **đúng consumer nào** (booking), **interaction nào** (charge booking B-42), **trường nào** (`status`). So với E2E báo "không thấy chữ Đặt vé thành công", khác biệt rất lớn.

### Bước 5: "can I deploy?"

Trước khi deploy bất kỳ bên nào, pipeline hỏi broker:

```bash
pact-broker can-i-deploy --pacticipant payment-service --version "$GIT_SHA" --to-environment production
```

Broker tra **ma trận** phiên bản: phiên bản payment-service này đã được kiểm chứng thành công với **những phiên bản consumer đang chạy trên production** chưa? Có thì cho deploy; chưa thì chặn. Deploy xong, pipeline báo lại cho broker (`pact-broker record-deployment ...`) để broker biết production đang chạy phiên bản nào.

Toàn cảnh:

```
 CI consumer (booking)                Pact Broker                    CI provider (payment)
 ─────────────────────                ───────────                    ─────────────────────
 1. consumer test xanh
    → sinh pact JSON
 2. publish (v=a1b2c3) ───────────►  lưu pact
                                     │
                                     └── (webhook) ───────────────► 3. tải pact, chạy
                                                                       verify với app thật
                                     lưu kết quả ◄─────────────────── publish kết quả
 5. can-i-deploy? ───────────────►  tra ma trận phiên bản ◄──────── 5. can-i-deploy?
    ◄─── yes/no                                                        ───► yes/no
```

> ✅ **Tự kiểm tra 6:** Provider **thêm** trường `fee` vào response. Có làm đỏ pact không? Provider **xóa** trường `paymentId`? Provider đổi `status` từ chuỗi sang số `1`?
> <details><summary>Đáp án</summary>Thêm <code>fee</code>: không đỏ (trường thừa được phép, đã thấy ở bước 3). Xóa <code>paymentId</code>: đỏ, vì consumer khai báo dùng nó. Đổi <code>status</code> thành số: đỏ, vì luật <code>regex</code> "AUTHORIZED|DECLINED" không khớp số 1.</details>

---

## 7. Viết contract cho tốt: matcher, phạm vi, và OpenAPI

### 7.1. Vì sao dùng matcher thay vì giá trị cố định

Nếu consumer viết `.stringValue("paymentId", "pay-123")` (đòi đúng giá trị), provider thật sinh mã ngẫu nhiên nên **không bao giờ** trả `pay-123`. Pact đỏ dù hai bên hoàn toàn tương thích. Ngược lại, nếu dùng matcher quá lỏng cho trường mà consumer phụ thuộc vào giá trị (như `status`), provider đổi `AUTHORIZED` thành `OK` mà pact vẫn xanh.

| Trường | Consumer phụ thuộc vào gì | Matcher phù hợp |
|---|---|---|
| `paymentId` | Chỉ cần là chuỗi để lưu lại | `stringType` |
| `amount` | Là số nguyên | `integerType` |
| `status` | Dùng để rẽ nhánh: `AUTHORIZED` hay `DECLINED` | `stringMatcher` với regex liệt kê đúng các giá trị consumer xử lý |
| `bookingId` trong request | Phải đúng mã consumer gửi | `stringValue` (giá trị cố định) |

Nguyên tắc **Postel**: "khắt khe với cái mình gửi đi, dễ dãi với cái mình nhận về". Consumer chỉ kiểm tra những gì nó **thật sự dùng**.

### 7.2. Contract test **không** kiểm tra nghiệp vụ

Pact kiểm tra **hình dạng** cuộc nói chuyện: request này thì response có cấu trúc kia. Nó **không** kiểm tra "thu tiền thì số dư giảm đúng" hay "booking đã thanh toán thì không thu lại". Đó là việc của unit/integration test bên provider. Viết pact với hàng chục interaction kiểm tra từng quy tắc nghiệp vụ là biến pact thành E2E chậm và dễ gãy.

### 7.3. Hướng provider: so OpenAPI

Một cách khác: provider công bố **đặc tả OpenAPI** ([G4.02](../gd4-backend/02-openapi-grpc-graphql.md)), và CI so đặc tả mới với đặc tả cũ bằng công cụ như **oasdiff** để phát hiện thay đổi phá vỡ (xóa trường, đổi kiểu, thêm tham số bắt buộc).

| | Consumer-driven (Pact) | So OpenAPI |
|---|---|---|
| Ai viết hợp đồng | Mỗi consumer, theo cái nó dùng | Provider |
| Biết thay đổi nào **thật sự** làm hỏng ai | ✅ Biết đích danh consumer | ❌ Chỉ biết "thay đổi này có thể phá ai đó" |
| Cần consumer hợp tác | Có (phải viết test, publish) | Không |
| Hợp với | Các team trong cùng công ty | API công khai, không biết hết consumer |

Hai cách không loại trừ nhau. TicketHub có thể dùng cả hai: OpenAPI cho API công khai, Pact cho Booking ↔ Payment.

> 💬 **Nói thật:** từ M0 đến M7, TicketHub là **một** ứng dụng (modular monolith). Ranh giới giữa các module là **interface Java**, và trình biên dịch đã kiểm tra hợp đồng đó miễn phí: đổi tên method là không biên dịch được. Contract test chỉ đáng tiền khi hai bên **deploy độc lập**: web UI riêng, hoặc Payment service tách ra ở M8. Đừng dựng Pact Broker ở M3 "cho chuyên nghiệp".

---

# Phần C — Load test

## 8. Các loại test hiệu năng

Cùng một công cụ (k6), khác nhau ở **hình dạng tải theo thời gian** và **câu hỏi** cần trả lời:

```
 Load test               Stress test              Spike test               Soak test
 tải                     tải                      tải                      tải
 │   ┌────────┐          │            ╱           │   ┌┐                   │ ┌──────────────────┐
 │  ╱          ╲         │         ╱              │   ││                   │╱                    ╲
 │ ╱            ╲        │      ╱                 │   ││                   │
 │╱              ╲       │   ╱                    │___││____               │
 └──────────────── t     └─────────────── t       └──────────── t          └───────────────────── t
  ~10–30 phút             tăng tới khi gãy         tăng vọt trong vài giây  vài giờ, tải vừa phải
```

| Loại | Câu hỏi | Ví dụ TicketHub |
|---|---|---|
| **Load test** | Ở tải **dự kiến**, có đạt mục tiêu độ trễ và tỉ lệ lỗi (NFR) không? | 1.000 lượt giữ ghế/giây trong 10 phút |
| **Stress test** | Tăng dần tới khi **gãy**: gãy ở mức nào, gãy kiểu gì (chậm dần hay sập hẳn), có tự hồi phục không? | Tăng tới 5.000/giây |
| **Spike test** | Tải **tăng vọt** từ gần 0 lên đỉnh trong vài giây | Đúng 20:00:00 mở bán |
| **Soak test** | Tải vừa trong **nhiều giờ**: có rò bộ nhớ, rò connection, log đầy đĩa không? | 300/giây trong 4 giờ |

Con số "1.000 request/giây khi mở bán" là ví dụ NFR (yêu cầu phi chức năng) trong [SWE Roadmap](../../SWE-Roadmap.md) ở mốc M1. NFR tốt luôn có **dạng đo được**: "ở 1.000 lượt giữ ghế/giây, p99 độ trễ < 300 ms và tỉ lệ lỗi < 1%". Bài này dùng đúng mục tiêu đó làm ví dụ; con số thật sẽ chốt khi viết SRS ở M1 ([G2.03](../gd2-quy-trinh/03-yeu-cau.md)).

---

## 9. Đọc độ trễ: percentile, và vì sao trung bình nói dối

### 9.1. Trung bình che mất người chịu thiệt

Một lần đo 1.000 request giữ ghế: 980 request mất 50 ms, 20 request mất 4.000 ms (bị kẹt chờ khóa ở ghế "nóng").

- **Trung bình** = (980 × 50 + 20 × 4.000) / 1.000 = (49.000 + 80.000) / 1.000 = **129 ms**. Nghe rất ổn.
- Nhưng **2%** khách chờ **4 giây**. Ở flash sale 100.000 khách, đó là 2.000 người nhìn vòng xoay rồi bấm lại.

Trung bình trộn người nhanh và người chậm thành một con số không đại diện cho **ai cả**: không ai thật sự chờ 129 ms.

### 9.2. Percentile là gì

**Percentile thứ X** (viết **pX**, ví dụ p95) là giá trị mà **X%** số request nhanh hơn hoặc bằng nó.

- **p50** (trung vị, median): một nửa nhanh hơn, một nửa chậm hơn. Trải nghiệm "điển hình".
- **p95**: 95% nhanh hơn hoặc bằng; 5% còn lại chậm hơn.
- **p99**: chỉ 1% chậm hơn. Đây là "đuôi" (tail latency).

Cách tính đơn giản nhất (**nearest rank**): sắp xếp n giá trị tăng dần, pX là phần tử thứ ⌈X/100 × n⌉.

Áp vào ví dụ 9.1 (n = 1.000, đã sắp xếp: 980 số 50 rồi 20 số 4.000):

| Percentile | Hạng ⌈X/100 × 1000⌉ | Giá trị |
|---|---|---|
| p50 | 500 | 50 ms |
| p95 | 950 | 50 ms |
| p98 | 980 | 50 ms |
| p99 | 990 | **4.000 ms** |

p99 lộ ngay vấn đề mà trung bình che.

> Các công cụ có thể nội suy khác nhau một chút giữa hai phần tử liền kề. Với lượng mẫu lớn, chênh lệch không đáng kể. Điều quan trọng là **so sánh cùng một công cụ, cùng một cách tính**.

### 9.3. Vì sao quan tâm tới p99 khi chỉ có 1% chậm?

Ba lý do:

1. **Một thao tác của người dùng thường gồm nhiều request.** Trang sơ đồ ghế gọi 10 request. Nếu mỗi request có 2% khả năng chậm, xác suất **ít nhất một** request chậm là 1 − 0,98¹⁰ ≈ **18,3%**. "Đuôi" của từng request thành "thân" của trải nghiệm người dùng.
2. **Người bị chậm thường là người quan trọng nhất.** Ở TicketHub, request chậm nhất là request tranh ghế hàng A, tức đúng những khách hăng hái nhất.
3. **Đuôi báo trước sự sụp đổ.** Khi hệ thống sắp quá tải, p99 tăng **trước** trung bình (hàng đợi bắt đầu hình thành ở một vài chỗ).

### 9.4. Hai điều cấm khi làm việc với percentile

- **Không lấy trung bình của các p99.** Hai server, một server p99 = 100 ms, một server p99 = 900 ms. p99 của **cả hệ thống** không phải 500 ms; muốn biết thì phải gộp **toàn bộ mẫu** (hoặc histogram) rồi tính lại.
- **Không báo một percentile đơn độc.** Báo kèm số mẫu, khoảng thời gian, và mức tải: "p99 = 280 ms, 600.000 request, 10 phút, 1.000 req/s".

---

## 10. Mô hình đóng và mô hình mở: cái bẫy "coordinated omission"

### 10.1. Hai cách sinh tải

- **Mô hình đóng (closed):** có N người dùng ảo (VU, virtual user). Mỗi VU gửi request, **chờ** response, rồi mới gửi request tiếp. Số request đang chờ xử lý không bao giờ vượt quá N.
- **Mô hình mở (open):** khách **đến** theo nhịp cố định (ví dụ 100 khách/giây), **bất kể** server đang nhanh hay chậm. Server chậm thì khách dồn lại.

Ngoài đời, khách mua vé là mô hình **mở**: 20:00 tới là họ bấm, họ không biết và không quan tâm người trước đã được phục vụ xong chưa.

### 10.2. Mô phỏng: server "đóng băng" 10 giây

Kịch bản: muốn đo ở **100 request/giây** (cứ 10 ms một request) trong **60 giây**. Bình thường mỗi request mất 5 ms. Từ giây thứ 30 đến giây thứ 40, server **đứng hình** (ví dụ GC dừng toàn bộ, hoặc khóa database bị giữ): mọi request đến trong khoảng này phải chờ tới giây 40.

**Mô hình đóng, 1 VU**, đi từng bước:

| Thời điểm | Chuyện xảy ra |
|---|---|
| 0 → 30 s | Gửi đều mỗi 10 ms, mỗi request 5 ms. Ghi được 3.000 mẫu, mỗi mẫu 5 ms. |
| 30 s | Gửi request thứ 3.001. Server đứng hình. VU **ngồi chờ**. |
| 40,005 s | Request đó xong, mất 10.005 ms. Ghi **1 mẫu** chậm. |
| 40 → 60 s | Tiếp tục đều đặn. Thêm 2.000 mẫu 5 ms. |

Trong 10 giây đứng hình, lẽ ra có **1.000** khách đến (100/giây). Công cụ đo chỉ ghi **1**. 999 khách bị "bỏ quên", vì chính công cụ đo đã **phối hợp** (coordinate) với server: server chậm thì nó cũng chậm lại theo. Hiện tượng này gọi là **coordinated omission** (bỏ sót do phối hợp), thuật ngữ của Gil Tene.

**Mô hình mở**: cứ 10 ms có một khách đến. Khách đến lúc 30,000 s chờ 10 s, khách đến lúc 35,000 s chờ 5 s, khách đến lúc 39,990 s chờ 10 ms... Tổng cộng 6.000 mẫu, trong đó 1.000 mẫu chậm trải đều từ 0 đến 10 giây.

Kết quả từ một chương trình mô phỏng đúng kịch bản trên (code ở bài 4, mục 14; đã chạy để lấy số):

```
Đóng:  5001 request | avg=    7.0 ms | p50=    5 | p95=    5 | p99=    5 | max=10005
Mở  :  6000 request | avg=  839.2 ms | p50=    5 | p95= 7005 | p99= 9405 | max=10005
```

Cùng một server, cùng một sự cố. Mô hình đóng báo **p99 = 5 ms**: "tuyệt vời". Mô hình mở báo **p99 ≈ 9,4 giây**: đúng trải nghiệm của khách. Mang báo cáo thứ nhất đi họp là quyết định sai.

### 10.3. Chọn mô hình nào?

| Mô hình | Executor của k6 | Khi nào dùng |
|---|---|---|
| Mở | `constant-arrival-rate`, `ramping-arrival-rate` | Mô phỏng khách đến từ Internet: flash sale, API công khai. **Mặc định cho TicketHub.** |
| Đóng | `constant-vus`, `ramping-vus` | Số người dùng thật sự bị giới hạn (ví dụ 50 nhân viên soát vé dùng app nội bộ), hoặc khi muốn đo thông lượng tối đa |

### 10.4. Cần bao nhiêu VU? Định luật Little

Với mô hình mở, k6 vẫn cần VU để **thực thi** từng lượt (iteration). Bao nhiêu VU là đủ? Dùng **định luật Little**:

```
số việc đang diễn ra cùng lúc  =  tốc độ đến  ×  thời gian mỗi việc
          L                    =      λ       ×        W
```

Ví dụ: 1.000 lượt/giây, mỗi lượt (giữ ghế, không ngủ) mất 0,3 giây → cần khoảng **300 VU** bận cùng lúc. Nếu lượt nào giữ được ghế còn "ngủ" 2–5 giây để mô phỏng khách điền thông tin thanh toán, số VU bận tăng theo. Thiếu VU, k6 không bắt đầu được lượt mới đúng giờ và đếm chúng vào metric `dropped_iterations`. Khi đó **kết quả không còn đáng tin**, vì tải thật thấp hơn tải bạn nghĩ.

> ✅ **Tự kiểm tra 10:** Báo cáo load test ghi "p99 = 12 ms ở 2.000 req/s", dùng executor `constant-vus` với 20 VU. Bạn nghi ngờ điều gì?
> <details><summary>Đáp án</summary>Với 20 VU mô hình đóng, muốn đạt 2.000 req/s thì mỗi request phải mất trung bình 20 / 2.000 = 10 ms (định luật Little). Nếu server chậm lại, số request/giây tự giảm theo và những khoảnh khắc chậm bị đo thiếu (coordinated omission). Cần chạy lại bằng <code>constant-arrival-rate</code> ở 2.000/giây và xem <code>dropped_iterations</code> có bằng 0 không.</details>

---

## 11. k6 bên trong

**k6** là công cụ load test mã nguồn mở của Grafana Labs. Bạn viết kịch bản bằng JavaScript; bản thân k6 viết bằng Go và chạy kịch bản trong một **máy ảo JavaScript nhúng**, **không** phải Node.js (vì vậy không dùng được thư viện npm tùy ý).

### 11.1. Vòng đời một lần chạy

```
 ┌───────────┐   ┌─────────┐   ┌───────────────────────────────────┐   ┌──────────┐   ┌─────────┐
 │ init code │──►│ setup() │──►│ VU code: default function chạy    │──►│teardown()│──►│ summary │
 │ (mỗi VU)  │   │ (1 lần) │   │ lặp lại theo executor, nhiều VU   │   │ (1 lần)  │   │ + exit  │
 └───────────┘   └─────────┘   └───────────────────────────────────┘   └──────────┘   └─────────┘
```

- **Init code** (mọi thứ ngoài function): chạy một lần cho **mỗi** VU, để nạp module, đọc file, khai báo `options`. Không gửi request ở đây.
- **`setup()`**: chạy **một lần** trước khi tải bắt đầu, ví dụ tạo sự kiện thử. Giá trị trả về được truyền vào mọi lượt.
- **Default function** (VU code): một **lượt** (iteration) của một khách. Executor quyết định chạy bao nhiêu lượt, theo nhịp nào.
- **`teardown()`**: chạy một lần sau khi hết tải, ví dụ in số liệu để kiểm tra tính đúng.
- **Mỗi VU có máy ảo JavaScript riêng.** Biến toàn cục **không** chia sẻ giữa các VU. Muốn đếm chung thì dùng **custom metric** (`Counter`), k6 tự cộng dồn.

### 11.2. Metric quan trọng

| Metric | Loại | Nghĩa |
|---|---|---|
| `http_req_duration` | Trend (phân phối) | Thời gian gửi + chờ + nhận một request. **Không** gồm phần tra DNS và mở kết nối. Đây là "độ trễ" thường báo cáo. |
| `http_req_failed` | Rate (tỉ lệ) | Tỉ lệ request bị coi là **thất bại**. Mặc định status 200–399 là thành công; đổi được bằng `http.setResponseCallback`. |
| `checks` | Rate | Tỉ lệ `check(...)` đúng |
| `iterations` | Counter | Số lượt đã chạy |
| `dropped_iterations` | Counter | Số lượt **không bắt đầu được** đúng giờ vì thiếu VU (mô hình mở) |
| `vus` | Gauge | Số VU đang chạy |

### 11.3. Threshold: biến số đo thành đạt/không đạt

**Threshold** là điều kiện pass/fail trên metric, ví dụ `'p(99)<300'`. Hết test, nếu bất kỳ threshold nào không đạt, k6 in dấu ✗ và **thoát với mã lỗi 99**. Vì mã thoát khác 0, CI tự đánh dấu bước đó đỏ, không cần ai đọc báo cáo bằng mắt.

Threshold có thể áp lên **một phần** metric nhờ **tag**: `'http_req_duration{name:hold}'` chỉ xét các request được gắn tag `name: 'hold'`. Nhờ vậy endpoint giữ ghế và endpoint xác nhận có mục tiêu riêng.

Muốn dừng sớm khi đã rõ là thất bại (đỡ tốn 10 phút): `{ threshold: 'p(99)<300', abortOnFail: true, delayAbortEval: '30s' }`. `delayAbortEval` cho hệ thống "khởi động" 30 giây rồi mới bắt đầu xét.

---

## 12. Kịch bản k6 cho flash sale Rock Night

Đây là kịch bản đầy đủ cho M8. Nó giả định API của M3 (`POST /events/{id}/holds`, `POST /holds/{holdId}/confirm`) và một endpoint chỉ có ở môi trường test, `GET /stats`, để đối chiếu số liệu. Ở bài 5 mục 14, bạn sẽ chạy nó với một server giả viết bằng Java.

```javascript
// flash-sale.js — mô phỏng 20:00 mở bán Rock Night (M8).
// Chạy: k6 run -e BASE=http://localhost:8080 flash-sale.js
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const BASE = __ENV.BASE || 'http://localhost:8080';
const EVENT_ID = __ENV.EVENT_ID || '42';

// Số liệu nghiệp vụ tự định nghĩa: k6 tự cộng dồn và in ở cuối.
const holdsOk = new Counter('holds_ok');
const holdsConflict = new Counter('holds_conflict');
const confirmsOk = new Counter('confirms_ok');

// 409 (ghế đã có người giữ) là câu trả lời ĐÚNG khi tranh ghế, không phải lỗi.
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409));

export const options = {
  scenarios: {
    flash_sale: {
      executor: 'ramping-arrival-rate', // mô hình MỞ: khách đến theo nhịp, không chờ nhau
      startRate: 50,
      timeUnit: '1s',
      preAllocatedVUs: 200,
      maxVUs: 2000,
      stages: [
        { target: 1000, duration: '10s' }, // 20:00:00 → 20:00:10: tăng vọt lên 1.000 lượt/giây
        { target: 1000, duration: '50s' }, // giữ đỉnh
        { target: 0, duration: '10s' }, // hạ nhiệt
      ],
    },
  },
  thresholds: {
    'http_req_duration{name:hold}': ['p(95)<200', 'p(99)<300'],
    'http_req_duration{name:confirm}': ['p(99)<500'],
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
    dropped_iterations: ['count==0'], // máy tạo tải không theo kịp thì kết quả vô nghĩa
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
};

function randInt(min, max) {
  return min + Math.floor(Math.random() * (max - min + 1));
}

// 70% khách nhắm hàng A–E (ghế "nóng"), 30% rải hàng F–T. Sơ đồ 20 hàng × 30 ghế.
function pickSeat() {
  const row = Math.random() < 0.7 ? randInt(0, 4) : randInt(5, 19);
  return String.fromCharCode(65 + row) + randInt(1, 30);
}

export default function () {
  const seat = pickSeat();
  const hold = http.post(
    `${BASE}/events/${EVENT_ID}/holds`,
    JSON.stringify({ customerId: `u${__VU}-${__ITER}`, seats: [seat] }),
    { headers: { 'Content-Type': 'application/json' }, tags: { name: 'hold' } },
  );
  check(hold, { 'hold: 201 hoặc 409': (r) => r.status === 201 || r.status === 409 });

  if (hold.status === 409) {
    holdsConflict.add(1);
    return;
  }
  if (hold.status !== 201) {
    return;
  }
  holdsOk.add(1);

  sleep(randInt(2, 5)); // khách điền thông tin thanh toán

  const holdId = hold.json('holdId');
  const confirm = http.post(`${BASE}/holds/${holdId}/confirm`, null, {
    headers: { 'Idempotency-Key': `confirm-${holdId}` },
    tags: { name: 'confirm' },
  });
  if (check(confirm, { 'confirm: 201': (r) => r.status === 201 })) {
    confirmsOk.add(1);
  }
}

// Chạy MỘT lần sau khi hết tải: in số liệu để đối chiếu bất biến "không bán trùng".
export function teardown() {
  const stats = http.get(`${BASE}/stats`).json();
  console.log(`Ghế đã bị giữ hoặc bán: ${stats.takenSeats} (tối đa 600), booking: ${stats.bookings}`);
}
```

Các quyết định trong kịch bản, và lý do:

| Quyết định | Lý do | Nếu làm khác thì sao |
|---|---|---|
| `ramping-arrival-rate` | Khách đến theo nhịp, không chờ nhau (mục 10) | `ramping-vus` đo thiếu đúng lúc hệ thống chậm nhất |
| 10 giây tăng vọt lên 1.000/giây | Mô phỏng spike lúc mở bán | Tăng từ từ trong 5 phút sẽ không phát hiện lỗi "khởi động lạnh" (cache trống, pool chưa mở đủ kết nối) |
| 70% khách nhắm hàng A–E | Ngoài đời, ghế đẹp bị tranh nhiều nhất. Tranh chấp tập trung là thứ làm lộ lỗi khóa | Chọn ghế đều ngẫu nhiên làm tranh chấp thấp hơn thực tế, kết quả quá lạc quan |
| 409 không tính là lỗi | Hết ghế mà trả 409 là hệ thống **đúng** | Không khai báo thì `http_req_failed` gần 100% (600 ghế, hàng chục nghìn lượt), threshold vô nghĩa |
| Tag `name` riêng cho hold và confirm | Hai endpoint có mục tiêu độ trễ khác nhau | Gộp chung thì confirm nhanh che hold chậm |
| `sleep(2..5)` trước confirm | Khách thật cần thời gian điền thông tin; ghế ở trạng thái `HELD` lâu, giống thực tế | Bỏ sleep thì tải confirm dồn ngay sau hold, không giống thật |
| Gửi `Idempotency-Key` | k6 không tự thử lại, nhưng client thật thì có; gửi header như client thật để đo đúng đường đi của request, kể cả chi phí kiểm tra key ([G4.12](../gd4-backend/12-idempotency-retry.md)) | Đo thiếu chi phí kiểm tra idempotency |
| `dropped_iterations: count==0` | Bảo vệ tính hợp lệ của chính bài test | Thiếu VU mà không biết, báo cáo đẹp giả |

> ⚠️ **Đúng trước, nhanh sau.** Hệ thống nhanh mà bán trùng ghế thì vô dụng. Sau mỗi lần chạy, luôn kiểm tra **bất biến nghiệp vụ**: không ghế nào có hơn một booking, số booking không vượt số ghế, `confirms_ok` khớp số booking trong database. Với PostgreSQL ở M8, một câu SQL kiểu `SELECT event_id, seat_code, COUNT(*) FROM booking_seat ... GROUP BY event_id, seat_code HAVING COUNT(*) > 1` phải trả **0 dòng**.

---

## 13. Đọc kết quả và tìm nút cổ chai

### 13.1. Đọc bản tổng kết cuối test

Cuối mỗi lần chạy, k6 in bản tổng kết (định dạng thay đổi giữa các phiên bản k6; bản 2.x mặc định dùng chế độ `compact`). Những dòng cần nhìn đầu tiên, **minh họa**:

```
  THRESHOLDS
    http_req_duration{name:hold}
    ✓ 'p(95)<200' p(95)=87.12ms
    ✗ 'p(99)<300' p(99)=412.55ms
    http_req_failed
    ✓ 'rate<0.01' rate=0.12%
    dropped_iterations
    ✓ 'count==0' count=0

  http_req_duration{name:hold}: avg=41.3ms min=6.1ms med=22.4ms max=3.21s p(90)=61.0ms p(95)=87.12ms p(99)=412.55ms
```

Đọc theo thứ tự:

1. **`dropped_iterations` có bằng 0 không?** Không thì dừng lại: tải thật thấp hơn tải mong muốn, mọi con số còn lại đều không đáng tin. Tăng `maxVUs` hoặc dùng máy tạo tải mạnh hơn.
2. **Threshold nào ✗?** Ở đây p95 đạt nhưng p99 không đạt: phần lớn request ổn, nhưng có một "đuôi" chậm.
3. **So `med` (p50), p95, p99, max.** Med 22 ms, p95 87 ms, p99 412 ms, max 3,2 s: đuôi dài. Đuôi dài thường do **tranh chấp** (chờ khóa, chờ connection), không phải do code chậm đều.
4. **Tỉ lệ lỗi và loại lỗi.** 0,12% là bao nhiêu request, status gì? `503`/`504` (quá tải, hết thời gian chờ) khác hẳn `500` (bug).

### 13.2. Hình dạng của quá tải

Chạy stress test tăng dần và vẽ độ trễ theo tải, bạn sẽ thấy hình "đầu gối":

```
 p99
  │                                    ╱
  │                                  ╱
  │                               ╱      ← sau "đầu gối": hàng đợi hình thành,
  │                           ╱             độ trễ tăng vọt, thông lượng đi ngang
  │                      _ ╱
  │_____________________╱               ← trước "đầu gối": tăng tải, độ trễ gần như không đổi
  └──────────────────────────────────────── tải (req/s)
                        ↑ điểm bão hòa
```

Vượt điểm bão hòa, mỗi request mới phải **xếp hàng** chờ một tài nguyên đã dùng hết (CPU, connection database, thread). Thông lượng (request hoàn thành mỗi giây) đi ngang, độ trễ tăng không giới hạn.

### 13.3. Tìm nút cổ chai: nhìn đồng thời phía server

k6 chỉ cho biết **triệu chứng** từ bên ngoài. Muốn tìm **nguyên nhân**, phải nhìn metrics phía server trong cùng khoảng thời gian ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)). Với mỗi tài nguyên, hỏi ba câu (phương pháp **USE** của Brendan Gregg): **U**tilization (đang dùng bao nhiêu phần trăm?), **S**aturation (có hàng đợi không?), **E**rrors (có lỗi không?).

| Triệu chứng ở k6 | Nhìn gì ở server | Thủ phạm hay gặp ở TicketHub |
|---|---|---|
| p99 cao, p50 thấp, chỉ ở hold | Thời gian chờ khóa trong PostgreSQL | Nhiều người tranh cùng hàng ghế A, khóa dòng xếp hàng ([G4.07](../gd4-backend/07-locking-db.md)) |
| Mọi endpoint chậm đều, lỗi timeout | Số connection đang dùng / tối đa, thời gian chờ lấy connection | Connection pool cạn |
| Độ trễ vọt lên đều đặn theo chu kỳ | Thời gian GC pause | Heap quá nhỏ, tạo quá nhiều object |
| Độ trễ tăng dần suốt soak test | Bộ nhớ, số connection mở theo thời gian | Rò rỉ tài nguyên |

### 13.4. Nguyên tắc làm load test nghiêm túc

- **Mỗi lần chỉ đổi một biến.** Tăng pool **và** thêm index cùng lúc thì không biết cái nào có tác dụng.
- **Có baseline.** Lưu kết quả lần chạy chuẩn; mọi thay đổi so với baseline.
- **Môi trường giống production** về cấu hình và **dữ liệu**: database 10 dòng chạy khác hẳn database 10 triệu dòng.
- **Theo dõi cả máy tạo tải.** Máy chạy k6 hết CPU thì chính nó trở thành nút cổ chai.
- **Không load test production** khi chưa thống nhất với đội vận hành, và không bao giờ nhắm vào hệ thống của người khác.

---

## 14. Luyện tập

Viết mọi file vào một thư mục nháp ngoài repo (ví dụ `~/practice/g5-04/`).

### Bài 1: Kịch bản E2E "hold hết hạn" (giấy bút)

Viết kịch bản dạng bảng như mục 2.1 cho luồng: "khách giữ A1, không xác nhận; sau khi hết hạn, ghế A1 trở lại trống, và xác nhận hold cũ bị từ chối". Mỗi bước có cột **mong đợi** và **trạng thái sau bước**. Ghi rõ test điều khiển thời gian bằng cách nào.

<details>
<summary>🔑 Lời giải mẫu</summary>

Giả sử môi trường E2E có endpoint chỉ dành cho test `POST /test/clock/advance?seconds=N` điều khiển `Clock` của server (mục 15.3).

| Bước | Hành động | Mong đợi | Trạng thái sau bước |
|---|---|---|---|
| 0 | Tạo sự kiện 1 × 3 ghế, tên có hậu tố ngẫu nhiên | `201` | A1–A3 `AVAILABLE` |
| 1 | `u1` giữ A1 | `201`, `expiresAt` = now + 10 phút | A1 `HELD`, hold `ACTIVE` |
| 2 | Tua đồng hồ server 599 giây, rồi `GET /seats` | A1 vẫn `HELD` | Không đổi (biên: chưa hết hạn) |
| 3 | Tua thêm 1 giây, rồi `GET /seats` | A1 `AVAILABLE` | Hold `EXPIRED` (hết hạn khi truy cập hoặc do job) |
| 4 | `u1` xác nhận hold cũ | Lỗi với mã `HOLD_EXPIRED` (status cụ thể theo OpenAPI của M3, ví dụ `409`) | Không có booking nào |
| 5 | `u2` giữ A1 | `201` | A1 `HELD` bởi `u2` |

Bước 2–3 kiểm tra đúng **biên** "hết hạn khi now ≥ expiresAt" ([G0.09](../gd0-nen-tang/09-heap.md), quyết định 3). Bước 5 chứng minh ghế thật sự dùng lại được, không chỉ "hiện là trống".

</details>

### Bài 2: Thay đổi nào phá hợp đồng?

Consumer (web UI) có pact cho `GET /events/{id}`: response cần `id` (số nguyên), `name` (chuỗi), `startsAt` (chuỗi), `status` khớp regex `ON_SALE|SOLD_OUT`. Với mỗi thay đổi của provider, pact **xanh** hay **đỏ**? Có thật sự an toàn không?

1. Thêm trường `venueName`.
2. Đổi `id` từ số sang chuỗi `"42"`.
3. Xóa trường `posterUrl` (consumer không khai báo).
4. Thêm giá trị `status` mới: `CANCELLED`.
5. Đổi định dạng `startsAt` từ `2027-03-01T20:00:00+07:00` sang `01/03/2027 20:00`.

<details>
<summary>🔑 Đáp án</summary>

1. Xanh, an toàn.
2. Đỏ (`integerType` không khớp chuỗi). Thay đổi phá vỡ thật.
3. Xanh, an toàn với consumer này (có thể phá consumer khác; broker sẽ báo nếu consumer đó có pact).
4. **Xanh**, vì interaction trong pact chỉ có sự kiện `ON_SALE`; provider phát lại đúng request đó vẫn trả `ON_SALE`. Nhưng **không an toàn thật**: gặp sự kiện bị hủy, web UI nhận `CANCELLED` mà không biết xử lý. Pact chỉ kiểm tra những gì được khai báo. Cách chặn: consumer viết thêm interaction với provider state "event 43 is cancelled", hoặc code consumer xử lý giá trị lạ một cách an toàn.
5. Xanh nếu consumer chỉ khai báo `stringType` cho `startsAt`, nhưng web UI parse ngày sẽ hỏng. Consumer nên dùng matcher định dạng ngày giờ (`PactDslJsonBody` có `datetime(tên, định dạng)`) để pact đỏ khi định dạng đổi.

Bài học: pact chỉ mạnh bằng **độ chính xác của matcher** mà consumer chọn.

</details>

### Bài 3: Tính percentile bằng tay

20 lần đo độ trễ giữ ghế (ms): `12, 15, 11, 14, 300, 13, 16, 12, 18, 14, 15, 13, 950, 17, 12, 14, 16, 13, 15, 14`.

Tính trung bình, p50, p90, p95, p99 (nearest rank). Con số nào bạn đưa vào báo cáo, và bạn kết luận gì?

<details>
<summary>🔑 Đáp án</summary>

Sắp xếp: `11, 12, 12, 12, 13, 13, 13, 14, 14, 14, 14, 15, 15, 15, 16, 16, 17, 18, 300, 950`.

- Trung bình = 1.504 / 20 = **75,2 ms**.
- p50: hạng ⌈0,5 × 20⌉ = 10 → **14 ms**.
- p90: hạng 18 → **18 ms**.
- p95: hạng 19 → **300 ms**.
- p99: hạng ⌈19,8⌉ = 20 → **950 ms**.

Trung bình 75 ms không giống **bất kỳ** request nào: 18 request dưới 20 ms, 2 request rất chậm. Báo cáo p50 và p95/p99 kèm số mẫu. Với chỉ 20 mẫu, p99 chính là giá trị lớn nhất, nên không đáng tin về mặt thống kê; kết luận đúng là "có đuôi chậm, cần chạy với nhiều mẫu hơn và điều tra 2 request chậm".

</details>

### Bài 4: Tự chạy mô phỏng coordinated omission

Chép chương trình dưới đây vào `CoordinatedOmission.java`, chạy `java CoordinatedOmission.java`. Kết quả phải giống mục 10.2. Sau đó: (a) nếu đóng băng 20 giây (giây 30 đến 50) thì mô hình mở cho p99 xấp xỉ bao nhiêu? Đoán trước, rồi sửa hằng số và chạy để kiểm tra. (b) Vì sao `max` của hai mô hình bằng nhau mà p99 khác xa?

```java
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** So sánh mô hình đóng và mô hình mở khi server "đóng băng" 10 giây. */
public class CoordinatedOmission {

  static final long INTERVAL_MS = 10; // mục tiêu 100 request/giây
  static final long DURATION_MS = 60_000; // chạy 60 giây
  static final long FREEZE_START = 30_000; // server đứng hình từ giây 30...
  static final long FREEZE_END = 40_000; // ...đến giây 40

  /** Thời gian phục vụ một request gửi lúc t (ms): bình thường 5 ms, gặp đóng băng thì chờ. */
  static long latencyAt(long t) {
    boolean frozen = t >= FREEZE_START && t < FREEZE_END;
    return frozen ? (FREEZE_END - t) + 5 : 5;
  }

  public static void main(String[] args) {
    // Mô hình ĐÓNG: 1 người dùng ảo, phải nhận response xong mới gửi request kế tiếp.
    List<Long> closed = new ArrayList<>();
    long t = 0;
    while (t < DURATION_MS) {
      long latency = latencyAt(t);
      closed.add(latency);
      t = Math.max(t + INTERVAL_MS, t + latency);
    }

    // Mô hình MỞ: cứ 10 ms có một khách mới đến, bất kể server đang nhanh hay chậm.
    List<Long> open = new ArrayList<>();
    for (long s = 0; s < DURATION_MS; s += INTERVAL_MS) {
      open.add(latencyAt(s));
    }

    print("Đóng", closed);
    print("Mở  ", open);
  }

  static void print(String name, List<Long> values) {
    List<Long> sorted = new ArrayList<>(values);
    Collections.sort(sorted);
    double avg = sorted.stream().mapToLong(Long::longValue).average().orElse(0);
    System.out.printf(
        "%s: %5d request | avg=%7.1f ms | p50=%5d | p95=%5d | p99=%5d | max=%5d%n",
        name, sorted.size(), avg, pct(sorted, 50), pct(sorted, 95), pct(sorted, 99),
        sorted.get(sorted.size() - 1));
  }

  /** Percentile kiểu "nearest rank": phần tử thứ ceil(p/100 × n) trong dãy đã sắp xếp. */
  static long pct(List<Long> sorted, double p) {
    int rank = (int) Math.ceil(p / 100.0 * sorted.size());
    return sorted.get(Math.max(rank, 1) - 1);
  }
}
```

(Nếu console Windows hiện sai dấu tiếng Việt, chạy `java -Dstdout.encoding=UTF-8 CoordinatedOmission.java`.)

<details>
<summary>🔑 Đáp án</summary>

(a) Đóng băng 20 giây → 2.000 trong 6.000 request bị chậm, trải đều từ 20 s xuống gần 0. p99 là nhóm 60 request chậm nhất, tức khoảng 20 − 0,6 = **19,4 s**. Chạy thật ra `p99=19405`. Mô hình đóng vẫn báo p99 = 5 ms, vì nó vẫn chỉ ghi **một** mẫu chậm (tổng 4.001 mẫu; 1 mẫu chậm vẫn dưới 1%).

(b) `max` chỉ là **một** mẫu xấu nhất. Cả hai mô hình đều có đúng một request chờ trọn thời gian đóng băng. Khác biệt nằm ở **bao nhiêu** request bị ảnh hưởng: 1 so với 1.000. Vì vậy max một mình không đủ, và percentile chỉ đúng khi tập mẫu đúng.

</details>

### Bài 5: Chạy kịch bản k6 với một server giả (cần cài k6)

Cài k6 theo hướng dẫn chính thức ([grafana.com/docs/k6](https://grafana.com/docs/k6/latest/set-up/install-k6/)). Chép server giả dưới đây vào `FakeHoldServer.java`. Nó mô phỏng API giữ ghế: mỗi ghế chỉ **một** người giữ được, xác nhận là idempotent, có `GET /stats` và `POST /admin/freeze?seconds=N` để giả lập server đứng hình.

```java
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server giả lập API giữ ghế của TicketHub, CHỈ để tập k6.
 *
 * <p>Chạy: {@code java FakeHoldServer.java 20 8080} (độ trễ giả lập mỗi request tính bằng ms, cổng).
 */
public class FakeHoldServer {

  private static final Pattern SEAT = Pattern.compile("\"seats\"[^\"]*\"([A-Z][1-9][0-9]?)\"");
  private static final Pattern CONFIRM = Pattern.compile("/holds/(h-[0-9]+)/confirm");

  private static final Map<String, String> holdBySeat = new HashMap<>(); // ghế -> holdId
  private static final Map<String, Boolean> confirmed = new HashMap<>(); // holdId -> đã xác nhận?
  private static final AtomicInteger nextId = new AtomicInteger();
  private static volatile long freezeUntil = 0;
  private static long latencyMs;

  public static void main(String[] args) throws IOException {
    latencyMs = args.length > 0 ? Long.parseLong(args[0]) : 20;
    int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
    HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.createContext("/events/42/holds", FakeHoldServer::hold);
    server.createContext("/holds/", FakeHoldServer::confirm);
    server.createContext("/stats", FakeHoldServer::stats);
    server.createContext("/admin/freeze", FakeHoldServer::freeze);
    server.start();
    System.out.printf("FakeHoldServer: http://localhost:%d, độ trễ %d ms%n", port, latencyMs);
  }

  private static void hold(HttpExchange ex) throws IOException {
    simulateWork();
    String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    Matcher m = SEAT.matcher(body);
    if (!m.find()) {
      reply(ex, 400, "{\"error\":\"INVALID_INPUT\"}");
      return;
    }
    String seat = m.group(1);
    String holdId = null;
    synchronized (holdBySeat) { // check-then-act nằm trọn trong một khóa
      if (!holdBySeat.containsKey(seat)) {
        holdId = "h-" + nextId.incrementAndGet();
        holdBySeat.put(seat, holdId);
        confirmed.put(holdId, false);
      }
    }
    if (holdId == null) {
      reply(ex, 409, "{\"error\":\"SEAT_NOT_AVAILABLE\",\"seat\":\"" + seat + "\"}");
    } else {
      reply(ex, 201, "{\"holdId\":\"" + holdId + "\",\"seat\":\"" + seat + "\"}");
    }
  }

  private static void confirm(HttpExchange ex) throws IOException {
    simulateWork();
    Matcher m = CONFIRM.matcher(ex.getRequestURI().getPath());
    boolean found;
    synchronized (holdBySeat) {
      found = m.matches() && confirmed.containsKey(m.group(1));
      if (found) {
        confirmed.put(m.group(1), true); // xác nhận lần hai vẫn 201: idempotent
      }
    }
    if (found) {
      reply(ex, 201, "{\"bookingId\":\"b-" + m.group(1).substring(2) + "\"}");
    } else {
      reply(ex, 404, "{\"error\":\"HOLD_NOT_FOUND\"}");
    }
  }

  private static void stats(HttpExchange ex) throws IOException {
    String json;
    synchronized (holdBySeat) {
      long bookings = confirmed.values().stream().filter(b -> b).count();
      json = "{\"takenSeats\":" + holdBySeat.size() + ",\"bookings\":" + bookings + "}";
    }
    reply(ex, 200, json);
  }

  /** POST /admin/freeze?seconds=10 : mọi request đến trong khoảng này phải chờ tới khi hết. */
  private static void freeze(HttpExchange ex) throws IOException {
    String query = ex.getRequestURI().getQuery();
    long seconds = query == null ? 10 : Long.parseLong(query.replace("seconds=", ""));
    freezeUntil = System.currentTimeMillis() + seconds * 1000;
    reply(ex, 200, "{\"frozenSeconds\":" + seconds + "}");
  }

  private static void simulateWork() {
    try {
      long frozen = Math.max(freezeUntil - System.currentTimeMillis(), 0);
      Thread.sleep(frozen + latencyMs);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static void reply(HttpExchange ex, int status, String json) throws IOException {
    byte[] body = json.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().add("Content-Type", "application/json");
    ex.sendResponseHeaders(status, body.length);
    ex.getResponseBody().write(body);
    ex.close();
  }
}
```

Các bước:

1. Terminal 1: `java FakeHoldServer.java 20 8080` (cổng 8080 bận thì đổi số khác, và đổi `BASE` theo).
2. Kiểm tra nhanh bằng curl. Kết quả mong đợi:
   ```
   curl -X POST localhost:8080/events/42/holds -d '{"seats":["C7"]}'   → {"holdId":"h-1","seat":"C7"}  (201)
   curl -X POST localhost:8080/events/42/holds -d '{"seats":["C7"]}'   → {"error":"SEAT_NOT_AVAILABLE","seat":"C7"}  (409)
   curl -X POST localhost:8080/holds/h-1/confirm                        → {"bookingId":"b-1"}  (201)
   curl localhost:8080/stats                                            → {"takenSeats":1,"bookings":1}
   ```
3. Khởi động lại server (để xóa dữ liệu), rồi Terminal 2: `k6 run -e BASE=http://localhost:8080 flash-sale.js` (kịch bản ở mục 12).
4. Đọc bản tổng kết theo thứ tự ở mục 13.1, và đối chiếu dòng log của `teardown`.
5. Thí nghiệm: chạy lại, và khoảng giây thứ 20 gõ ở Terminal 3 `curl -X POST "localhost:8080/admin/freeze?seconds=5"`. Quan sát threshold nào đổ, và `dropped_iterations`.

**Kết quả mong đợi để tự đối chiếu** (số cụ thể tùy máy):

- `takenSeats` ≤ 600 và bằng `holds_ok`; `bookings` bằng `confirms_ok`.
- `holds_conflict` rất lớn (hàng chục nghìn): 600 ghế hết trong vài giây đầu.
- `http_req_failed` gần 0% nhờ khai báo 409 là hợp lệ.
- Ở bước 5: p99 của hold vọt lên cỡ vài giây, threshold `p(99)<300` ✗; nếu `maxVUs` không đủ, `dropped_iterations` > 0 vì VU bị kẹt chờ server.

<details>
<summary>💡 Gợi ý nếu kết quả lạ</summary>

- `dropped_iterations` > 0 ngay cả khi không đóng băng: máy bạn không đủ sức vừa tạo 1.000 lượt/giây vừa chạy server. Giảm `target` xuống 300 trong `stages`; đó vẫn là bài tập hợp lệ.
- `takenSeats` > `holds_ok`: có request giữ ghế thành công ở server nhưng k6 không nhận được response (hết thời gian chờ). Đây chính là tình huống client thật sẽ thử lại, và là lý do cần idempotency.
- Muốn tận mắt thấy "giữ trùng": bỏ `synchronized (holdBySeat)` trong `hold` (nhiều thread cùng sửa một `HashMap` không khóa), chạy lại và so `takenSeats` với `holds_ok`. Đây là race condition của CONC-01, nhìn từ góc load test.

</details>

### Bài 6: Little's law

Kịch bản mục 12 ở đỉnh 1.000 lượt/giây. Giả sử 600 lượt đầu giữ được ghế, mỗi lượt đó chiếm VU trung bình 0,05 s (hold) + 3,5 s (sleep) + 0,05 s (confirm); các lượt còn lại chỉ tốn 0,05 s. Lúc đỉnh cần khoảng bao nhiêu VU? `preAllocatedVUs: 200` có đủ không?

<details>
<summary>🔑 Đáp án</summary>

Lượt bị 409: λ ≈ 1.000/giây, W = 0,05 s → L ≈ 50 VU. Lượt giữ được ghế: 600 lượt bắt đầu dồn trong vài giây đầu, mỗi lượt chiếm VU 3,6 s → lúc đỉnh có thể tới khoảng **600 VU** bận cùng lúc. Tổng khoảng 650 VU. `preAllocatedVUs: 200` không đủ, nhưng `maxVUs: 2000` cho phép k6 tạo thêm VU khi cần. Tạo VU giữa chừng tốn thời gian, nên với spike test hãy đặt `preAllocatedVUs` sát mức ước lượng (ví dụ 700) để tránh `dropped_iterations` đúng lúc quan trọng nhất.

</details>

---

## 15. Áp dụng vào TicketHub

### 15.1. Bản đồ theo mốc

| Mốc | Việc | Chạy khi nào |
|---|---|---|
| M3 | Viết OpenAPI; CI so đặc tả với bản trên `main` để phát hiện thay đổi phá vỡ | Mỗi PR |
| M4 | 3 E2E qua API (mua vé, hold hết hạn, hủy vé) với Testcontainers | Mỗi PR (đủ nhanh vì chỉ 3 test) |
| M5 | Smoke test sau mỗi lần deploy staging | Sau deploy |
| M8 | Pact giữa Booking và Payment service; k6 flash sale; so sánh trước/sau khi thêm cache Redis | Pact: mỗi PR của cả hai bên. k6: hằng đêm và trước mỗi bản phát hành |

### 15.2. Quyết định 1: E2E nằm ở đâu?

| Phương án | Ưu | Nhược |
|---|---|---|
| Chung với unit test, chạy ở phase `test` | Đơn giản | Làm chậm vòng phản hồi của unit test |
| **Đặt hậu tố `*E2E`/`*IT`, chạy bằng plugin Failsafe ở phase `integration-test`** | Unit test vẫn chạy nhanh ở `test`; E2E chạy sau khi đóng gói | Thêm cấu hình Maven |
| Repo riêng cho E2E | Độc lập hoàn toàn | Lệch phiên bản giữa test và code |

Gợi ý: phương án 2. Maven Failsafe plugin thiết kế đúng cho việc này: chạy test cần ứng dụng đã đóng gói, vẫn chạy bước dọn dẹp (`post-integration-test`) dù test đỏ, rồi mới đánh trượt build ở goal `verify` ([G1.04](../gd1-cong-cu/04-maven.md)).

### 15.3. Quyết định 2: E2E điều khiển thời gian của server thế nào?

| Phương án | Ưu | Nhược |
|---|---|---|
| Cấu hình TTL rất ngắn ở môi trường test (ví dụ 2 giây) rồi chờ thật | Không cần code đặc biệt | Test vẫn chờ thật; không kiểm tra được biên 599 s / 600 s; dễ flaky |
| **`Clock` điều khiển được, chỉ bật ở profile `e2e`, kèm endpoint `POST /test/clock/advance`** | Nhanh, kiểm tra đúng biên, tận dụng `Clock` đã inject từ M0 | Phải chắc chắn endpoint này **không bao giờ** có ở production (bật theo profile, có test kiểm tra điều đó) |
| Gọi thẳng `expireHolds` | Nhanh | Không còn là E2E |

Gợi ý: phương án 2, ghi vào ADR cùng biện pháp bảo vệ.

### 15.4. Quyết định 3: mục tiêu load test lấy từ đâu?

Đừng tự đặt "p99 < 300 ms" cho đẹp. Mục tiêu đến từ **NFR** (M1) và sau này từ **SLO** ([G7.04](../gd7-giam-sat/04-slo.md)). Threshold trong k6 phải khớp từng chữ với NFR, để "load test xanh" nghĩa đúng là "đạt yêu cầu".

### 15.5. Danh sách test cần viết ở M4 và M8

| # | Loại | Test |
|---|---|---|
| 1 | E2E | Mua vé thành công, gồm bước all-or-nothing và xác nhận lặp lại (mục 2.1) |
| 2 | E2E | Hold hết hạn đúng biên, xác nhận hold cũ bị từ chối, ghế dùng lại được (bài 1) |
| 3 | E2E | Hủy vé trả ghế về trống |
| 4 | Contract | Booking → Payment: thu tiền thành công, thu tiền bị từ chối (`DECLINED`) |
| 5 | Contract | Payment báo lỗi tạm thời thì Booking xử lý thế nào (provider state "gateway unavailable") |
| 6 | Load | Flash sale 1.000 lượt/giây, ngưỡng theo NFR, `dropped_iterations` = 0 |
| 7 | Load | Kiểm tra bất biến sau test: 0 ghế bán trùng, số booking khớp |
| 8 | Soak | 300 lượt/giây trong 2 giờ: bộ nhớ và số connection không tăng dần |

### 15.6. Ghi chú cho báo cáo load test (M8)

```markdown
### Load test: flash sale Rock Night (k6, ramping-arrival-rate)
- Môi trường: staging, 2 instance app, PostgreSQL, dữ liệu 100 sự kiện × 600 ghế.
- Tải: 0 → 1.000 lượt/giây trong 10 s, giữ 50 s. dropped_iterations = 0.
- Kết quả: hold p95 = 87 ms, p99 = 412 ms (✗ mục tiêu 300 ms); lỗi 0,12% (504).
- Bất biến: 0 ghế bán trùng; 600 booking = confirms_ok.
- Nút cổ chai: chờ khóa dòng ở hàng A (pg_stat_activity: phần lớn session đang chờ lock).
- Thay đổi đề xuất: ... (chỉ một thay đổi), so với baseline commit abc123.
```

---

## 16. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Hàng trăm E2E trình duyệt cho mọi trường hợp biên | Chậm, flaky (0,99⁵⁰ ≈ 60%), chỉ chỗ hỏng mơ hồ | E2E cho 3–10 luồng quan trọng; biên xuống unit test |
| `sleep(2000)` để chờ việc bất đồng bộ | Lúc thiếu (flaky), lúc thừa (chậm) | Chờ theo điều kiện, có thời gian tối đa |
| E2E dùng chung dữ liệu có sẵn | Test ảnh hưởng nhau, phụ thuộc thứ tự | Mỗi test tự tạo dữ liệu với mã ngẫu nhiên |
| Bật `retries` rồi quên | Che test flaky, che cả bug thật xảy ra thỉnh thoảng (race condition) | Theo dõi danh sách test flaky và sửa tận gốc |
| Pact dùng giá trị cố định cho mọi trường | Provider sinh mã khác là đỏ oan | Matcher theo kiểu; giá trị cố định chỉ cho trường consumer thật sự phụ thuộc |
| Pact kiểm tra quy tắc nghiệp vụ | Biến pact thành E2E chậm, dễ gãy | Pact kiểm tra hình dạng; nghiệp vụ kiểm ở provider |
| Dựng Pact cho các module trong cùng monolith | Trình biên dịch đã kiểm tra hợp đồng | Chỉ dùng khi hai bên deploy độc lập |
| Báo cáo độ trễ trung bình | Che đuôi chậm (mục 9.1) | p50, p95, p99 kèm số mẫu và mức tải |
| Lấy trung bình p99 của nhiều server | Sai về toán | Gộp histogram rồi tính lại |
| Dùng `constant-vus` để mô phỏng flash sale | Coordinated omission: đo thiếu đúng lúc chậm nhất | `ramping-arrival-rate`, kiểm tra `dropped_iterations` |
| Coi 409 là lỗi trong load test | `http_req_failed` vô nghĩa | `http.setResponseCallback(http.expectedStatuses(...))` |
| Chỉ đo tốc độ, quên kiểm tra tính đúng | Nhanh mà bán trùng là vô dụng | Kiểm tra bất biến sau mỗi lần chạy |
| Chạy k6 trên laptop yếu rồi kết luận "server chậm" | Máy tạo tải mới là nút cổ chai | Theo dõi CPU máy tạo tải; dùng máy đủ mạnh |
| Đổi nhiều thứ giữa hai lần chạy | Không biết thay đổi nào có tác dụng | Một biến mỗi lần, so với baseline |

---

## 17. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Kim tự tháp test khuyên ít E2E. Vậy tại sao vẫn cần E2E?</summary>

Vì có loại lỗi chỉ xuất hiện khi **mọi thứ ghép lại**: cấu hình lệch giữa các thành phần (đơn vị TTL giây/phút), thứ tự khởi động, mapping giữa các tầng, bảo mật (CORS, cookie), giao diện gọi sai endpoint. Unit và integration test được viết với giả định của từng phần, nên không thấy được giả định **lệch nhau** giữa các phần. Cách dùng đúng: ít E2E, chọn đúng luồng mất tiền nếu hỏng, viết chống flaky (chờ theo điều kiện, dữ liệu riêng), và đẩy mọi trường hợp biên xuống tầng dưới.

</details>

<details>
<summary><b>Q2.</b> Giải thích consumer-driven contract testing. Nó khác E2E giữa hai service thế nào?</summary>

Consumer viết test mô tả những request nó gửi và phần response nó **thật sự dùng**; test chạy với một provider giả do Pact dựng, và sinh ra file pact. Provider tải pact về và **phát lại** các request đó vào chính nó, so response theo luật so khớp. Broker lưu pact và kết quả theo phiên bản, trả lời "phiên bản này deploy được chưa" (`can-i-deploy`).

Khác E2E: mỗi bên kiểm tra **độc lập**, không cần dựng cả hai cùng lúc; nhanh gần như unit test; khi đỏ thì chỉ đích danh consumer, interaction và trường bị vỡ; chạy được **trước** khi deploy. Nhưng pact không kiểm tra nghiệp vụ, và chỉ chặt bằng matcher mà consumer viết.

</details>

<details>
<summary><b>Q3.</b> Vì sao p99 quan trọng hơn trung bình? Coordinated omission là gì?</summary>

Trung bình trộn nhanh và chậm thành một số không đại diện cho ai; đuôi chậm bị che. Một trang gọi nhiều request thì đuôi của từng request thành trải nghiệm phổ biến (10 request, mỗi cái 2% chậm → 18% lượt xem trang bị chậm).

Coordinated omission: công cụ đo theo mô hình đóng chờ response rồi mới gửi tiếp, nên khi server chậm, nó gửi ít đi và **bỏ sót** chính những request lẽ ra đã đến trong lúc chậm. Ví dụ: server đứng 10 giây, mô hình đóng ghi 1 mẫu chậm thay vì 1.000, p99 báo 5 ms thay vì 9,4 giây. Cách tránh: mô hình mở (arrival rate), và kiểm tra công cụ có sinh đủ tải không (`dropped_iterations`).

</details>

<details>
<summary><b>Q4.</b> Bạn được giao load test tính năng mở bán vé. Bạn làm những bước nào?</summary>

1. Lấy mục tiêu đo được từ NFR/SLO (tải đỉnh, p95/p99, tỉ lệ lỗi).
2. Mô hình hóa hành vi: tỉ lệ xem/giữ/xác nhận, ghế nóng, thời gian suy nghĩ; dùng mô hình mở với spike đúng như lúc mở bán.
3. Chuẩn bị môi trường giống production (cấu hình, dữ liệu đủ lớn), và quan sát được server (metrics, tracing).
4. Chạy baseline; đặt threshold trong script để có pass/fail tự động.
5. Đọc kết quả: tải có đạt không (`dropped_iterations`), threshold, đuôi độ trễ, loại lỗi; tìm nút cổ chai bằng USE trên từng tài nguyên.
6. Kiểm tra **tính đúng** sau test: không bán trùng ghế.
7. Đổi một biến mỗi lần, so với baseline; viết báo cáo có số liệu.

</details>

<details>
<summary><b>Q5.</b> Làm sao giảm flaky cho bộ E2E?</summary>

Phân loại theo nguồn: (1) timing → chờ theo điều kiện, không `sleep`; (2) dữ liệu dùng chung → mỗi test tự tạo dữ liệu với mã ngẫu nhiên; (3) phụ thuộc thứ tự → test độc lập; (4) thời gian thực → điều khiển đồng hồ server ở môi trường test; (5) dịch vụ ngoài → thay bằng bản giả cục bộ, còn tính tương thích thì để contract test lo. Thêm: ghi trace khi đỏ, theo dõi danh sách test flaky, cách ly (quarantine) test flaky có thời hạn để sửa, không để retries che mãi.

</details>

---

## 18. Ôn tập

### 18.1. Tóm tắt

- **E2E**: chạy cả hệ thống từ bên ngoài. Ít (3–10 luồng mất tiền nếu hỏng), chống flaky bằng chờ theo điều kiện, dữ liệu riêng, đồng hồ điều khiển được. Smoke test là E2E rút gọn sau deploy.
- **Playwright**: điều khiển trình duyệt thật; auto-wait và web-first assertion thay cho `sleep`; tìm phần tử theo vai trò.
- **Contract test (Pact)**: consumer sinh pact từ test với provider giả → broker → provider phát lại và so theo matcher → `can-i-deploy`. Chỉ đáng dùng khi hai bên deploy độc lập.
- **Load test**: load, stress, spike, soak. Dùng **mô hình mở** để tránh coordinated omission; đủ VU theo định luật Little; `dropped_iterations` phải bằng 0.
- **Đọc kết quả**: p50/p95/p99 kèm số mẫu, không dùng trung bình, không lấy trung bình các p99. Threshold biến kết quả thành pass/fail (k6 thoát mã 99).
- **Đúng trước, nhanh sau**: luôn kiểm tra bất biến "không bán trùng" sau load test.

### 18.2. Flashcard

| Hỏi | Đáp |
|---|---|
| 50 E2E, mỗi cái flaky 1%: xác suất cả bộ xanh? | 0,99⁵⁰ ≈ 60,5% |
| Playwright chống timing flaky bằng gì? | Auto-wait trước thao tác, và web-first assertion thử lại tới khi đúng |
| Consumer-driven nghĩa là gì? | Consumer khai báo chỉ những gì nó dùng; provider tự do đổi phần còn lại |
| Provider thêm trường mới có phá pact không? | Không, trường thừa được phép |
| Lệnh nào chặn deploy khi hợp đồng chưa được kiểm chứng? | `pact-broker can-i-deploy` |
| p99 là gì? | Giá trị mà 99% request nhanh hơn hoặc bằng |
| Coordinated omission là gì? | Công cụ đo chậm lại theo server, bỏ sót request lẽ ra đã đến lúc server chậm |
| Executor k6 cho flash sale? | `ramping-arrival-rate` (mô hình mở) |
| Định luật Little? | L = λ × W |
| k6 thoát mã gì khi threshold không đạt? | 99 |
| Vì sao khai báo 409 là "expected" trong k6? | Hết ghế mà trả 409 là hành vi đúng, không phải lỗi |

### 18.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn không làm phần mềm: **"Tại sao đo tốc độ bán vé bằng cách cho 1 người bấm liên tục lại cho kết quả đẹp giả, còn cho 1.000 người đến đúng giờ thì ra sự thật?"** Nếu bạn kể được chuyện "server đứng 10 giây, một người chỉ ghi được một lần chờ, còn 1.000 người thì ghi được 1.000 lần chờ", bạn đã hiểu phần khó nhất của bài.

### 18.4. Luyện thêm

- Làm theo hướng dẫn bắt đầu của k6 ([grafana.com/docs/k6](https://grafana.com/docs/k6/latest/)), rồi chạy kịch bản của mình với `FakeHoldServer` ở bài 5.
- Đọc "5 minute getting started guide" trên [docs.pact.io](https://docs.pact.io/5-minute-getting-started-guide) để thấy toàn bộ luồng Pact.
- Làm phần "Getting started" của [playwright.dev](https://playwright.dev/docs/intro), viết 1 test cho một trang web tự dựng.

## Đọc thêm

- Tài liệu k6: [grafana.com/docs/k6](https://grafana.com/docs/k6/latest/) — các mục về scenarios/executors (mô hình mở và đóng), thresholds, metrics.
- Tài liệu Pact: [docs.pact.io](https://docs.pact.io/) — các trang về Pact Broker và `can-i-deploy`.
- Tài liệu Playwright: [playwright.dev](https://playwright.dev/) — các mục "Auto-waiting", "Locators", "Best Practices".
- Martin Fowler, bài "ContractTest"; Ian Robinson, "Consumer-Driven Contracts: A Service Evolution Pattern" (đều trên martinfowler.com).
- Gil Tene, bài nói "How NOT to Measure Latency": nguồn gốc khái niệm coordinated omission.
- Sam Newman, *Building Microservices* (2nd ed.), chương về testing: vị trí của E2E và contract test giữa các service.
- Brendan Gregg, "The USE Method" (brendangregg.com): phương pháp tìm nút cổ chai ở mục 13.3.
