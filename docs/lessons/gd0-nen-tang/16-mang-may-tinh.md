# G0.16 — Mạng máy tính: TCP/IP, HTTP, HTTPS/TLS, DNS, WebSocket

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3 trở đi) |
| **Thời lượng** | Đọc 90–120 phút · Luyện tập 2–3 giờ (chạy lệnh và code nhỏ trên máy) |
| **Cần biết trước** | [G0.14 Hệ điều hành](14-he-dieu-hanh.md) (process, file descriptor, socket) · biết chạy `java File.java` |
| **Dùng cho** | **M3** REST API · M5 Docker (port, mạng container) · M7 HTTPS, header bảo mật · M8 cập nhật sơ đồ ghế theo thời gian thực |
| **Roadmap** | GĐ0 — Mạng: mô hình TCP/IP, HTTP/1.1 vs HTTP/2, HTTPS/TLS, DNS, WebSocket |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Vẽ** đường đi của một request qua các tầng (ứng dụng, giao vận, mạng, liên kết), và chỉ ra mỗi tầng thêm gì vào "kiện hàng".
2. **Mô phỏng** quá trình phân giải DNS từng bước (root → `.com` → máy chủ của tên miền), và tự chạy lại được bằng `nslookup`.
3. **Giải thích** bắt tay 3 bước của TCP với số thứ tự cụ thể, và **vì sao** không thể là 2 bước.
4. **Đọc và tự viết** một HTTP/1.1 request thô, gửi nó bằng một TCP socket trong Java.
5. **So sánh** HTTP/1.1 với HTTP/2 (multiplexing, header nén) và nói được vấn đề HTTP/2 vẫn còn.
6. **Giải thích** TLS handshake ở mức trực giác: chứng chỉ để làm gì, khóa phiên được thỏa thuận ra sao, và **đọc được** lỗi `PKIX path building failed` của Java.
7. **Kể lại** đầy đủ "gõ URL rồi Enter thì chuyện gì xảy ra" với API TicketHub ở M3, kèm ước lượng thời gian từng bước.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Các tầng (gửi bưu kiện) ──► 3. IP, port, socket
                                                       │
 6. HTTP/1.1 ◄── 5. DNS ◄────────── 4. TCP: bắt tay, mất gói, đóng kết nối
     │
     ▼
 7. HTTP/2 ──► 8. TLS/HTTPS ──► 9. WebSocket ──► 10. Gõ URL: cả hành trình
                                                       │
 15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm ◄── 12. Áp dụng ◄── 11. Luyện tập
```

---

## 1. Bài toán: từ "gọi hàm" sang "gọi qua mạng"

### 1.1. Tình huống

Ở M0, TicketHub là một CLI. Khi bạn gõ `seat hold 42 A1 A2`, chương trình gọi `event.hold(...)` **trong cùng một process**. Lời gọi hàm mất cỡ vài nano giây, không bao giờ "mất giữa đường", và nếu lỗi thì bạn có ngay stack trace.

Đến M3, TicketHub thành một **web API**. Tối 01/03/2027, Lan ngồi ở Đà Nẵng, mở app trên điện thoại, bấm "Giữ ghế A1". Lời gọi `hold` giờ phải:

- tìm ra **máy chủ** của TicketHub nằm ở đâu trên Internet,
- **mở kết nối** tới máy đó qua Wi-Fi, cáp quang, vài chục router,
- **mã hóa** để người ngồi cùng quán cà phê không đọc được,
- gửi **yêu cầu** theo một định dạng hai bên cùng hiểu,
- chờ **phản hồi** quay về theo đường ngược lại.

Mỗi bước có thể hỏng theo một cách riêng, và người dùng chỉ thấy một câu: *"không vào được"*.

| Người dùng thấy | Lỗi thật sự nằm ở | Bài này, mục |
|---|---|---|
| "Không tìm thấy máy chủ" | DNS không phân giải được tên | 5 |
| Vòng xoay mãi rồi "hết thời gian chờ" | Không mở được kết nối TCP (firewall, server sập) | 4 |
| "Kết nối của bạn không riêng tư" | Chứng chỉ TLS sai, hết hạn, hoặc bị chặn giữa đường | 8 |
| "Ghế đã có người giữ" | App chạy đúng, trả `409 Conflict` | 6 |

Kỹ sư backend phải **khoanh vùng được tầng nào hỏng**. Đó là mục đích của bài này.

### 1.2. Cách nghĩ ngây thơ: "gọi qua mạng cũng như gọi hàm"

Nghĩ như vậy thì code sẽ hỏng ở ba chỗ:

1. **Độ trễ không bằng 0.** Ánh sáng trong cáp quang đi khoảng 200.000 km/s, nên mỗi 1.000 km cáp tốn **tối thiểu 5 ms một chiều**, chưa kể thời gian router xử lý. Một vòng đi-về (gọi là **RTT**, round-trip time) giữa hai thành phố xa nhau thường vài chục ms. So với vài nano giây của lời gọi hàm, chậm hơn khoảng **10 triệu lần**. Một màn hình gọi 20 request nối tiếp nhau là người dùng chờ cả giây.
2. **Mạng không đáng tin.** Gói tin có thể mất, đến sai thứ tự, đến hai lần. Request có thể **đã tới server và đã chạy**, nhưng phản hồi bị mất. Client không biết nên thử lại hay không (đây là lý do của idempotency, [G4.12](../gd4-backend/12-idempotency-retry.md)).
3. **Có người khác trên đường truyền.** Wi-Fi quán cà phê, nhà mạng, router trung gian đều có thể đọc hoặc sửa dữ liệu nếu không mã hóa.

Danh sách này có tên trong nghề: **"8 ngộ nhận về hệ thống phân tán"** (fallacies of distributed computing, do Peter Deutsch và đồng nghiệp ở Sun đúc kết), mở đầu bằng "mạng đáng tin cậy" và "độ trễ bằng 0".

> 💬 **Nói thật:** ở M0 bạn chưa đụng tới mạng. Ta học bây giờ vì (1) roadmap GĐ0 yêu cầu, (2) M3 sẽ đến nhanh hơn bạn nghĩ, và (3) câu "gõ URL thì chuyện gì xảy ra" là câu phỏng vấn gần như chắc chắn gặp.

---

## 2. Các tầng: gửi một bưu kiện

### 2.1. Ví dụ đời thường

Bạn ở Hà Nội gửi một **bộ hồ sơ dày 3.000 trang** cho bạn ở TP.HCM. Bưu cục chỉ nhận hộp tối đa 1.000 trang.

1. **Nội dung**: bạn viết hồ sơ bằng tiếng Việt, theo mẫu mà người nhận hiểu được.
2. **Đóng hộp và đánh số**: chia thành 3 hộp, ghi "hộp 1/3, 2/3, 3/3", ghi "giao cho **phòng 443**" trong tòa nhà người nhận. Dịch vụ chuyển phát bảo đảm: hộp nào mất thì gửi lại, người nhận xếp lại đúng thứ tự.
3. **Dán nhãn địa chỉ**: địa chỉ tòa nhà người gửi và người nhận. Nhãn này **giữ nguyên** suốt hành trình.
4. **Xe chở**: xe máy từ nhà bạn ra bưu cục quận, xe tải ra Bắc Ninh, máy bay vào TP.HCM, xe máy tới tòa nhà. **Mỗi chặng một phương tiện khác**, mỗi chặng chỉ cần biết "chặng kế tiếp là đâu".

Đó chính là bốn tầng của mô hình **TCP/IP**:

| Tầng | Giao thức ví dụ | Trong ví dụ bưu kiện | Đơn vị dữ liệu | Địa chỉ dùng ở tầng này |
|---|---|---|---|---|
| 4. Ứng dụng (application) | HTTP, DNS, TLS, WebSocket | Nội dung hồ sơ, viết theo mẫu chung | message | tên miền, URL |
| 3. Giao vận (transport) | TCP, UDP | Chia hộp, đánh số, gửi lại hộp mất, số phòng | segment (TCP) | **port** |
| 2. Mạng (network / internet) | IP (IPv4, IPv6) | Nhãn địa chỉ tòa nhà, giữ nguyên cả hành trình | packet | **địa chỉ IP** |
| 1. Liên kết (link) | Ethernet, Wi-Fi, 4G | Xe chở từng chặng | frame | địa chỉ MAC (card mạng) |

**Mô hình OSI 7 tầng** bạn hay đọc trong sách chia nhỏ hơn: tầng 1–2 của OSI (vật lý, liên kết dữ liệu) ứng với tầng liên kết ở trên; tầng 3 và 4 khớp với mạng và giao vận; tầng 5–7 (phiên, trình bày, ứng dụng) gộp vào tầng ứng dụng. Phỏng vấn hay nói "lỗi ở tầng 4" (tức TCP) hoặc "load balancer tầng 7" (tức hiểu HTTP). Nhớ hai con số này là đủ.

### 2.2. Đóng gói lồng nhau (encapsulation)

Mỗi tầng **bọc** dữ liệu của tầng trên bằng một header của mình, như bỏ hộp vào thùng rồi dán nhãn:

```
Tầng ứng dụng:                                    [ HTTP: POST /events/42/holds ... {"seats":["A1"]} ]
Tầng giao vận:                    [ TCP header ][            dữ liệu của tầng trên                  ]
                                  port nguồn/đích, số thứ tự, ACK      (20 byte trở lên)
Tầng mạng:          [ IP header ][ TCP header ][            dữ liệu                                ]
                    IP nguồn/đích, TTL           (IPv4: 20 byte trở lên)
Tầng liên kết: [Eth][ IP header ][ TCP header ][            dữ liệu                                ][FCS]
               MAC nguồn/đích (14 byte)                                                   (4 byte kiểm lỗi)
```

Phía nhận làm ngược lại: tầng liên kết bóc frame, đưa packet lên tầng mạng; tầng mạng bóc header IP, đưa segment lên TCP; TCP xếp lại thứ tự, đưa dòng byte liền mạch lên HTTP.

**Con số đáng nhớ:** Ethernet thường cho phép mỗi frame chở tối đa **1.500 byte** (gọi là MTU). Trừ 20 byte header IPv4 và 20 byte header TCP, mỗi segment chở được tối đa **1.460 byte** dữ liệu. Một response JSON 100 KB vì vậy bị cắt thành khoảng 70 segment.

### 2.3. Đi qua router: cái gì giữ nguyên, cái gì đổi

```
Điện thoại Lan ──Wi-Fi──► Router nhà ──cáp──► Router nhà mạng ──► ... ──► Server TicketHub
   MAC: aa                  MAC: bb                MAC: cc                       MAC: zz

Chặng 1: Eth(aa → bb)  IP(Lan → Server)
Chặng 2: Eth(bb → cc)  IP(Lan → Server)   ← IP giữ nguyên, MAC đổi theo từng chặng
```

Mỗi router chỉ làm một việc: đọc IP đích, tra **bảng định tuyến** để biết chặng kế tiếp, bọc lại bằng frame mới và đẩy đi. Router **không cần hiểu HTTP**. Đó là lợi ích của việc chia tầng: bạn đổi Wi-Fi sang 4G mà không phải sửa một dòng code HTTP nào.

Header IP có một trường tên **TTL** (time to live): mỗi router trừ 1, về 0 thì vứt gói. Nó chặn gói tin chạy vòng vòng mãi khi bảng định tuyến bị lỗi. Lệnh `tracert example.com` trên Windows (`traceroute` trên Linux/macOS) lợi dụng chính trường này để liệt kê từng router trên đường đi. **Đừng nhầm** với TTL của DNS ở mục 5: hai thứ khác nhau, chỉ trùng tên.

### 2.4. Chia tầng có giá gì?

- **Tốn chỗ:** mỗi segment mang ít nhất 40 byte header TCP/IP. Với dữ liệu nhỏ (một phím gõ trong SSH), header còn lớn hơn dữ liệu.
- **"Rò rỉ trừu tượng":** tầng trên không thấy tầng dưới, nhưng vẫn chịu hậu quả của nó. Ví dụ ở mục 7: HTTP/2 nhanh hơn ở tầng ứng dụng, nhưng một gói TCP bị mất vẫn làm **mọi** request chờ.

---

## 3. Địa chỉ IP, port và socket

### 3.1. Địa chỉ IP: số nhà của máy

- **IPv4**: 32 bit, viết thành 4 số 0–255, ví dụ `203.0.113.10`. Chỉ có khoảng 4,3 tỷ địa chỉ, không đủ cho thế giới.
- **IPv6**: 128 bit, viết dạng hex, ví dụ `2606:4700:10::ac42:93f3` (`::` là viết tắt một đoạn toàn số 0).
- **Địa chỉ riêng** (private): `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`. Dùng trong mạng nội bộ, không đi ra Internet được. Router nhà bạn dùng **NAT** (network address translation) để nhiều máy trong nhà dùng chung một IP công cộng.
- **Loopback**: `127.0.0.1` (IPv4) và `::1` (IPv6), tên là `localhost`, nghĩa là "chính máy này". Gói tin không hề ra card mạng.

Trong tài liệu, ta dùng các dải **dành riêng cho ví dụ** để không vô tình trỏ vào máy có thật: `203.0.113.0/24` cho IPv4 và tên miền đuôi `.example`. Vì vậy `api.tickethub.example` trong bài này **không phân giải được** (bạn sẽ thấy `Non-existent domain` nếu thử).

### 3.2. Port: số phòng trong tòa nhà

IP chỉ đưa gói tới **máy**. Trên máy có nhiều chương trình cùng dùng mạng (trình duyệt, Spotify, PostgreSQL). **Port** là số 16 bit (0–65535) cho biết gói thuộc về chương trình nào.

| Port | Dịch vụ | Gặp ở TicketHub |
|---|---|---|
| 53 | DNS | Mọi lần phân giải tên |
| 80 | HTTP | Chỉ để chuyển hướng sang HTTPS |
| 443 | HTTPS | API công khai (M3, M7) |
| 5432 | PostgreSQL | Database (M3) |
| 6379 | Redis | Lượt giữ ghế có TTL (M3) |
| 8080 | Spring Boot (mặc định khi chạy dev) | App chạy local |

Server **lắng nghe** (listen) trên một port cố định. Client thì được hệ điều hành cấp một **port tạm** (ephemeral port) ngẫu nhiên mỗi lần kết nối. Windows mặc định cấp trong dải 49152–65535.

### 3.3. Socket và bộ bốn định danh

Một **kết nối TCP** được định danh duy nhất bằng **bộ bốn** (4-tuple):

```
(IP nguồn, port nguồn, IP đích, port đích)
(198.51.100.7, 51514, 203.0.113.10, 443)   ← Lan, tab 1
(198.51.100.7, 51515, 203.0.113.10, 443)   ← Lan, tab 2: khác port nguồn → kết nối khác
(192.0.2.33,   51514, 203.0.113.10, 443)   ← Minh: khác IP nguồn → kết nối khác
```

Đây là lý do một server chỉ mở **một** port 443 mà vẫn phục vụ hàng chục nghìn khách cùng lúc: mỗi khách tạo ra một bộ bốn khác nhau.

Trong code, mỗi kết nối là một **socket**: với hệ điều hành, nó là một file descriptor giống như file đang mở ([G0.14](14-he-dieu-hanh.md)). Quên đóng socket là rò tài nguyên, lâu dần sẽ gặp lỗi "Too many open files". Trong Java, luôn mở socket trong `try-with-resources`.

> ✅ **Tự kiểm tra 3:** (a) Hai tab trình duyệt cùng mở `https://example.com`. Bộ bốn của hai kết nối giống nhau ở những thành phần nào? (b) Vì sao chạy hai app Spring Boot trên cùng một máy cùng port 8080 thì app thứ hai báo lỗi "Address already in use", trong khi hai tab trình duyệt thì không sao?
> <details><summary>Đáp án</summary>(a) Giống IP nguồn, IP đích, port đích (443); khác port nguồn. (b) Hai app cùng muốn <b>lắng nghe</b> trên một cặp (IP, port) cố định; hệ điều hành chỉ cho một chương trình giữ cặp đó. Hai tab là hai <b>client</b>, mỗi tab được cấp một port tạm khác nhau nên không đụng nhau.</details>

---

## 4. TCP: biến đường truyền "cẩu thả" thành dòng byte tin cậy

### 4.1. Vấn đề

Tầng IP làm việc theo kiểu **"cố gắng hết sức"** (best effort): gói tin có thể mất (router quá tải vứt bớt), đến sai thứ tự (hai gói đi hai đường khác nhau), hoặc đến hai lần. Nếu HTTP chạy thẳng trên IP, JSON `{"seats":["A1","A2"]}` có thể đến thành `["A2"]}{"seats":["A1",`.

**TCP** (Transmission Control Protocol) giải quyết bằng năm cơ chế:

| Cơ chế | Giải quyết | Cách làm |
|---|---|---|
| Số thứ tự (sequence number) | Sai thứ tự, trùng lặp | Đánh số **từng byte**; bên nhận xếp lại, bỏ phần trùng |
| Xác nhận (ACK) | Biết đã tới chưa | Bên nhận báo "tôi đã nhận liền mạch tới byte N, gửi tiếp từ N" |
| Gửi lại (retransmission) | Mất gói | Không thấy ACK sau một khoảng chờ, hoặc thấy ACK trùng lặp nhiều lần, thì gửi lại |
| Kiểm soát luồng (flow control) | Bên nhận bị ngập | Bên nhận báo "cửa sổ" còn trống bao nhiêu byte |
| Kiểm soát tắc nghẽn (congestion control) | Mạng bị ngập | Bắt đầu gửi chậm, tăng dần; thấy mất gói thì giảm tốc |

Cái giá: trước khi gửi byte dữ liệu đầu tiên, hai bên phải **thỏa thuận số thứ tự bắt đầu**. Đó là bắt tay.

### 4.2. Bắt tay 3 bước (three-way handshake), từng bước

Ví dụ đời thường: hai người gọi bộ đàm. "Nghe rõ không? Tôi bắt đầu đếm từ 1000." / "Nghe rõ, tôi đã nghe số 1000 của anh. Phía tôi bắt đầu đếm từ 5000." / "Đã nghe số 5000 của anh." Sau câu thứ ba, **cả hai** chắc chắn đường hai chiều thông và biết điểm xuất phát của nhau.

Mỗi bên chọn một **số thứ tự ban đầu** (ISN, initial sequence number) ngẫu nhiên. Ở đây giả sử client chọn 1000, server chọn 5000.

```
  Client (port 51514)                                   Server (port 443)
  trạng thái: CLOSED                                    trạng thái: LISTEN
        │                                                     │
   ①    │──── SYN  seq=1000 ─────────────────────────────────►│
        │  "Tôi muốn kết nối, byte đầu của tôi đánh số 1000"   │
  SYN-SENT                                              SYN-RECEIVED
        │                                                     │
   ②    │◄─── SYN-ACK  seq=5000  ack=1001 ────────────────────│
        │  "Đồng ý. Đã nhận số 1000 của bạn (chờ 1001).        │
        │   Byte đầu của tôi đánh số 5000"                     │
  ESTABLISHED                                                 │
        │                                                     │
   ③    │──── ACK  seq=1001  ack=5001 ───────────────────────►│
        │  "Đã nhận số 5000 của bạn (chờ 5001)"                │
        │                                               ESTABLISHED
        │                                                     │
   ④    │──── dữ liệu: "POST /events/42/holds ..." seq=1001 ──►│
```

Bảng trạng thái sau mỗi bước:

| Sau bước | Client biết | Server biết | Trạng thái client / server |
|---|---|---|---|
| ① | (chưa biết gì về server) | Client muốn nói, bắt đầu từ 1000 | SYN-SENT / SYN-RECEIVED |
| ② | Server nghe được mình; server bắt đầu từ 5000 | (chưa chắc client nghe được mình) | ESTABLISHED / SYN-RECEIVED |
| ③ | như trên | Client nghe được mình | ESTABLISHED / ESTABLISHED |

Để ý: **ACK luôn là "số tiếp theo tôi chờ"**, nên `ack=1001` nghĩa là "đã nhận tới 1000". Gói SYN tuy không chở dữ liệu nhưng vẫn "chiếm" một số thứ tự.

### 4.3. Vì sao phải 3 bước, 2 bước không được sao?

**Lý do 1: cả hai chiều đều cần được xác nhận.** Sau bước ②, client đã biết server nghe được mình. Nhưng server chưa hề biết số 5000 của nó có tới client không. Nếu dừng ở 2 bước, server sẽ gửi dữ liệu từ byte 5001 mà không chắc chiều về có thông. Bước ③ chính là xác nhận cho chiều ngược lại.

**Lý do 2: chặn "bóng ma" từ kết nối cũ.** Giả sử hôm qua client gửi một SYN bị kẹt trong mạng rất lâu, client đã bỏ cuộc và đóng. Hôm nay gói SYN cũ đó mới tới server:

```
Bắt tay 2 bước:   SYN cũ (seq=777) tới → server trả SYN-ACK và COI NHƯ ĐÃ KẾT NỐI
                  → server giữ tài nguyên cho một kết nối không ai dùng.

Bắt tay 3 bước:   SYN cũ (seq=777) tới → server trả SYN-ACK ack=778
                  → client nhìn ack=778, thấy "mình đâu có gửi 777 lúc này" → trả RST (hủy)
                  → server bỏ kết nối dở, không mất gì.
```

Đặc tả TCP gốc (RFC 793, nay là RFC 9293) nêu đúng lý do thứ hai này: bắt tay 3 bước tồn tại chủ yếu để tránh nhầm lẫn do các lần mở kết nối cũ còn trôi nổi.

**Vì sao ISN ngẫu nhiên** chứ không bắt đầu từ 0? Để gói của kết nối cũ không vô tình "khớp số" với kết nối mới, và để kẻ tấn công không đoán được số thứ tự rồi chèn gói giả vào kết nối của người khác.

### 4.4. Cái giá của bắt tay: 1 RTT cho mỗi kết nối mới

Byte dữ liệu đầu tiên chỉ được gửi sau khi bắt tay xong, tức sau **1 RTT**. Với RTT 40 ms:

| Cách làm | 10 request liên tiếp tốn bao nhiêu cho bắt tay TCP |
|---|---|
| Mỗi request mở kết nối mới rồi đóng | 10 × 40 = **400 ms** |
| Giữ kết nối mở và dùng lại (keep-alive) | 1 × 40 = **40 ms** |

Cộng thêm TLS (mục 8) thì chênh lệch còn lớn hơn. Đây là lý do của hai thói quen bạn sẽ gặp ở M3:

- **HTTP keep-alive**: HTTP/1.1 mặc định giữ kết nối để dùng lại.
- **Connection pool tới database**: app Spring Boot mở sẵn một nhóm kết nối TCP tới PostgreSQL (HikariCP mặc định tối đa 10 kết nối) và cho các request mượn, thay vì mỗi câu SQL mở một kết nối mới.

### 4.5. Khi một gói bị mất: từng bước

Client gửi 5 segment, mỗi segment 1.000 byte, bắt đầu từ byte 1001. Segment thứ hai bị mất.

```
Client gửi            Server nhận                    Server trả ACK      Ứng dụng đọc được
seq 1001–2000   ───►  nhận                            ack=2001            byte 1001–2000
seq 2001–3000   ──✗   (mất)
seq 3001–4000   ───►  nhận, nhưng còn thiếu 2001      ack=2001 (lặp 1)    (chưa đọc được gì thêm)
seq 4001–5000   ───►  nhận, cất vào bộ đệm            ack=2001 (lặp 2)    (chưa)
seq 5001–6000   ───►  nhận, cất vào bộ đệm            ack=2001 (lặp 3)    (chưa)

Client thấy 3 ACK lặp → "gói 2001 mất rồi" → gửi lại ngay (fast retransmit)
seq 2001–3000   ───►  nhận, giờ đã liền mạch          ack=6001            byte 2001–6000 một lượt
```

Hai điều cần thấy:

1. ACK là **cộng dồn**: `ack=6001` xác nhận luôn cả 4 segment.
2. Segment 3, 4, 5 đã tới nơi nhưng ứng dụng **không đọc được** cho tới khi segment 2 tới. Hiện tượng "một gói kẹt làm cả hàng phía sau phải chờ" gọi là **head-of-line blocking** (tắc ở đầu hàng). Hãy nhớ nó; mục 7 sẽ cần.

Nếu mất gói mà không đủ ACK lặp (ví dụ mất gói cuối), client phải chờ hết **thời gian chờ gửi lại** (retransmission timeout), thường cỡ hàng trăm ms trở lên. Mạng chập chờn làm request chậm hẳn là vì vậy.

### 4.6. Đóng kết nối

Mỗi chiều đóng riêng bằng **FIN**, bên kia xác nhận bằng ACK (thường thấy 4 gói: FIN, ACK, FIN, ACK). Bên chủ động đóng trước phải chờ ở trạng thái **TIME_WAIT** một lúc (cỡ vài chục giây đến vài phút tùy hệ điều hành) để gói lạc của kết nối cũ không lẫn vào kết nối mới dùng cùng bộ bốn.

Hệ quả thực tế: một app mở rồi đóng hàng nghìn kết nối mỗi giây tới **cùng một** đích (ví dụ quên dùng connection pool) có thể **cạn port tạm**, vì các port còn kẹt ở TIME_WAIT. Lệnh `netstat -an` trên Windows cho bạn thấy các kết nối và trạng thái của chúng.

### 4.7. UDP: khi không cần những bảo đảm đó

| | TCP | UDP |
|---|---|---|
| Hình dung | Gọi điện: bắt máy rồi mới nói, nói gì người kia cũng nghe đủ | Gửi bưu thiếp: gửi là xong, không biết tới chưa |
| Bắt tay | Có (1 RTT) | Không |
| Thứ tự, gửi lại | Có | Không, ứng dụng tự lo nếu cần |
| Header | ≥ 20 byte | 8 byte |
| Dùng cho | HTTP/1.1, HTTP/2, PostgreSQL, Redis, SSH | DNS, gọi video, game, **QUIC (nền của HTTP/3)** |

UDP không "kém" hơn TCP; nó chỉ **không làm hộ** bạn. Gọi video thà mất một khung hình còn hơn dừng hình chờ gửi lại. DNS thì câu hỏi và câu trả lời thường nằm gọn trong một gói, mất thì hỏi lại, không đáng tốn 1 RTT bắt tay.

> ✅ **Tự kiểm tra 4:** (a) Client chọn ISN = 300, server chọn ISN = 900. Viết ba gói của bắt tay với đầy đủ `seq` và `ack`. (b) Sau đó client gửi 50 byte dữ liệu. Server sẽ trả `ack` bằng bao nhiêu?
> <details><summary>Đáp án</summary>(a) SYN seq=300 · SYN-ACK seq=900 ack=301 · ACK seq=301 ack=901. (b) Dữ liệu chiếm byte 301–350, nên server trả ack=351.</details>

---

## 5. DNS: danh bạ phân cấp của Internet

### 5.1. Vấn đề

TCP cần **địa chỉ IP**. Người dùng chỉ nhớ **tên**: `api.tickethub.example`. Hơn nữa, IP của server có thể đổi (chuyển nhà cung cấp cloud, thêm máy), còn tên thì phải giữ nguyên trên vé, trên quảng cáo.

**Cách ngây thơ:** một file danh bạ khổng lồ chứa mọi tên miền trên thế giới. Thời đầu Internet làm đúng như vậy: file `HOSTS.TXT` được tải về từ một máy trung tâm. Khi số máy tăng lên, cách này sụp vì (1) một nơi phải cập nhật cho cả thế giới, (2) ai cũng tải cả file, (3) nơi đó sập là cả Internet "mất danh bạ". Di tích còn lại là file `C:\Windows\System32\drivers\etc\hosts` trên máy bạn, vẫn được ưu tiên tra trước DNS.

**DNS** (Domain Name System) giải quyết bằng cách **phân cấp và ủy quyền**, giống địa chỉ bưu điện: không ai giữ hết địa chỉ cả nước, nhưng bưu cục trung ương biết bưu cục tỉnh, bưu cục tỉnh biết bưu cục phường.

### 5.2. Cây tên miền

Đọc tên miền **từ phải sang trái**:

```
                       . (root, gốc)
            ┌──────────┼──────────┐
           com        org        vn       ← TLD (top-level domain)
            │                     │
         example               com.vn
            │
      www, api, ...                        ← do chủ của example.com tự quản lý
```

- **Root server**: có 13 tên (`a.root-servers.net` tới `m.root-servers.net`), mỗi tên thực chất là rất nhiều máy đặt khắp thế giới, cùng chung một địa chỉ (kỹ thuật anycast).
- **TLD server**: quản lý một đuôi, ví dụ máy chủ của `.com` (`a.gtld-servers.net`...).
- **Authoritative server** (máy chủ có thẩm quyền): nơi chủ tên miền khai báo bản ghi thật. Ví dụ `example.com` đang được Cloudflare phục vụ.

### 5.3. Phân giải từng bước (đã chạy thật)

Có hai vai trò:
- **Recursive resolver** (máy phân giải đệ quy): máy của nhà mạng, hoặc `1.1.1.1`, `8.8.8.8`. Máy bạn chỉ hỏi nó **một câu** và chờ đáp án cuối.
- Resolver thì đi hỏi **lần lượt** (iterative) từ root xuống.

Bạn có thể tự đóng vai resolver bằng `nslookup` với tùy chọn `-norecurse` ("đừng hỏi hộ, chỉ nói những gì anh biết"). Đây là kết quả chạy thật khi viết bài (đã lược bớt):

**Bước 1. Hỏi root: "example.com ở đâu?"**

```
> nslookup -norecurse -type=NS example.com a.root-servers.net
com     nameserver = a.gtld-servers.net
com     nameserver = b.gtld-servers.net
...
```

Root không biết `example.com`, nhưng chỉ đường: "hỏi máy chủ của `.com`". Đây gọi là **referral** (chuyển tiếp).

**Bước 2. Hỏi máy chủ `.com`**

```
> nslookup -norecurse -type=NS example.com a.gtld-servers.net
example.com     nameserver = hera.ns.cloudflare.com
example.com     nameserver = elliott.ns.cloudflare.com
hera.ns.cloudflare.com  internet address = 108.162.192.162
...
```

Máy `.com` cũng không biết IP, nhưng biết ai **có thẩm quyền** về `example.com`. Nó còn gửi kèm IP của các máy đó (gọi là **glue**) để resolver khỏi phải đi hỏi thêm vòng nữa.

**Bước 3. Hỏi máy chủ có thẩm quyền**

```
> nslookup -norecurse example.com hera.ns.cloudflare.com
Name:    example.com
Addresses:  2606:4700:10::6814:179a
            2606:4700:10::ac42:93f3
            104.20.23.154
            172.66.147.243
```

Đây là đáp án thật (bản ghi `AAAA` cho IPv6 và `A` cho IPv4). Để ý dòng này **không** có chữ "Non-authoritative answer".

**Bước 4. Resolver trả đáp án cho máy bạn và lưu cache**

```
> nslookup example.com 1.1.1.1
Non-authoritative answer:
Name:    example.com
Addresses:  ... (như trên)
```

"Non-authoritative" nghĩa là: "tôi (1.1.1.1) không phải chủ, tôi trả lời từ những gì tôi đã hỏi được hoặc đã cache".

Tóm cả hành trình:

```
 Máy bạn ──①──► Resolver (1.1.1.1) ──②──► Root          "hỏi .com"
                      │            ──③──► .com server    "hỏi Cloudflare"
                      │            ──④──► Cloudflare NS  "104.20.23.154, ..."
 Máy bạn ◄──⑤── Resolver  (lưu cache theo TTL)
```

Và trước cả bước ①, máy bạn đã tra: cache của trình duyệt → file `hosts` → cache của hệ điều hành (xem bằng `ipconfig /displaydns`, xóa bằng `ipconfig /flushdns`). Có trong cache thì **không hỏi mạng gì cả**.

### 5.4. TTL và cache: vì sao đổi IP mà khách vẫn vào máy cũ

Mỗi bản ghi DNS có **TTL** (thời gian sống), tính bằng giây. Resolver được phép dùng lại đáp án trong suốt TTL. Chạy thật:

```
> nslookup -debug -type=A example.com 1.1.1.1
    internet address = 104.20.23.154
    ttl = 108 (1 min 48 secs)
```

108 giây là thời gian **còn lại** trong cache của 1.1.1.1 lúc hỏi. Chạy lại sau vài giây, bạn sẽ thấy con số nhỏ dần.

Đánh đổi:

| TTL | Lợi | Hại |
|---|---|---|
| Dài (1 ngày) | Ít truy vấn, trang mở nhanh hơn, DNS sập một lúc vẫn chạy nhờ cache | Đổi IP thì phải chờ tới 1 ngày khách mới vào máy mới |
| Ngắn (60 giây) | Đổi IP gần như ngay | Nhiều truy vấn hơn, phụ thuộc DNS nhiều hơn |

**Mẹo vận hành** (gặp lại ở M5): trước khi chuyển server vài ngày, hạ TTL xuống ngắn; chuyển xong, ổn định rồi mới nâng TTL lên lại.

### 5.5. Các loại bản ghi hay gặp

| Loại | Nghĩa | Ví dụ |
|---|---|---|
| `A` | Tên → IPv4 | `api.tickethub.example → 203.0.113.10` |
| `AAAA` | Tên → IPv6 | |
| `CNAME` | Tên này là bí danh của tên kia | `www → tickethub.example` |
| `NS` | Ai có thẩm quyền về tên miền này | `example.com → hera.ns.cloudflare.com` |
| `MX` | Máy nhận email của tên miền | Gửi email xác nhận vé (M6) |
| `TXT` | Văn bản tùy ý | Chứng minh sở hữu tên miền khi xin chứng chỉ TLS |

### 5.6. DNS chạy trên gì, và khi nào hỏng

- DNS chủ yếu chạy trên **UDP port 53**: một câu hỏi một gói, một câu trả lời một gói. Câu trả lời quá lớn thì chuyển sang TCP.
- DNS truyền thống **không mã hóa**: nhà mạng thấy bạn tra tên gì. Các trình duyệt hiện nay hỗ trợ DNS qua HTTPS (DoH) để khắc phục.
- Hỏng hay gặp: tên không tồn tại (`NXDOMAIN`, nslookup in "Non-existent domain"); resolver không trả lời (nslookup in "DNS request timed out"); cache cũ sau khi đổi IP.

> ✅ **Tự kiểm tra 5:** Bạn vừa đổi bản ghi `A` của `api.tickethub.example` từ IP cũ sang IP mới. TTL cũ là 3600. Đồng nghiệp ở công ty vẫn vào máy cũ, còn bạn ở nhà vào máy mới. Giải thích, và nói đồng nghiệp làm gì để vào máy mới ngay.
> <details><summary>Đáp án</summary>Resolver mà máy công ty dùng đã cache đáp án cũ, và còn được dùng tới hết 3600 giây kể từ lúc nó hỏi. Resolver nhà bạn hỏi sau khi đổi (hoặc chưa từng cache) nên có đáp án mới. Đồng nghiệp có thể xóa cache máy mình (<code>ipconfig /flushdns</code>), nhưng nếu chính resolver công ty còn cache thì phải hỏi thẳng một resolver khác (ví dụ <code>nslookup api.tickethub.example 1.1.1.1</code>), hoặc chờ hết TTL. Bài học: hạ TTL <b>trước</b> khi đổi IP.</details>

---

## 6. HTTP/1.1: hỏi và đáp bằng văn bản

### 6.1. Ý tưởng

TCP cho bạn một **dòng byte** hai chiều, nhưng không nói gì về ý nghĩa của các byte đó. **HTTP** (HyperText Transfer Protocol) là quy ước: client gửi một **request**, server trả một **response**. HTTP/1.1 là **văn bản thuần**, đọc bằng mắt được. Cách tốt nhất để hiểu nó là **nhìn một request thật**.

### 6.2. Một request và response thật

Chạy `curl -v https://example.com -o /dev/null` (trên Windows có thể thay `/dev/null` bằng `NUL`). Dòng bắt đầu bằng `>` là curl **gửi đi**, `<` là **nhận về**, `*` là curl tự kể nó đang làm gì. Kết quả thật khi viết bài (lược bớt):

```
* Host example.com:443 was resolved.                 ← DNS (mục 5)
* IPv6: 2606:4700:10::ac42:93f3, 2606:4700:10::6814:179a
* IPv4: 104.20.23.154, 172.66.147.243
*   Trying [2606:4700:10::ac42:93f3]:443...          ← bắt tay TCP (mục 4)
* ALPN: curl offers http/1.1                         ← TLS + chọn phiên bản HTTP (mục 7, 8)
* ALPN: server accepted http/1.1
* using HTTP/1.x
> GET / HTTP/1.1                                     ← REQUEST LINE: method, path, phiên bản
> Host: example.com                                  ← HEADER
> User-Agent: curl/8.19.0
> Accept: */*
>                                                    ← DÒNG TRỐNG: hết header, không có body
< HTTP/1.1 200 OK                                    ← STATUS LINE: phiên bản, mã, lời giải thích
< Content-Type: text/html; charset=utf-8
< Transfer-Encoding: chunked
< Connection: keep-alive
< Server: cloudflare
< Age: 3
< cf-cache-status: HIT
<
{ [589 bytes data]                                   ← BODY
```

Cấu trúc của **mọi** HTTP/1.1 message:

```
┌───────────────────────────────────────────┐
│ dòng đầu        GET /events/42 HTTP/1.1   │  request line (hoặc status line)
│ header          Tên: giá trị              │  mỗi header một dòng
│ header          Tên: giá trị              │
│ (dòng trống)                              │  ← bắt buộc: báo hết header
│ body            {...}                     │  tùy chọn
└───────────────────────────────────────────┘
Mỗi dòng kết thúc bằng hai ký tự \r\n (CRLF), không phải chỉ \n.
```

### 6.3. Request của TicketHub ở M3 (giả định)

Request giữ ghế A1, A2 cho sự kiện 42:

```http
POST /events/42/holds HTTP/1.1
Host: api.tickethub.example
Content-Type: application/json
Content-Length: 38
Authorization: Bearer eyJhbGciOi...
Idempotency-Key: 6f1c2a9e-0d4b-4c51-9a57-3b8e1f0c2d11

{"seats":["A1","A2"],"ttlSeconds":600}
```

Response khi thành công:

```http
HTTP/1.1 201 Created
Content-Type: application/json
Location: /holds/h-7f3a
Content-Length: 54

{"holdId":"h-7f3a","expiresAt":"2027-03-01T13:10:00Z"}
```

Đọc từng phần:

| Phần | Ý nghĩa | Ghi chú |
|---|---|---|
| `POST` | Method: tạo một lượt giữ mới | |
| `/events/42/holds` | Đường dẫn tới tài nguyên | Đặt tên thế nào: [G4.01](../gd4-backend/01-rest-api.md) |
| `Host` | Tên miền mà client muốn gọi | **Bắt buộc** trong HTTP/1.1 (xem 6.4) |
| `Content-Type` | Body là JSON | |
| `Content-Length: 38` | Body dài đúng 38 byte | Server đọc đúng 38 byte rồi biết request đã hết |
| `Authorization` | Ai đang gọi | Token JWT, M7 ([G8.02](../gd8-bao-mat/02-authentication.md)) |
| `Idempotency-Key` | Khóa chống xử lý trùng khi client thử lại | Header do ứng dụng tự quy ước, [G4.12](../gd4-backend/12-idempotency-retry.md) |
| `201 Created` + `Location` | Tạo thành công, tài nguyên mới nằm ở đâu | |

**Server biết body dài bao nhiêu bằng cách nào?** Có hai cách: `Content-Length` (biết trước độ dài), hoặc `Transfer-Encoding: chunked` (gửi từng khúc, mỗi khúc ghi độ dài ở đầu, khúc độ dài 0 là hết). Response của example.com ở trên dùng cách thứ hai. Đây là lý do đếm sai `Content-Length` sẽ làm server chờ mãi (khai thừa) hoặc cắt cụt body (khai thiếu).

### 6.4. Vì sao `Host` là bắt buộc?

Một IP thường phục vụ **nhiều tên miền** (một server Cloudflare phục vụ hàng nghìn trang). Kết nối TCP chỉ mang IP và port, không mang tên. Header `Host` cho server biết bạn muốn trang nào. Thử gửi request thiếu `Host` tới example.com (bài tập 11.3), bạn nhận ngay:

```
HTTP/1.1 400 Bad Request
```

### 6.5. Method: an toàn và idempotent

| Method | Dùng để | An toàn (không đổi dữ liệu) | Idempotent (gọi N lần = gọi 1 lần) |
|---|---|---|---|
| `GET` | Đọc | ✅ | ✅ |
| `HEAD` | Như GET nhưng chỉ lấy header | ✅ | ✅ |
| `POST` | Tạo mới, hoặc hành động bất kỳ | ❌ | ❌ |
| `PUT` | Thay thế toàn bộ tài nguyên | ❌ | ✅ |
| `PATCH` | Sửa một phần | ❌ | Không bảo đảm |
| `DELETE` | Xóa | ❌ | ✅ |

**Vì sao cần biết?** Khi mạng lỗi (mục 1.2), thư viện HTTP, proxy và trình duyệt có thể **tự gửi lại** request idempotent mà không hỏi bạn. `GET` mà làm thay đổi dữ liệu (ví dụ `GET /holds/7/confirm`) thì một lần tự thử lại, hay một con bot của công cụ tìm kiếm đi qua, sẽ xác nhận vé ngoài ý muốn. `POST /holds` thì không idempotent, nên ở SEAT-04 và M3 ta cần `Idempotency-Key`.

### 6.6. Status code

Chữ số đầu tiên cho biết **lỗi thuộc về ai**:

| Nhóm | Nghĩa | Hay gặp |
|---|---|---|
| 1xx | Thông tin, chưa xong | `101 Switching Protocols` (WebSocket, mục 9) |
| 2xx | Thành công | `200 OK`, `201 Created`, `204 No Content` |
| 3xx | Đi chỗ khác | `301 Moved Permanently`, `304 Not Modified` (dùng cache đi) |
| 4xx | **Client** sai, gửi lại y nguyên vẫn sai | `400`, `401`, `403`, `404`, `409`, `429` |
| 5xx | **Server** sai, thử lại sau có thể được | `500`, `502 Bad Gateway`, `503 Service Unavailable`, `504 Gateway Timeout` |

Ánh xạ từ các lỗi nghiệp vụ đã có trong code M0 (`io.tickethub.domain.error`) sang status code. Đây là **gợi ý**, quyết định cuối thuộc về thiết kế API ở [G4.01](../gd4-backend/01-rest-api.md):

| Lỗi domain | Status gợi ý | Vì sao |
|---|---|---|
| `InvalidInputException` (mã ghế `Z100`, tiền âm) | `400 Bad Request` | Request sai về nội dung, gửi lại y nguyên vẫn sai |
| `EventNotFoundException` | `404 Not Found` | Tài nguyên không tồn tại |
| `SeatNotAvailableException` | `409 Conflict` | Request hợp lệ, nhưng **xung đột với trạng thái hiện tại** của ghế |
| `HoldExpiredException` | `409 Conflict` (hoặc `410 Gone`) | Lượt giữ từng có nhưng đã hết hạn; cần chọn một và ghi vào tài liệu API |
| `InvalidSeatTransitionException` | `409 Conflict` | Chuyển trạng thái sai so với trạng thái hiện tại |
| Lỗi không lường trước (NullPointerException) | `500 Internal Server Error` | Bug của server, không phải lỗi của khách |

Cặp hay nhầm: `401 Unauthorized` là "tôi **chưa biết** bạn là ai" (thiếu hoặc sai token); `403 Forbidden` là "tôi biết bạn là ai, nhưng bạn **không được phép**".

### 6.7. HTTP không có trạng thái (stateless)

Mỗi request **tự đủ thông tin**. Server không "nhớ" request trước của bạn. Muốn server biết bạn là Lan, mọi request đều phải mang theo token hoặc cookie.

Lợi ích: request nào cũng xử lý được ở **bất kỳ máy nào** trong nhóm server. Ở M8, khi TicketHub chạy 5 bản app sau load balancer, request giữ ghế đến máy 1 và request xác nhận đến máy 3 vẫn chạy đúng, miễn trạng thái (lượt giữ, booking) nằm trong database hoặc Redis chứ không nằm trong RAM của từng máy ([G9.01](../gd9-system-design/01-scale.md)).

### 6.8. Giới hạn của HTTP/1.1: mỗi kết nối chỉ một request tại một thời điểm

Trên một kết nối HTTP/1.1, client gửi request, **chờ response xong**, rồi mới gửi request kế tiếp. (Có một cơ chế tên pipelining cho gửi nhiều request liền, nhưng response vẫn phải trả theo đúng thứ tự, và trình duyệt hầu như không bật nó.)

Một trang sơ đồ ghế cần 30 file (HTML, CSS, JS, ảnh, vài API). Với một kết nối, 30 request xếp hàng nối đuôi nhau. Trình duyệt chữa cháy bằng cách mở **khoảng 6 kết nối song song** tới mỗi tên miền, nhưng mỗi kết nối lại tốn bắt tay TCP và TLS riêng.

> ✅ **Tự kiểm tra 6:** (a) Khách bấm "Giữ ghế" nhưng mạng chập chờn, app không nhận được response. App có nên tự gửi lại `POST /events/42/holds` không? (b) Giữ ghế đã có người giữ nên trả 400 hay 409? Vì sao không phải 500?
> <details><summary>Đáp án</summary>(a) Không được gửi lại "mù", vì <code>POST</code> không idempotent: request đầu có thể đã tới server và đã giữ ghế, gửi lại sẽ báo "ghế đã có người giữ" ngay với chính khách đó, hoặc tạo hai lượt giữ. Chỉ gửi lại an toàn khi kèm cùng một <code>Idempotency-Key</code> để server nhận ra là trùng. (b) 409: request đúng cú pháp (không phải 400), server không hỏng (không phải 500), nhưng xung đột với trạng thái hiện tại của ghế.</details>

---

## 7. HTTP/2: nhiều request song song trên một kết nối

### 7.1. Vấn đề

Ở M8, trang sơ đồ ghế Rock Night gọi cùng lúc 4 API: thông tin sự kiện, sơ đồ ghế (lớn, 200 KB), giá theo khu, số người đang chờ. Với HTTP/1.1 trên một kết nối, nếu sơ đồ ghế đi trước thì ba request nhỏ phía sau phải **chờ nó xong** (head-of-line blocking ở tầng HTTP). Mở nhiều kết nối thì tốn bắt tay.

Ví dụ đời thường: một quầy giao dịch, mỗi khách phải xong hết thủ tục thì người sau mới được nói. HTTP/2 giống một cuộc **nhắn tin nhóm**: nhiều cuộc trò chuyện xen kẽ trong cùng một kênh, mỗi tin nhắn có nhãn "thuộc cuộc trò chuyện số mấy".

### 7.2. Cách làm: frame và stream

HTTP/2 giữ nguyên **ý nghĩa** của HTTP (method, path, header, status code), chỉ đổi **cách đóng gói trên dây**:

1. **Nhị phân thay vì văn bản.** Mọi thứ được cắt thành **frame**. Mỗi frame có header cố định 9 byte: độ dài, loại frame (`HEADERS`, `DATA`, `SETTINGS`...), cờ, và **số hiệu stream**.
2. **Stream** là một cặp request/response. Stream do client mở mang số lẻ: 1, 3, 5...
3. **Xen kẽ (multiplexing):** frame của nhiều stream được trộn trên **một** kết nối TCP. Bên nhận ráp lại theo số stream.

```
Một kết nối TCP, thời gian chạy từ trái sang phải:

HTTP/1.1:  [ GET /seatmap ──────── response 200 KB ───────── ][ GET /prices ─ resp ][ GET /waitlist ─ resp ]

HTTP/2:    [H1][H3][H5][D3][D1][D5][D1][D3 END][D1][D5 END][D1][D1 END]
            │   │   │                    │            │              │
            │   │   └ stream 5: /waitlist│            └ /waitlist xong
            │   └ stream 3: /prices      └ /prices xong (không phải chờ /seatmap)
            └ stream 1: /seatmap  ───────────────────────────────────┘ xong sau cùng

H = frame HEADERS, D = frame DATA, số = stream id
```

4. **Nén header (HPACK).** Header HTTP/1.1 lặp lại y nguyên ở mọi request (`User-Agent`, `Authorization`, cookie dài hàng trăm byte). HPACK dùng một bảng tĩnh các header phổ biến (ví dụ `:method: GET` chỉ cần gửi số thứ tự 2) và một bảng động nhớ các header đã gửi trên kết nối này, nên lần sau chỉ gửi số thứ tự.
5. Dòng request được thay bằng các **pseudo-header** `:method`, `:path`, `:scheme`, `:authority` (thay cho `Host`). Tên header viết thường.

### 7.3. Chọn phiên bản: ALPN

Client và server thỏa thuận dùng HTTP/1.1 hay HTTP/2 **ngay trong bắt tay TLS**, bằng phần mở rộng **ALPN** (application-layer protocol negotiation). Bạn thấy nó trong output curl ở mục 6.2: `ALPN: curl offers http/1.1`, `server accepted http/1.1`.

Điều thú vị khi viết bài: bản curl đi kèm Git for Windows và bản curl có sẵn của Windows trên máy thử **không được build kèm thư viện HTTP/2**, nên chỉ đề nghị `http/1.1`, và server chiều theo. Cùng máy đó, `java.net.http.HttpClient` (mặc định ưu tiên HTTP/2) thì thỏa thuận được HTTP/2:

```java
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** In phiên bản HTTP thật sự được dùng với mỗi URL truyền vào. */
public class HttpVersionCheck {
  public static void main(String[] args) throws Exception {
    HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).build();
    for (String url : args) {
      HttpResponse<String> res =
          client.send(
              HttpRequest.newBuilder(URI.create(url)).GET().build(),
              HttpResponse.BodyHandlers.ofString());
      System.out.println(url + " -> " + res.version() + " " + res.statusCode());
    }
  }
}
```

```
> java HttpVersionCheck.java https://example.com https://www.google.com
https://example.com -> HTTP_2 200
https://www.google.com -> HTTP_2 200
```

(Nếu bạn gặp `PKIX path building failed` khi chạy, đọc mục 8.5.)

Bài học: **phiên bản HTTP là kết quả thương lượng**, không phải do server quyết một mình. Khi đo hiệu năng hay debug, kiểm tra xem thực tế đang chạy phiên bản nào.

### 7.4. HTTP/2 vẫn còn vấn đề gì? Và HTTP/3

HTTP/2 hết tắc **ở tầng HTTP**, nhưng mọi stream vẫn đi chung **một** kết nối TCP. Nhớ lại mục 4.5: một segment TCP bị mất thì TCP giữ lại **mọi byte phía sau** cho tới khi gửi lại xong, bất kể chúng thuộc stream nào. Trên mạng di động hay mất gói, một kết nối HTTP/2 có thể còn **tệ hơn** sáu kết nối HTTP/1.1 riêng rẽ.

**HTTP/3** giải quyết bằng cách bỏ TCP, chạy trên **QUIC**, một giao thức xây trên UDP:
- Mỗi stream được xếp thứ tự **riêng**: mất gói của stream 3 không chặn stream 1.
- Bắt tay QUIC gộp luôn TLS 1.3, nên kết nối mới tốn ít vòng đi-về hơn.
- Kết nối không gắn với IP: điện thoại chuyển từ Wi-Fi sang 4G vẫn giữ được kết nối.

Response của example.com có header `alt-svc: h3=":443"; ma=86400`: server đang quảng cáo "tôi cũng nói HTTP/3 trên port 443, nhớ điều này trong 86.400 giây".

| | HTTP/1.1 | HTTP/2 | HTTP/3 |
|---|---|---|---|
| Định dạng | Văn bản | Nhị phân (frame) | Nhị phân (frame) |
| Chạy trên | TCP | TCP | QUIC (trên UDP) |
| Nhiều request song song trên 1 kết nối | Không | Có | Có |
| Tắc ở đầu hàng | Tầng HTTP và TCP | Chỉ tầng TCP | Không (theo từng stream) |
| Nén header | Không | HPACK | QPACK |

> 💬 **Nói thật:** ở M3, bạn gần như **không phải viết dòng code nào** cho HTTP/2. Load balancer hoặc server (Tomcat trong Spring Boot) lo chuyện đó; ý nghĩa request vẫn y như HTTP/1.1. Bạn cần hiểu nó để đọc đúng số liệu đo đạc và trả lời phỏng vấn, không phải để tự cài.

---

## 8. TLS và HTTPS: phong bì niêm phong có con dấu

### 8.1. Vấn đề

Lan giữ ghế từ Wi-Fi miễn phí ở quán cà phê. Không có mã hóa, request ở mục 6.3 đi qua router của quán **nguyên văn**, kể cả dòng `Authorization: Bearer eyJ...`. Bất kỳ ai cùng mạng, hoặc chủ router, có thể:

1. **Đọc**: lấy token, giả làm Lan để hủy vé của cô ấy.
2. **Sửa**: đổi `"A1"` thành `"Z9"`, hoặc chèn quảng cáo vào response.
3. **Giả mạo**: dựng một server giả trả lời thay cho `api.tickethub.example`.

**HTTPS = HTTP chạy bên trong TLS** (Transport Layer Security). TLS cho ba bảo đảm, ứng với ba mối đe dọa trên:

| Bảo đảm | Chống lại | Cơ chế |
|---|---|---|
| **Bí mật** (confidentiality) | Đọc trộm | Mã hóa bằng khóa phiên mà chỉ hai bên biết |
| **Toàn vẹn** (integrity) | Sửa giữa đường | Mỗi bản ghi kèm mã xác thực; sửa một bit là bị phát hiện |
| **Xác thực server** (authentication) | Server giả | Chứng chỉ (certificate) do một tổ chức được tin cậy ký |

### 8.2. Chứng chỉ: căn cước công dân của server

Ví dụ đời thường: bạn đi công chứng. Bạn không quen người đứng trước mặt, nhưng bạn tin **căn cước** của họ, vì căn cước do cơ quan nhà nước cấp và có dấu chống giả. Bạn kiểm tra: ảnh khớp mặt, còn hạn, dấu thật.

**Chứng chỉ TLS** là "căn cước" của server:

- Nội dung: tên miền nó được cấp cho (ví dụ `api.tickethub.example`), **khóa công khai** của server, thời hạn hiệu lực, ai cấp.
- Được **ký số** bởi một **CA** (certificate authority, tổ chức cấp chứng chỉ), ví dụ Let's Encrypt.
- Thường đi theo **chuỗi**: chứng chỉ của server được CA trung gian ký, CA trung gian được **CA gốc** (root) ký. Danh sách CA gốc được tin sẵn nằm trong **trust store** của hệ điều hành, trình duyệt, hoặc JDK.

```
[ Root CA ]  ← có sẵn trong trust store, tin vô điều kiện
     │ ký
[ CA trung gian ]
     │ ký
[ api.tickethub.example ]  ← server gửi chứng chỉ này (kèm chứng chỉ trung gian)
```

Client kiểm tra bốn điều, sai một điều là **dừng kết nối**:

1. **Chuỗi chữ ký** dẫn về một root CA có trong trust store.
2. **Tên miền** trong chứng chỉ khớp với tên đang gọi.
3. **Còn hạn.** Chứng chỉ hiện nay chỉ có hiệu lực tối đa vài trăm ngày, và đang được rút ngắn dần, nên việc gia hạn phải **tự động**.
4. **Chưa bị thu hồi.**

Chỉ có chứng chỉ thì chưa đủ: ai cũng có thể chép chứng chỉ công khai của TicketHub. Server còn phải **chứng minh nó giữ khóa bí mật** tương ứng, bằng cách ký vào nội dung cuộc bắt tay (bước ③ dưới đây). Kẻ giả mạo có chứng chỉ nhưng không có khóa bí mật thì không ký được.

### 8.3. Thỏa thuận khóa phiên: trộn sơn

Hai bên cần một **khóa chung** để mã hóa dữ liệu, nhưng mọi thứ họ gửi cho nhau đều có thể bị nghe lén. Làm sao thống nhất một bí mật qua một kênh công khai?

Phép so sánh kinh điển cho trao đổi khóa **Diffie–Hellman**:

```
                 Client                     công khai                    Server
1. Cùng biết:                             màu VÀNG
2. Mỗi bên chọn màu bí mật:  ĐỎ (giữ kín)                     XANH (giữ kín)
3. Trộn rồi gửi đi:          VÀNG+ĐỎ ──────► (ai cũng thấy) ◄────── VÀNG+XANH
4. Trộn thêm màu bí mật      (VÀNG+XANH)+ĐỎ                    (VÀNG+ĐỎ)+XANH
   của mình vào cái nhận:          = VÀNG+ĐỎ+XANH  ═════  VÀNG+ĐỎ+XANH
```

Hai bên ra **cùng một màu**. Kẻ nghe lén có VÀNG, VÀNG+ĐỎ, VÀNG+XANH, nhưng "tách màu" để lấy ra ĐỎ hay XANH là việc cực khó. Bản thật dùng toán học trên đường cong elliptic (ví dụ X25519) thay cho sơn.

**Vì sao không mã hóa luôn bằng khóa công khai trong chứng chỉ?** Hai lý do:
- **Tốc độ:** mã hóa bất đối xứng (khóa công khai/khóa bí mật) chậm hơn mã hóa đối xứng (một khóa chung, như AES) hàng trăm đến hàng nghìn lần. Nên TLS chỉ dùng bất đối xứng lúc **bắt tay** (thỏa thuận khóa, ký xác thực), rồi dùng đối xứng cho **dữ liệu**.
- **Bí mật về sau** (forward secrecy): màu ĐỎ, XANH được chọn **mới cho mỗi kết nối** rồi vứt đi. Kể cả nếu một ngày khóa bí mật của server bị lộ, kẻ đã ghi âm toàn bộ lưu lượng từ trước cũng **không giải mã được**. TLS 1.3 vì vậy bỏ hẳn cách "client mã hóa khóa phiên bằng khóa công khai của server" từng dùng trong các phiên bản cũ.

### 8.4. Bắt tay TLS 1.3, từng bước

Diễn ra **ngay sau** bắt tay TCP:

```
Client                                                            Server
  │                                                                  │
① │── ClientHello ──────────────────────────────────────────────────►│
  │   • các phiên bản TLS và bộ mã hóa tôi hỗ trợ                     │
  │   • phần trộn sơn của tôi (key share: VÀNG+ĐỎ)                    │
  │   • SNI: tôi muốn gọi api.tickethub.example                       │
  │   • ALPN: tôi nói được h2, http/1.1                               │
  │                                                                  │
② │◄─ ServerHello: chọn TLS 1.3, bộ mã, key share (VÀNG+XANH) ────────│
  │   ── từ đây hai bên đã tính ra khóa chung, mọi thứ sau được mã hóa ──
③ │◄─ {Chứng chỉ}  {Chữ ký lên toàn bộ cuộc bắt tay}  {Finished} ─────│
  │                                                                  │
  │   Client kiểm tra chuỗi chứng chỉ, tên miền, hạn, chữ ký          │
④ │── {Finished} {HTTP request đầu tiên} ───────────────────────────►│
```

- Phần trong ngoặc nhọn `{...}` là đã được mã hóa: mọi thứ sau ServerHello, kể cả chứng chỉ (một điểm mới của TLS 1.3), người nghe lén không đọc được.
- Toàn bộ bắt tay TLS 1.3 tốn **1 RTT** (TLS 1.2 cũ tốn 2 RTT). Request HTTP đầu tiên đi kèm gói ④.
- **SNI** (server name indication) cho server biết bạn muốn tên miền nào, để chọn đúng chứng chỉ trong số nhiều tên miền dùng chung một IP. Đây là bản "Host header" của TLS.
- Khi kết nối lại một server quen, TLS 1.3 có chế độ **0-RTT** gửi dữ liệu ngay trong gói đầu, đổi lại dữ liệu đó có thể bị kẻ xấu **phát lại** (replay). Không bao giờ dùng 0-RTT cho request kiểu "xác nhận đặt vé".

Tự xem bằng `openssl` (có sẵn trong Git Bash). Kết quả thật khi viết bài:

```
$ echo | openssl s_client -connect example.com:443 -servername example.com -brief
Protocol version: TLSv1.3
Ciphersuite: TLS_AES_256_GCM_SHA384
Peer certificate: CN=example.com
Negotiated TLS1.3 group: X25519MLKEM768
```

Đọc: dùng TLS 1.3; dữ liệu mã hóa bằng AES-256 ở chế độ GCM (vừa mã hóa vừa chống sửa); trao đổi khóa dùng X25519 kết hợp ML-KEM-768, một thuật toán mới chống được máy tính lượng tử trong tương lai (phần "trộn sơn" ở mục 8.3, phiên bản hiện đại).

### 8.5. Chuyện có thật: `PKIX path building failed`

Lần đầu chạy `HttpVersionCheck` ở mục 7.3 trên máy thử, Java báo:

```
javax.net.ssl.SSLHandshakeException: (certificate_unknown) PKIX path building failed:
  ... unable to find valid certification path to requested target
```

Cùng máy đó, trình duyệt và curl vẫn vào example.com bình thường. Lệnh `openssl s_client` (bỏ `-brief`) cho thấy lý do:

```
 0 s:CN=example.com
   i:OU=generated by <phần mềm diệt virus> for SSL/TLS scanning, O=<phần mềm diệt virus> Web Shield, ...
```

Người ký (`i:`, issuer) **không phải** CA thật của example.com, mà là phần mềm diệt virus trên máy. Nó **đứng giữa** mọi kết nối HTTPS: giải mã để quét, rồi mã hóa lại bằng chứng chỉ do chính nó ký. Nó đã cài root CA của mình vào **trust store của Windows**, nên trình duyệt và curl (dùng trust store của Windows) tin. Nhưng **JDK có trust store riêng** (file `cacerts`), không có root CA đó, nên Java từ chối. Proxy kiểm soát HTTPS ở nhiều công ty cũng gây ra đúng lỗi này.

Đây chính xác là thứ TLS được thiết kế để phát hiện: **một bên thứ ba đứng giữa**. Lần này bên thứ ba là "người nhà", nhưng Java không biết điều đó.

Cách xử lý đúng, theo thứ tự ưu tiên:
1. Cho Java dùng trust store của Windows: `java -Djavax.net.ssl.trustStoreType=Windows-ROOT HttpVersionCheck.java https://example.com` (đã thử, chạy được).
2. Hoặc nhập root CA của phần mềm đó vào trust store của JDK bằng `keytool`.
3. **Không bao giờ** "sửa" bằng cách tắt kiểm tra chứng chỉ (tự viết `TrustManager` chấp nhận mọi thứ). Làm vậy là mở cửa cho mọi kẻ đứng giữa thật sự, và đoạn code đó rất hay bị chép nhầm lên production.

### 8.6. HTTPS trong kiến trúc TicketHub

```
Khách ══HTTPS══► Load balancer ──HTTP──► App Spring Boot :8080 ──► PostgreSQL :5432
                 (giữ chứng chỉ,         (mạng nội bộ)
                  giải mã TLS)
```

- Thường TLS được **giải mã ở load balancer** (TLS termination); phía sau là mạng nội bộ. Hệ thống yêu cầu bảo mật cao hơn thì mã hóa cả chặng trong.
- Header `Strict-Transport-Security` (HSTS) bảo trình duyệt: "từ nay chỉ gọi tôi bằng HTTPS". Khách gõ `http://...` thì trình duyệt tự đổi thành `https://` trước khi gửi gì đi (M7, [G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)).
- Chi tiết về mã hóa đối xứng, bất đối xứng, hash: [G8.04](../gd8-bao-mat/04-ma-hoa-secret.md).

> ✅ **Tự kiểm tra 8:** (a) Kẻ tấn công chép được nguyên chứng chỉ của `api.tickethub.example` (vốn công khai) và dựng server giả trả về chứng chỉ đó. Vì sao client vẫn phát hiện được? (b) Vì sao TLS không mã hóa toàn bộ dữ liệu bằng khóa công khai của server?
> <details><summary>Đáp án</summary>(a) Server phải ký lên nội dung cuộc bắt tay bằng <b>khóa bí mật</b> ứng với khóa công khai trong chứng chỉ. Kẻ tấn công không có khóa bí mật nên chữ ký sai, client dừng kết nối. (b) Mã hóa bất đối xứng chậm hơn nhiều; và nếu dùng khóa dài hạn của server để bảo vệ khóa phiên, lộ khóa server một ngày là giải mã được mọi phiên đã ghi lại. TLS 1.3 thỏa thuận khóa phiên tạm thời (Diffie–Hellman) cho mỗi kết nối rồi dùng mã hóa đối xứng.</details>

---

## 9. WebSocket: khi server cần chủ động nói trước

### 9.1. Vấn đề

M8, Rock Night mở bán. 5.000 người đang nhìn sơ đồ ghế. Khi Minh giữ A1, cả 4.999 người còn lại nên thấy A1 chuyển sang `H` **ngay**, nếu không họ sẽ bấm vào A1 và nhận `409`.

Nhưng HTTP là **client hỏi, server đáp**. Server không có cách nào "gọi" client.

### 9.2. Các cách, và vì sao cách ngây thơ tốn kém

**Cách A: polling** (hỏi định kỳ). Mỗi trình duyệt gọi `GET /events/42/seats` mỗi 2 giây.
- 5.000 người ÷ 2 giây = **2.500 request/giây**, phần lớn trả lời "không có gì mới".
- Vẫn trễ tới 2 giây.

**Cách B: long polling.** Client gửi request, server **giữ request đó lại** tới khi có thay đổi (hoặc hết 30 giây) mới trả lời; client nhận xong lại gửi request mới. Bớt request rỗng, nhưng mỗi thay đổi vẫn tốn một vòng request/response đầy đủ header.

**Cách C: Server-Sent Events (SSE).** Một response HTTP **không bao giờ kết thúc**; server cứ viết thêm từng sự kiện dạng văn bản vào đó. Đơn giản, chạy trên HTTP thường, trình duyệt tự kết nối lại. Nhưng **chỉ một chiều**: server tới client.

**Cách D: WebSocket.** Một kết nối **hai chiều**, giữ mở lâu, hai bên gửi tin nhắn bất cứ lúc nào với chi phí mỗi tin rất nhỏ (header frame chỉ vài byte).

### 9.3. Bắt tay nâng cấp (Upgrade), chạy thật

WebSocket **bắt đầu bằng một HTTP/1.1 request bình thường**, xin đổi giao thức trên chính kết nối TCP đó:

```http
GET /events/42/live HTTP/1.1
Host: api.tickethub.example
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
Sec-WebSocket-Version: 13
```

Nếu đồng ý, server trả `101` và **từ byte tiếp theo**, kết nối không còn là HTTP nữa. Đây là response thật khi gửi đúng request trên (đổi `Host` và path) tới server thử nghiệm công khai `echo.websocket.org`:

```
HTTP/1.1 101 Switching Protocols
upgrade: websocket
connection: Upgrade
sec-websocket-accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
```

`Sec-WebSocket-Accept` được tính theo công thức cố định trong đặc tả (RFC 6455): nối key của client với một chuỗi "thần chú" cố định, băm SHA-1, rồi mã hóa Base64. Bạn tự tính được:

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/** Tính Sec-WebSocket-Accept từ Sec-WebSocket-Key theo RFC 6455. */
public class WsAccept {
  private static final String MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

  static String accept(String key) throws Exception {
    byte[] sha1 =
        MessageDigest.getInstance("SHA-1")
            .digest((key + MAGIC).getBytes(StandardCharsets.US_ASCII));
    return Base64.getEncoder().encodeToString(sha1);
  }

  public static void main(String[] args) throws Exception {
    System.out.println(accept("dGhlIHNhbXBsZSBub25jZQ==")); // s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
  }
}
```

**Vì sao phải có bước này?** Không phải để bảo mật (ai cũng tính được). Nó chứng minh server **thật sự hiểu WebSocket**, chứ không phải một server HTTP thường hay một cache trung gian vô tình trả lời `101`. Key ngẫu nhiên cho mỗi lần cũng ngăn cache trả lại một response cũ.

Sau bắt tay, dữ liệu đi theo **frame WebSocket** (văn bản, nhị phân, ping/pong để kiểm tra kết nối còn sống, close). Frame từ client lên server bắt buộc được "che" (masking) bằng một khóa ngẫu nhiên, để các proxy cũ không hiểu nhầm dữ liệu thành request HTTP rồi cache sai.

### 9.4. Chọn gì cho TicketHub? Và giá phải trả

| | Polling | Long polling | SSE | WebSocket |
|---|---|---|---|---|
| Hướng | Client hỏi | Client hỏi | Server → client | Hai chiều |
| Độ trễ | Tới chu kỳ hỏi | Thấp | Thấp | Thấp |
| Tải server khi ít thay đổi | Cao | Trung bình | Thấp | Thấp |
| Độ phức tạp | Thấp nhất | Trung bình | Thấp | Cao nhất |
| Đi qua proxy, load balancer | Dễ | Dễ | Dễ (HTTP thường) | Cần cấu hình hỗ trợ Upgrade |

Sơ đồ ghế chỉ cần **server báo cho client**; việc giữ ghế vẫn đi bằng `POST` thường. Vì vậy **SSE là ứng viên nghiêm túc** cho M8, không nhất thiết phải WebSocket. Đây là một quyết định đáng ghi ADR.

Giá của mọi kết nối "giữ mở lâu" (cả SSE và WebSocket):
- Server phải giữ hàng nghìn kết nối mở, mỗi cái tốn bộ nhớ và một file descriptor.
- Kết nối **có trạng thái** gắn với một máy app cụ thể. Scale ngang khó hơn: khi Minh giữ A1 ở máy 1, máy 2 làm sao báo cho người đang nối vào máy 2? Thường cần một kênh phát tin chung như Redis pub/sub hoặc message queue ([G4.11](../gd4-backend/11-message-queue.md)).
- Client phải tự xử lý mất kết nối và **kết nối lại**, rồi lấy lại trạng thái đã lỡ.

---

## 10. Gõ URL rồi Enter: cả hành trình với API TicketHub

Giờ ghép mọi thứ lại. Năm 2027, TicketHub đã ở M3 và chạy trên cloud. Lan mở trình duyệt, gõ:

```
https://api.tickethub.example/events/42/seats
```

Tên miền `.example` trong bài là tên giả (mục 3.1); hãy tưởng tượng đó là tên miền thật của TicketHub. Giả sử RTT giữa máy Lan và server là **40 ms**, và đây là **lần đầu** máy Lan gọi tên miền này (không có gì trong cache).

### Bước 1. Trình duyệt hiểu URL

```
https://  api.tickethub.example  /events/42/seats
scheme    host                    path
```

Không ghi port, nên dùng mặc định của `https` là **443**. Nếu Lan gõ `http://` và tên miền đã bật HSTS từ lần trước, trình duyệt tự đổi sang `https://` trước khi gửi gì đi.

### Bước 2. DNS: tên → IP

Tra lần lượt: cache trình duyệt → file `hosts` → cache hệ điều hành → hỏi resolver. Resolver (nếu cũng chưa cache) đi root → `.example`... → máy chủ có thẩm quyền của `tickethub.example`, nhận `A 203.0.113.10` với TTL 300, lưu cache, trả cho máy Lan.
⏱️ Máy Lan → resolver 1 vòng. Nếu resolver phải đi hỏi đủ ba cấp, cộng thêm thời gian đó. Lần sau trong 5 phút: **0 ms**.

### Bước 3. TCP: bắt tay tới `203.0.113.10:443`

SYN → SYN-ACK → ACK (mục 4.2). Hệ điều hành cấp cho trình duyệt một port tạm, ví dụ 51514.
⏱️ **1 RTT = 40 ms.**

### Bước 4. TLS 1.3

ClientHello (SNI `api.tickethub.example`, ALPN `h2, http/1.1`, key share) → ServerHello + chứng chỉ + chữ ký + Finished. Trình duyệt kiểm tra chuỗi chứng chỉ, tên miền, hạn. ALPN chọn `h2`.
⏱️ **1 RTT = 40 ms.**

### Bước 5. HTTP/2 request

Trên kết nối đã mã hóa, trình duyệt mở stream 1, gửi frame HEADERS:

```
:method: GET
:scheme: https
:authority: api.tickethub.example
:path: /events/42/seats
accept: application/json
```

### Bước 6. Phía server (đây là phần bạn viết ở M3)

```
Load balancer (giải mã TLS, chọn một máy app còn khỏe)
   │ HTTP, mạng nội bộ
   ▼
App Spring Boot :8080
   ├─ Web server nhúng (Tomcat) nhận request, giao cho một thread
   ├─ Controller: đọc path → eventId = 42
   ├─ Use case "xem sơ đồ ghế"
   │     └─ lượt giữ hết hạn phải được nhả trước khi đọc (SEAT-03 làm bằng heap;
   │        roadmap M3 dùng Redis với TTL, [G4.10])
   ├─ Repository → PostgreSQL :5432
   │     (mượn một kết nối TCP CÓ SẴN trong pool, không bắt tay lại)
   │     SELECT code, status FROM seats WHERE event_id = 42 ...
   └─ Chuyển kết quả sang JSON
```

⏱️ Thời gian xử lý ở server, giả sử 20 ms (truy vấn có index, [G4.05](../gd4-backend/05-index.md)).

### Bước 7. Response quay về

```
:status: 200
content-type: application/json
cache-control: no-store

{"eventId":42,"rows":[{"row":"A","seats":[{"code":"A1","status":"HELD"}, ...]}]}
```

`no-store` vì trạng thái ghế thay đổi từng giây, không được cache. Dữ liệu đi qua TLS (mã hóa), HTTP/2 (frame DATA), TCP (cắt thành segment, mỗi segment tối đa khoảng 1.460 byte dữ liệu), IP, Wi-Fi, rồi được ráp lại ngược chiều ở máy Lan.
⏱️ **1 RTT = 40 ms** cho request đi và response về (cộng thời gian truyền nếu response lớn).

### Bước 8. Trình duyệt hiển thị

Với một API, trình duyệt hiển thị JSON. Với trang web thật, trình duyệt phân tích HTML, tải thêm CSS/JS (dùng lại **chính kết nối HTTP/2 này**), chạy JS để vẽ sơ đồ ghế.

### Tổng thời gian

| Bước | Lần đầu | Request tiếp theo (kết nối còn mở, DNS đã cache) |
|---|---|---|
| DNS | ≥ 1 vòng tới resolver | 0 |
| TCP | 40 ms | 0 |
| TLS 1.3 | 40 ms | 0 |
| HTTP request/response | 40 ms | 40 ms |
| Xử lý ở server | 20 ms | 20 ms |
| **Tổng** | **≥ 140 ms + DNS** | **60 ms** |

Hai bài học rút ra từ bảng:
1. Với request nhỏ, **số vòng đi-về** quyết định thời gian nhiều hơn tốc độ đường truyền. Giảm RTT (đặt server gần người dùng, CDN, [G9.01](../gd9-system-design/01-scale.md)) và giảm số vòng (dùng lại kết nối, TLS 1.3) hiệu quả hơn mua băng thông.
2. Hơn một nửa thời gian của lần đầu là **thiết lập kết nối**. Dùng lại kết nối là tối ưu rẻ nhất.

Tự đo trên máy bạn với `curl -w` (chạy thật khi viết bài, một lần đo):

```
$ curl -s -o /dev/null -w "dns=%{time_namelookup} tcp=%{time_connect} tls=%{time_appconnect} ttfb=%{time_starttransfer}\n" https://example.com
dns=0.014989 tcp=0.047330 tls=0.264181 ttfb=0.305430
```

Các số là **mốc thời gian cộng dồn** tính từ lúc bắt đầu (giây). Bắt tay TCP = `tcp − dns` ≈ 32 ms, tức khoảng 1 RTT. TLS = `tls − tcp` ≈ 217 ms, lớn hơn hẳn 1 RTT, vì trên máy đó phần mềm diệt virus đứng giữa (mục 8.5) phải tự bắt tay thêm một lần với server thật. Đọc được những con số như vậy là bạn đã biết **khoanh vùng tầng nào chậm**.

---

## 11. Luyện tập

Mọi file Java viết vào một **thư mục nháp ngoài repo** và chạy bằng `java TenFile.java`. Các lệnh mạng ở đây chỉ gửi request tới trang công khai, không gửi thông tin cá nhân nào.

**Quy tắc tự học:** kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải. Đã mở lời giải thì làm lại từ đầu sau 10 phút.

### 11.1. Đọc output curl (15 phút)

Chạy `curl -v https://example.com -o NUL` (Windows) hoặc `-o /dev/null`. Trả lời:
1. IP và port mà curl kết nối tới?
2. Phiên bản HTTP được dùng? Dòng nào cho bạn biết?
3. Status code? Response dùng `Content-Length` hay `Transfer-Encoding`?
4. Có dòng nào cho biết server hỗ trợ HTTP/3 không?

**Kết quả mong đợi:** dòng `Trying [...]:443` hoặc `Connected to example.com (...) port 443`; `ALPN: server accepted ...` và `using HTTP/1.x` (hoặc `HTTP/2` nếu curl của bạn có hỗ trợ); `< HTTP/1.1 200 OK`; `Transfer-Encoding: chunked`; `alt-svc: h3=":443"`.

### 11.2. Tự đi một vòng DNS (20 phút)

Dùng `nslookup -norecurse` để đi từ root xuống, tìm IP của `example.org` (không phải `.com`). Ghi lại từng bước: hỏi ai, nhận được gì.

**Kết quả mong đợi:** root chỉ sang các máy chủ của `.org`; máy chủ `.org` chỉ sang các máy chủ có thẩm quyền của `example.org`; máy chủ có thẩm quyền trả bản ghi `A`/`AAAA`. (Tên máy chủ và IP cụ thể có thể khác thời điểm viết bài.)

<details>
<summary>💡 Gợi ý</summary>

Bước 1: `nslookup -norecurse -type=NS example.org a.root-servers.net`. Trên Windows, `nslookup` có thể in thêm vài dòng `ip6.arpa ...` ở đầu (nó đang tra tên của chính máy chủ bạn hỏi); bỏ qua, tìm các dòng `org nameserver = ...`. Lấy một tên máy chủ trong kết quả làm "server" cho bước tiếp theo. Nếu resolver mặc định của máy bạn báo `timed out`, thêm tên resolver vào cuối lệnh không có `-norecurse`, ví dụ `nslookup example.org 1.1.1.1`, để kiểm tra đáp án cuối.

</details>

### 11.3. Gửi HTTP request bằng tay (30 phút)

Viết `RawHttp.java`: mở `Socket` tới `example.com` port **80** (HTTP không mã hóa), tự viết request dạng chuỗi, gửi đi, in phần header của response. Sau đó **xóa dòng `Host`** và chạy lại.

**Kết quả mong đợi:** lần 1 dòng đầu là `HTTP/1.1 200 OK`; lần 2 là `HTTP/1.1 400 Bad Request`.

<details>
<summary>💡 Gợi ý</summary>

- Mỗi dòng kết thúc bằng `"\r\n"`, và phải có một dòng trống `"\r\n"` sau header.
- Gửi kèm `Connection: close` để server đóng kết nối sau khi trả lời; khi đó `readAllBytes()` sẽ dừng.
- Phần header kết thúc ở vị trí `"\r\n\r\n"` đầu tiên.

</details>

<details>
<summary>🔑 Lời giải</summary>

```java
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Gửi một HTTP/1.1 request "bằng tay" qua một TCP socket thô, rồi in phần header của response. */
public class RawHttp {
  public static void main(String[] args) throws Exception {
    boolean withHost = args.length == 0 || !args[0].equals("--no-host");
    String request =
        "GET / HTTP/1.1\r\n"
            + (withHost ? "Host: example.com\r\n" : "")
            + "Connection: close\r\n"
            + "\r\n"; // dòng trống: hết phần header

    try (Socket socket = new Socket("example.com", 80)) { // DNS + bắt tay TCP xảy ra ở đây
      OutputStream out = socket.getOutputStream();
      out.write(request.getBytes(StandardCharsets.US_ASCII));
      out.flush();

      InputStream in = socket.getInputStream();
      byte[] raw = in.readAllBytes(); // đọc tới khi server đóng kết nối (Connection: close)
      String response = new String(raw, StandardCharsets.ISO_8859_1);
      int endOfHeaders = response.indexOf("\r\n\r\n");
      System.out.println(response.substring(0, endOfHeaders));
      System.out.println("--- " + raw.length + " bytes ---");
    }
  }
}
```

Chạy `java RawHttp.java` rồi `java RawHttp.java --no-host`.

**Giải thích:** `new Socket(host, 80)` làm hai việc của mục 5 và 4: phân giải DNS và bắt tay TCP. Phần còn lại chỉ là ghi và đọc byte. Không có gì "ma thuật" trong HTTP/1.1: nó là văn bản theo quy ước. Thiếu `Host` thì server không biết bạn muốn trang nào trong rất nhiều trang nó phục vụ trên cùng IP, nên trả 400. Dùng `ISO_8859_1` để đọc vì mỗi byte ánh xạ đúng một ký tự, không bao giờ lỗi giải mã. Thử đổi port 80 thành 443: server sẽ không hiểu, vì port 443 chờ bắt tay TLS chứ không chờ văn bản HTTP.

</details>

### 11.4. Tính Sec-WebSocket-Accept (15 phút)

Viết hàm `accept(String key)` theo mô tả ở mục 9.3, **không nhìn code mẫu**. Tự kiểm tra: `accept("dGhlIHNhbXBsZSBub25jZQ==")` phải ra `s3pPLMBiTxaQ9kYGzzhZRbK+xOo=` (đây là ví dụ chính thức trong RFC 6455).

<details>
<summary>💡 Gợi ý</summary>

`MessageDigest.getInstance("SHA-1").digest(...)` trả về 20 byte. Mã hóa **20 byte đó** bằng `Base64.getEncoder()`, không phải mã hóa chuỗi hex của chúng. Key giữ nguyên dạng chuỗi Base64 khi nối, **không** giải mã nó trước.

</details>

### 11.5. Đo và giải thích thời gian (20 phút)

Chạy lệnh `curl -w` ở cuối mục 10 với ba trang công khai khác nhau, mỗi trang 3 lần. Với mỗi lần, tính: thời gian DNS, bắt tay TCP (`tcp − dns`), TLS (`tls − tcp`), chờ server (`ttfb − tls`).

**Kết quả mong đợi để tự đối chiếu:** bắt tay TCP xấp xỉ 1 RTT tới server đó (vài ms tới vài chục ms; trang có máy chủ gần Việt Nam sẽ nhỏ hơn); TLS xấp xỉ 1 RTT nếu không có gì đứng giữa; lần chạy thứ hai, thứ ba thường có DNS nhỏ hơn lần đầu nhờ cache.

<details>
<summary>🔑 Cách đọc kết quả</summary>

- Nếu `tls − tcp` lớn hơn hẳn `tcp − dns` (gấp 3 trở lên), có thể có thứ đứng giữa (phần mềm quét HTTPS, proxy công ty), hoặc server ở xa phải lấy chứng chỉ từ chỗ khác. Kiểm tra issuer bằng `openssl s_client` như mục 8.5.
- Nếu `ttfb − tls` lớn, server chậm xử lý (hoặc trang không có sẵn trong cache của CDN). Đây là phần **code của bạn** chịu trách nhiệm ở M3.
- Nếu `dns` lớn bất thường ở mọi lần, resolver của bạn chậm; thử so sánh với `1.1.1.1`.

</details>

### 11.6. Trên giấy: mất gói (15 phút)

Client gửi 4 segment, mỗi segment 500 byte, byte đầu đánh số 1. Segment thứ **3** bị mất. Viết bảng: mỗi segment tới thì server trả `ack` bao nhiêu, và ứng dụng phía server đọc được tới byte nào. Có đủ 3 ACK lặp để gửi lại nhanh không?

<details>
<summary>🔑 Lời giải</summary>

| Segment tới | Byte | Server trả | Ứng dụng đọc được tới |
|---|---|---|---|
| 1 | 1–500 | ack=501 | 500 |
| 2 | 501–1000 | ack=1001 | 1000 |
| 3 | (mất) | | |
| 4 | 1501–2000 | ack=1001 (lặp lần 1) | 1000 (byte 1501–2000 nằm trong bộ đệm) |

Chỉ có **1** ACK lặp, không đủ 3, nên client không gửi lại nhanh được. Nó phải chờ hết thời gian chờ gửi lại (retransmission timeout) rồi mới gửi lại segment 3. Đó là lý do mất gói **ở cuối** một lượt gửi thường làm chậm hơn mất gói ở giữa. Khi segment 3 tới, server trả `ack=2001` và ứng dụng đọc một lượt tới byte 2000.

</details>

### 11.7. Kể lại (Feynman, 15 phút)

Không nhìn bài, viết ra giấy hành trình "gõ `https://api.tickethub.example/events/42/seats` rồi Enter" với **ít nhất 7 bước**, mỗi bước một câu nói rõ "giải quyết vấn đề gì". Sau đó so với mục 10. Bước nào bạn quên, đọc lại mục tương ứng.

---

## 12. Áp dụng vào TicketHub

M0 không có mạng, nên phần này là **chuẩn bị cho các mốc sau**. Không có code để viết ngay; có các quyết định để bạn suy nghĩ trước và các test case để ghi lại.

### 12.1. M3: REST API

**Quyết định 1: ánh xạ lỗi domain sang status code.** Dùng bảng ở mục 6.6 làm điểm khởi đầu. Cần chốt: `HoldExpiredException` là 409 hay 410? Cả hai đều bảo vệ được: 410 nói rõ "từng có, giờ không còn", 409 nhất quán với các lỗi trạng thái khác. Chọn một, ghi vào tài liệu API (OpenAPI, [G4.02](../gd4-backend/02-openapi-grpc-graphql.md)), và viết test cho nó.

**Quyết định 2: `POST` nào cần `Idempotency-Key`?** Ít nhất là giữ ghế và xác nhận đặt vé, vì đó là hai request khách hay bấm lại khi mạng chậm, và SEAT-04 đã yêu cầu "xác nhận hai lần không tạo hai booking". Phương án thay thế: thiết kế `PUT /holds/{holdId}/confirmation` (idempotent sẵn theo ngữ nghĩa). Cân nhắc trong [G4.12](../gd4-backend/12-idempotency-retry.md).

**Quyết định 3: timeout.** Mỗi lời gọi ra ngoài (PostgreSQL, Redis, cổng thanh toán ở M7) phải có **timeout kết nối** và **timeout đọc**. Không có timeout, một server bên kia treo sẽ giữ thread của bạn mãi. Ghi giá trị và lý do vào cấu hình, không viết cứng trong code.

**Test case nên có ở M3** (dạng Given–When–Then, chạy bằng integration test, [G5.03](../gd5-kiem-thu/03-integration-test.md)):

| # | Given | When | Then |
|---|---|---|---|
| 1 | A1 trống | `POST /events/42/holds` với `["A1"]` | `201`, có header `Location` |
| 2 | A1 đang được giữ | `POST` giữ A1 | `409`, body nói rõ ghế nào không trống |
| 3 | — | `POST` với mã ghế `Z100` | `400` |
| 4 | — | `GET /events/999/seats` (không tồn tại) | `404` |
| 5 | Lượt giữ đã hết hạn | `POST` xác nhận | `409` hoặc `410` (theo quyết định 1) |
| 6 | Đã xác nhận với key K | Gửi lại `POST` xác nhận cùng key K | Trả lại đúng kết quả lần đầu, không tạo booking thứ hai |
| 7 | — | `POST` thiếu `Content-Type: application/json` | `415 Unsupported Media Type` |

### 12.2. M5: Docker

Container có mạng riêng. `localhost` **bên trong** container app là chính container đó, không phải máy bạn và không phải container PostgreSQL. App phải gọi database bằng tên dịch vụ, ví dụ `postgres:5432`, do Docker tự phân giải bằng một DNS nội bộ ([G6.01](../gd6-devops/01-docker.md)). Đây là lỗi số một khi mới Docker hóa.

### 12.3. M7: HTTPS và header bảo mật

- Chứng chỉ gia hạn **tự động**; đặt cảnh báo trước khi hết hạn.
- Bật HSTS; chuyển hướng mọi `http://` sang `https://` bằng `301`.
- Không bao giờ tắt kiểm tra chứng chỉ khi gọi cổng thanh toán, kể cả "tạm thời" (mục 8.5).

### 12.4. M8: sơ đồ ghế thời gian thực

Viết **ADR** "Cập nhật sơ đồ ghế theo thời gian thực". Các phương án: polling (đơn giản, tải cao), SSE (một chiều, đủ dùng), WebSocket (hai chiều, phức tạp hơn). Tiêu chí: số người xem đồng thời (lấy từ yêu cầu phi chức năng ở M1), độ trễ chấp nhận được, cách scale khi có nhiều máy app. Gợi ý từ mục 9.4: bắt đầu từ SSE, chỉ chọn WebSocket nếu có nhu cầu client gửi lên liên tục.

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Trả `200 OK` kèm `{"error": "..."}` | Client, proxy, công cụ giám sát đều tin là thành công | Dùng đúng status code (mục 6.6) |
| Dùng `GET` để thay đổi dữ liệu | Có thể bị tự gửi lại, bị cache, bị bot gọi | `GET` chỉ đọc; thay đổi dùng `POST`/`PUT`/`PATCH`/`DELETE` |
| Nhầm `401` và `403` | Client không biết nên đăng nhập lại hay thôi | 401: chưa xác thực; 403: đã biết bạn là ai nhưng không có quyền |
| Tự động thử lại `POST` khi lỗi mạng | Request đầu có thể đã chạy, thử lại tạo bản ghi trùng | Chỉ thử lại request idempotent, hoặc dùng `Idempotency-Key` |
| Mở kết nối mới cho mỗi câu SQL | Tốn 1 RTT bắt tay mỗi lần; cạn port tạm vì TIME_WAIT | Connection pool (mục 4.4, 4.6) |
| Gọi ra ngoài không có timeout | Một bên treo kéo cả app treo | Luôn đặt timeout kết nối và timeout đọc |
| Tắt kiểm tra chứng chỉ để "sửa" lỗi PKIX | Mở cửa cho tấn công đứng giữa | Sửa trust store (mục 8.5) |
| Đổi IP server mà không hạ TTL DNS trước | Khách vẫn vào máy cũ tới hết TTL | Hạ TTL vài ngày trước khi đổi |
| Nghĩ HTTP/2 hết hoàn toàn tắc đầu hàng | Vẫn tắc ở tầng TCP khi mất gói | Hiểu giới hạn; HTTP/3 (QUIC) mới gỡ được |
| Gọi `localhost` từ container để tới database | `localhost` là chính container đó | Dùng tên dịch vụ trong mạng Docker |
| Nhầm TTL của IP với TTL của DNS | Hai khái niệm khác nhau, trùng tên | IP TTL: số chặng router còn được đi; DNS TTL: số giây được cache |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Gõ một URL vào trình duyệt rồi Enter thì chuyện gì xảy ra?</summary>

Trả lời theo khung của mục 10, **từng tầng một**, và nói được mỗi bước giải quyết vấn đề gì:
1. Phân tích URL (scheme, host, port mặc định, path); HSTS có thể đổi `http` thành `https`.
2. DNS: các lớp cache, rồi resolver đi root → TLD → máy chủ có thẩm quyền; kết quả được cache theo TTL.
3. TCP: bắt tay 3 bước tới IP:443, tốn 1 RTT.
4. TLS 1.3: ClientHello (SNI, ALPN, key share) → ServerHello, chứng chỉ, chữ ký; client kiểm tra chuỗi chứng chỉ, tên miền, hạn; tốn 1 RTT.
5. HTTP/2: frame HEADERS trên stream 1.
6. Server: load balancer, app, database (qua connection pool), tạo response.
7. Response đi ngược lại; trình duyệt phân tích HTML, tải tài nguyên phụ trên cùng kết nối, chạy JS, vẽ trang.

Điểm cộng: ước lượng thời gian theo RTT và chỉ ra rằng dùng lại kết nối loại bỏ được các bước 2–4 cho request sau.

</details>

<details>
<summary><b>Q2.</b> Vì sao TCP cần bắt tay 3 bước, không phải 2?</summary>

(1) Mỗi bên có số thứ tự ban đầu riêng, và **cả hai** phải được bên kia xác nhận; bắt tay 2 bước chỉ xác nhận số của client. (2) Chặn một SYN cũ bị trễ trong mạng tạo ra kết nối "ma": với 3 bước, client nhận SYN-ACK cho một SYN nó không gửi lúc này sẽ trả RST. Vẽ được sơ đồ với `seq`/`ack` cụ thể (mục 4.2) là trả lời rất thuyết phục.

</details>

<details>
<summary><b>Q3.</b> HTTP/1.1, HTTP/2 và HTTP/3 khác nhau thế nào?</summary>

HTTP/1.1: văn bản, một request tại một thời điểm trên mỗi kết nối, trình duyệt mở khoảng 6 kết nối mỗi tên miền. HTTP/2: nhị phân, nhiều stream xen kẽ trên một kết nối, nén header bằng HPACK; vẫn bị tắc đầu hàng ở tầng TCP khi mất gói. HTTP/3: chạy trên QUIC (UDP), xếp thứ tự theo từng stream nên mất gói không chặn stream khác, bắt tay gộp với TLS 1.3, giữ kết nối khi đổi mạng. Ngữ nghĩa (method, status, header) giữ nguyên qua cả ba.

</details>

<details>
<summary><b>Q4.</b> HTTPS bảo vệ được gì và không bảo vệ được gì?</summary>

Bảo vệ: nội dung (kể cả path, header, body) khỏi bị đọc và sửa trên đường truyền, và xác thực server qua chứng chỉ. **Không** bảo vệ: IP đích và (thường) tên miền trong SNI vẫn lộ ra cho nhà mạng; dữ liệu khi đã tới server (server bị hack thì HTTPS vô nghĩa); máy client đã bị cài root CA lạ (như phần mềm quét HTTPS); lỗi logic của ứng dụng (OWASP, M7).

</details>

<details>
<summary><b>Q5.</b> Khi nào dùng WebSocket, khi nào dùng SSE hay polling?</summary>

Polling: dữ liệu ít thay đổi, chấp nhận trễ, cần đơn giản. SSE: server cần đẩy dữ liệu một chiều (thông báo, sơ đồ ghế), chạy trên HTTP thường, tự kết nối lại. WebSocket: cần hai chiều liên tục, độ trễ thấp (chat, game, cộng tác thời gian thực). Luôn nhắc giá của kết nối giữ mở lâu: tốn tài nguyên mỗi kết nối, khó scale ngang, phải xử lý kết nối lại.

</details>

<details>
<summary><b>Q6.</b> Người dùng báo "không vào được trang". Bạn khoanh vùng thế nào?</summary>

Đi từ dưới lên, mỗi tầng một lệnh: `nslookup tên-miền` (DNS có trả IP không, IP có đúng không) → kết nối TCP tới port (`curl -v` dừng ở `Trying` là không bắt tay được: firewall, server sập) → TLS (`openssl s_client`: chứng chỉ hết hạn, sai tên, bị chặn giữa đường) → HTTP (`curl -v`: status code nào, 502/504 là load balancer không gọi được app). Kết hợp `curl -w` để biết bước nào chậm. Hỏi thêm: lỗi xảy ra với mọi người hay chỉ một mạng (cache DNS, proxy công ty)?

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Bốn tầng: ứng dụng (HTTP, DNS) → giao vận (TCP, UDP, có **port**) → mạng (IP, có **địa chỉ IP**, giữ nguyên cả đường) → liên kết (Wi-Fi, Ethernet, đổi theo từng chặng). Mỗi tầng bọc tầng trên bằng header riêng.
- DNS đổi tên thành IP bằng cách hỏi từ root → TLD → máy chủ có thẩm quyền; mọi tầng đều cache theo TTL.
- TCP: bắt tay 3 bước (1 RTT) để thống nhất số thứ tự; ACK cộng dồn; mất gói thì gửi lại; một gói kẹt làm cả dòng chờ (tắc đầu hàng).
- HTTP/1.1: văn bản, request line + header + dòng trống + body; `Host` bắt buộc; stateless; một request tại một thời điểm mỗi kết nối.
- HTTP/2: frame nhị phân, nhiều stream trên một kết nối, nén header; vẫn tắc ở tầng TCP. HTTP/3 chạy trên QUIC để gỡ nốt.
- TLS 1.3: thỏa thuận khóa phiên tạm thời (Diffie–Hellman), chứng chỉ + chữ ký để xác thực server, rồi mã hóa đối xứng; 1 RTT.
- WebSocket: bắt đầu bằng HTTP `Upgrade`, server trả `101`, sau đó là kênh hai chiều. Chỉ cần server đẩy một chiều thì cân nhắc SSE.
- Lần đầu gọi một API tốn khoảng 3 RTT + DNS; dùng lại kết nối thì chỉ còn 1 RTT.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Một kết nối TCP được định danh bằng gì? | Bộ bốn: IP nguồn, port nguồn, IP đích, port đích |
| `ack=1001` nghĩa là gì? | Đã nhận liền mạch tới byte 1000, chờ byte 1001 |
| Hai lý do bắt tay 3 bước? | Xác nhận số thứ tự của cả hai chiều; chặn SYN cũ tạo kết nối ma |
| Bước nào trong DNS trả lời "Non-authoritative"? | Resolver trả từ cache hoặc từ kết quả nó đi hỏi, không phải chủ tên miền |
| HTTP/1.1 thiếu `Host` thì sao? | `400 Bad Request` |
| Khác nhau giữa 401 và 403? | 401: chưa xác thực; 403: đã xác thực nhưng không có quyền |
| Method nào idempotent? | GET, HEAD, PUT, DELETE (POST thì không) |
| HTTP/2 multiplexing là gì? | Nhiều stream xen kẽ frame trên một kết nối TCP |
| HTTP/2 còn vấn đề gì? | Mất một gói TCP thì mọi stream cùng chờ |
| ALPN dùng để làm gì? | Thỏa thuận phiên bản HTTP ngay trong bắt tay TLS |
| SNI dùng để làm gì? | Báo tên miền cần gọi để server chọn đúng chứng chỉ |
| Vì sao TLS dùng mã hóa đối xứng cho dữ liệu? | Nhanh hơn nhiều; bất đối xứng chỉ dùng lúc bắt tay |
| `PKIX path building failed` thường do đâu? | Trust store của JDK không có root CA đã ký chứng chỉ nhận được |
| WebSocket bắt đầu thế nào? | HTTP request có `Upgrade: websocket`, server trả `101 Switching Protocols` |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao lần đầu mở app TicketHub thì chậm hơn những lần bấm sau?"** Nếu bạn nói được ý "phải tra danh bạ, gọi điện bắt máy, đổi chìa khóa niêm phong, rồi mới hỏi được câu đầu tiên; những lần sau đường dây vẫn đang mở", là bạn đã hiểu bài.

### 15.4. Luyện thêm

- Đọc từng bước trong kho [github.com/alex/what-happens-when](https://github.com/alex/what-happens-when) và đánh dấu những phần bài này chưa nói tới (bàn phím, ARP, vẽ trang).
- Cài Wireshark, lọc `tcp.port == 443`, mở một trang web và tìm ba gói SYN, SYN-ACK, ACK, rồi gói `Client Hello`. Đối chiếu `seq`/`ack` với mục 4.2 (Wireshark mặc định hiển thị số thứ tự **tương đối**, bắt đầu từ 0).

## Đọc thêm

- *High Performance Browser Networking* (Ilya Grigorik), đọc miễn phí tại hpbn.co: chương "Building Blocks of TCP", "Transport Layer Security (TLS)", "HTTP/2", "WebSocket". Sách viết trước khi HTTP/3 ra đời, phần còn lại vẫn đúng.
- *Computer Networking: A Top-Down Approach* (Kurose & Ross): chương 2 (tầng ứng dụng: HTTP, DNS) và chương 3 (tầng giao vận: TCP, UDP).
- MDN Web Docs: "An overview of HTTP", "HTTP response status codes", "The WebSocket API".
- Các đặc tả gốc khi cần tra chính xác: RFC 9110 (ngữ nghĩa HTTP), RFC 9112 (HTTP/1.1), RFC 9113 (HTTP/2), RFC 9114 (HTTP/3), RFC 9293 (TCP), RFC 8446 (TLS 1.3), RFC 6455 (WebSocket), RFC 1034/1035 (DNS).
