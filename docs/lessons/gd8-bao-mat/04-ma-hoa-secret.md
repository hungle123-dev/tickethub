# G8.04 — Hash mật khẩu, mã hóa, quản lý secret

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2–3 giờ · Áp dụng M7: 1–2 buổi |
| **Cần biết trước** | [G0.16 Mạng máy tính](../gd0-nen-tang/16-mang-may-tinh.md) (phần TLS) · [G8.02 Xác thực](02-authentication.md) (JWT, mật khẩu) · [G1.01 Git cơ bản](../gd1-cong-cu/01-git-co-ban.md) (commit, lịch sử) · lab Express về xác thực bạn đã làm (bcrypt, JWT HMAC, `alg: none`, dò secret yếu) |
| **Dùng cho** | **M7**: lưu mật khẩu, khóa ký JWT, secret webhook thanh toán, mã hóa dữ liệu cá nhân · M5 secret trong CI/CD · [G8.05](05-bao-mat-api-supply-chain.md) xác minh chữ ký webhook |
| **Roadmap** | GĐ8 — Hashing mật khẩu (bcrypt/argon2), mã hóa dữ liệu nhạy cảm, quản lý secret (Vault, secret manager), không commit secret |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** encoding, hash, HMAC, mã hóa đối xứng, mã hóa bất đối xứng và chữ ký số, và **chọn đúng** công cụ cho một tình huống cụ thể.
2. **Giải thích bằng số liệu** vì sao SHA-256 không dùng để lưu mật khẩu, salt chặn được gì và không chặn được gì, và vì sao bcrypt/Argon2id cố ý chậm.
3. **Viết và chạy** code Java dùng JDK thuần cho SHA-256, PBKDF2, HMAC-SHA256, AES-GCM, Ed25519, và so sánh chữ ký bằng `MessageDigest.isEqual`.
4. **Phát hiện** hai lỗi mã hóa kinh điển: dùng chế độ ECB và dùng lại nonce của GCM, bằng cách tự chạy ví dụ tấn công.
5. **Mô tả** envelope encryption và vai trò của KMS, Vault, secret manager; **lên kế hoạch** xoay vòng (rotate) một secret không gây gián đoạn.
6. **Xử lý đúng thứ tự** khi một secret lọt vào lịch sử Git, và giải thích vì sao "xóa file rồi commit" là không đủ.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Năm công cụ hay bị nhầm ──► 3. Lưu mật khẩu
                                                     │
 6. HMAC & so sánh hằng định ◄── 5. Bất đối xứng ◄── 4. Mã hóa đối xứng (AES-GCM)
       │
       ▼
 7. TLS (ôn lại) ──► 8. Mã hóa khi lưu, envelope ──► 9. Quản lý secret
                                                          │
 12. Áp dụng M7 ◄── 11. Luyện tập ◄── 10. Secret lọt vào Git
       │
       ▼
 13. Sai lầm ──► 14. Phỏng vấn ──► 15. Ôn tập
```

---

## 1. Bài toán: ba câu hỏi mà mọi hệ thống có tiền đều phải trả lời

Đến M7, TicketHub có tài khoản khách hàng, có cổng thanh toán, có số điện thoại và email của hàng nghìn người. Hãy tưởng tượng ba buổi sáng xấu trời:

1. **Bản backup PostgreSQL bị lộ.** Một nhân viên để file `tickethub-2027-03-01.sql.gz` trên một bucket công khai. Mọi người trên Internet tải được. Trong bảng `users` có cột `password`. Mật khẩu của khách có bị lộ theo không? Những khách dùng chung mật khẩu đó cho Gmail và ngân hàng thì sao?
2. **Khách mua vé bằng Wi-Fi quán cà phê.** Ai đó cùng mạng bật công cụ bắt gói tin. Họ có đọc được mật khẩu, token, thông tin thanh toán không?
3. **File `.env` lên GitHub.** Bạn commit nhầm, trong đó có `PAYMENT_API_KEY=sk_live_...`. Bạn phát hiện, xóa file, commit tiếp. Đã an toàn chưa?

Ba câu hỏi này ứng với ba mảng của bài:

| Câu hỏi | Mảng | Công cụ chính |
|---|---|---|
| Dữ liệu **nằm yên** (DB, backup, ổ đĩa) bị đọc trộm | Hash mật khẩu, mã hóa khi lưu (at rest) | bcrypt/Argon2id, AES-GCM, KMS |
| Dữ liệu **đang đi** trên mạng bị nghe lén hoặc sửa | Mã hóa khi truyền (in transit) | TLS |
| **Chìa khóa** của mọi thứ trên bị lộ | Quản lý secret | Secret manager, rotation, secret scanning |

Một điều cần nói trước: **mã hóa không làm vấn đề biến mất, nó dời vấn đề sang chiếc chìa khóa**. Mã hóa cột số điện thoại bằng AES mà khóa AES nằm ngay trong `application.yml` cùng repo thì kẻ lấy được repo vẫn đọc được hết. Vì vậy phần quản lý secret (mục 9) quan trọng ngang phần thuật toán.

---

## 2. Năm công cụ hay bị nhầm với nhau

### 2.1. Năm hình ảnh đời thường

| Công cụ | Hình ảnh | Ai đảo ngược được? |
|---|---|---|
| **Encoding** (Base64, URL encoding, hex) | Viết lại tin nhắn bằng mã Morse. Ai có bảng Morse cũng đọc được | **Mọi người** |
| **Hash** (SHA-256) | Lấy **dấu vân tay**. Từ người ra vân tay thì dễ, từ vân tay dựng lại người thì không | **Không ai** |
| **HMAC** (HMAC-SHA256) | Vân tay được đóng **con dấu riêng** của hai bên. Chỉ người có con dấu mới tạo được dấu đúng | Không đảo ngược; ai có khóa thì **kiểm tra** được |
| **Mã hóa đối xứng** (AES) | **Két sắt** một chìa. Ai có chìa thì vừa khóa vừa mở được | Ai có **khóa** |
| **Mã hóa bất đối xứng / chữ ký số** (RSA, Ed25519) | **Hòm thư có khe**: ai cũng bỏ thư vào được, chỉ chủ nhà có chìa mở. Hoặc **chữ ký tay**: chỉ một người ký được, ai cũng so được với mẫu chữ ký | Ai có **khóa bí mật** |

### 2.2. Xem tận mắt

Lưu vào file nháp ngoài repo (ví dụ `BaDieuKhacNhau.java`) rồi chạy `java BaDieuKhacNhau.java`:

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;

public class BaDieuKhacNhau {
  public static void main(String[] args) throws Exception {
    String pw = "rocknight2027";

    // 1. Encoding: ai cũng đảo ngược được
    String b64 = Base64.getEncoder().encodeToString(pw.getBytes(StandardCharsets.UTF_8));
    System.out.println("Base64      : " + b64);
    String back = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    System.out.println("Giải Base64 : " + back);

    // 2. Hash: một chiều, cùng đầu vào thì cùng đầu ra
    System.out.println("SHA-256     : " + sha256Hex(pw));
    System.out.println("SHA-256 lần 2: " + sha256Hex(pw));
    System.out.println("Đổi 1 ký tự : " + sha256Hex("rocknight2028"));
  }

  static String sha256Hex(String s) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
  }
}
```

Kết quả (đã chạy thật):

```
Base64      : cm9ja25pZ2h0MjAyNw==
Giải Base64 : rocknight2027
SHA-256     : 728542e0f05d24e26a5af65a4808df127fc107ae1c7d47159785d224d902ac72
SHA-256 lần 2: 728542e0f05d24e26a5af65a4808df127fc107ae1c7d47159785d224d902ac72
Đổi 1 ký tự : d74cc5cab85d05fa9c43d37f659229de5428664bd415d68425c772dac519f09d
```

> 💡 Trên Windows, nếu chữ tiếng Việt hiện thành dấu `?`, chạy `java -Dstdout.encoding=UTF-8 BaDieuKhacNhau.java`.

Ba điều cần đọc ra từ kết quả:

- **Base64 không giấu gì cả.** Chuỗi `cm9ja25p...` trông "bí ẩn" nhưng một dòng code là đọc lại được. Base64 sinh ra để **chở byte qua kênh chỉ nhận chữ** (header HTTP, JSON, email), không phải để bảo mật. Payload của JWT trong lab Express cũng chỉ là Base64URL: ai cầm token đều đọc được nội dung, chỉ không **sửa** được vì có chữ ký.
- **Hash tất định:** cùng đầu vào luôn ra cùng đầu ra. Nhờ vậy ta **kiểm tra** được mà không cần lưu bản gốc.
- **Hiệu ứng thác đổ (avalanche):** đổi `7` thành `8` làm thay đổi khoảng một nửa số bit của kết quả, không có quan hệ gì nhìn thấy được với hash cũ.

### 2.3. Ba tính chất của một hàm hash mật mã

Một hàm hash như SHA-256 nhận dữ liệu dài bao nhiêu cũng được và trả về đúng 32 byte. Để dùng được trong bảo mật, nó cần:

| Tính chất | Nghĩa là | Nếu thiếu thì |
|---|---|---|
| Chống tìm ngược (preimage resistance) | Biết hash `h`, không tìm được `x` sao cho `hash(x) = h` nhanh hơn thử mò | Hash mật khẩu trở thành bản rõ |
| Chống tìm ngược thứ hai (second preimage) | Biết `x`, không tìm được `x'` khác mà cùng hash | Kẻ xấu thay file tải về bằng file khác cùng checksum |
| Chống va chạm (collision resistance) | Không tìm được **bất kỳ** cặp `x ≠ y` nào cùng hash | Giả mạo chứng chỉ, chữ ký (đã xảy ra thật với MD5 và SHA-1) |

MD5 và SHA-1 đã **gãy** tính chống va chạm (năm 2017, Google và CWI công bố hai file PDF khác nhau có cùng SHA-1, gọi là SHAttered). Dùng SHA-256 trở lên cho mục đích mới.

Lưu ý tinh tế: "không tìm ngược được" chỉ có ý nghĩa khi **đầu vào có rất nhiều khả năng**. Nếu đầu vào là mật khẩu `123456` thì không cần tìm ngược, chỉ cần **đoán rồi hash thử**. Đó là toàn bộ chủ đề của mục 3.

> ✅ **Tự kiểm tra 2:** chọn công cụ cho từng việc. (a) Đưa ảnh QR vé vào JSON. (b) Kiểm tra file `apache-maven-3.10.2-bin.zip` tải về không bị hỏng. (c) Lưu số điện thoại khách để nhân viên hỗ trợ gọi lại. (d) Cổng thanh toán chứng minh webhook là của họ. (e) Keycloak phát token để nhiều service khác nhau tự kiểm tra mà không cần biết bí mật của Keycloak.
> <details><summary>Đáp án</summary>(a) Encoding (Base64), vì JSON chỉ chở chữ; không có gì cần giấu. (b) Hash (SHA-256), so với checksum công bố. Maven Wrapper có sẵn tùy chọn <code>distributionSha256Sum</code> cho việc này, xem G8.05. (c) Mã hóa đối xứng (AES-GCM), vì cần đọc lại bản gốc. (d) HMAC với secret chung giữa hai bên (mục 6 và G8.05). (e) Chữ ký số bất đối xứng (RS256/ES256): Keycloak ký bằng khóa bí mật, các service kiểm bằng khóa công khai (mục 5).</details>

---

## 3. Lưu mật khẩu

### 3.1. Mật khẩu chỉ cần được **kiểm tra**, không cần **đọc lại**

Khi khách đăng nhập, server chỉ cần trả lời "đúng hay sai". Không có lúc nào server cần biết mật khẩu gốc là gì. Vậy đừng giữ thứ mình không cần: lưu một **dấu vân tay** của mật khẩu, lúc đăng nhập thì lấy vân tay của thứ khách gõ rồi so.

Vì sao không mã hóa (AES) mật khẩu? Vì mã hóa thì **giải được**. Khóa AES phải nằm đâu đó trên server; kẻ chiếm được server lấy luôn khóa và đọc hết. Hash thì không có khóa nào để lấy.

### 3.2. Cách ngây thơ: SHA-256 không salt

Giả sử TicketHub lưu `sha256(password)`. Bản backup lộ. Kẻ tấn công có danh sách mật khẩu phổ biến (từ các vụ lộ dữ liệu trước; danh sách nổi tiếng `rockyou.txt` có khoảng 14 triệu mật khẩu thật). Họ làm thế này:

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

/** Kẻ tấn công có bảng users bị lộ (hash SHA-256 không salt) và một danh sách mật khẩu phổ biến. */
public class DoMatKhau {
  record LeakedRow(String email, String hash) {}

  public static void main(String[] args) throws Exception {
    List<LeakedRow> leaked =
        List.of(
            new LeakedRow("an@example.com", sha256Hex("123456")),
            new LeakedRow("binh@example.com", sha256Hex("matkhau")),
            new LeakedRow("chi@example.com", sha256Hex("123456")),
            new LeakedRow("dung@example.com", sha256Hex("Xq7!vR2#pLm9@wZ4")));

    List<String> wordlist = List.of("password", "123456", "qwerty", "matkhau", "iloveyou");

    for (LeakedRow row : leaked) {
      String found = "(không tìm thấy)";
      for (String guess : wordlist) {
        if (sha256Hex(guess).equals(row.hash())) {
          found = guess;
          break;
        }
      }
      System.out.printf("%-18s %s...  ->  %s%n", row.email(), row.hash().substring(0, 12), found);
    }
  }

  static String sha256Hex(String s) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
  }
}
```

Kết quả:

```
an@example.com     8d969eef6eca...  ->  123456
binh@example.com   6445e373d7fc...  ->  matkhau
chi@example.com    8d969eef6eca...  ->  123456
dung@example.com   1a2760992865...  ->  (không tìm thấy)
```

Hai vấn đề lộ ra cùng lúc:

1. **Đoán được:** ba trên bốn người dùng mật khẩu nằm trong danh sách, nên bị dò ra ngay.
2. **Trùng hash lộ ra trùng mật khẩu:** `an` và `chi` có hash giống hệt nhau. Kẻ tấn công không cần dò cũng biết hai người này dùng chung mật khẩu. Dò được một người là có luôn người kia.

Chỉ `dung`, người dùng mật khẩu dài và ngẫu nhiên, là sống sót. Nhưng bạn không thể bắt mọi khách hàng làm như `dung`. Hệ thống phải bảo vệ được cả những người dùng `123456` ở mức tốt nhất có thể.

### 3.3. "Nhưng thử từng cái thì lâu lắm chứ?" Hãy đếm

SHA-256 được thiết kế để **nhanh**, vì nó dùng để băm file hàng GB, kiểm tra gói tin, ký dữ liệu. Nhanh là ưu điểm ở mọi chỗ, **trừ** lưu mật khẩu.

- Đo bằng Java trên **một lõi CPU** của một laptop phổ thông: khoảng **1,5 triệu** SHA-256 mỗi giây (với đầu vào ngắn).
- Kẻ tấn công không dùng Java mà dùng **GPU** và công cụ chuyên dụng như hashcat. Theo số liệu benchmark hashcat được công bố cho một card đồ họa cao cấp (RTX 4090), con số vào khoảng **22 tỷ** SHA-256 mỗi giây.

Áp vào một mật khẩu 8 ký tự chữ thường (`a`–`z`):

```
Số khả năng:  26^8 = 208.827.064.576   (khoảng 2,1 × 10^11)
Thời gian:    2,1 × 10^11 / 2,2 × 10^10  ≈  9,5 giây
```

**Chín giây rưỡi cho toàn bộ không gian**, chưa cần đến danh sách mật khẩu phổ biến. Kẻ tấn công không cần đảo ngược SHA-256; tốc độ đoán đã đủ thay cho việc đảo ngược.

### 3.4. Rainbow table và salt

Còn tệ hơn: vì `sha256("123456")` ở mọi hệ thống trên thế giới đều ra cùng một giá trị, người ta **tính sẵn** bảng tra "hash → mật khẩu" cho hàng tỷ mật khẩu, một lần, rồi dùng mãi. Dạng nén khéo của bảng này gọi là **rainbow table**. Có bảng rồi thì việc dò chỉ còn là tra cứu.

**Salt** chặn đúng chuyện này. Salt là một chuỗi **ngẫu nhiên** (16 byte là đủ), sinh riêng cho **mỗi người dùng** lúc đặt mật khẩu, lưu **công khai** ngay cạnh hash:

```
lưu = salt + hash(salt + password)

an : salt = 9f3a…  hash = sha256(9f3a… + "123456") = 41c0…
chi: salt = 07be…  hash = sha256(07be… + "123456") = d29a…     ← khác hẳn của an
```

Salt cho ta ba thứ:

| Salt chặn được | Vì sao |
|---|---|
| Rainbow table tính sẵn | Bảng tính sẵn không thể bao gồm mọi salt có thể có (2¹²⁸ giá trị) |
| Lộ "ai dùng chung mật khẩu" | Cùng mật khẩu, khác salt, ra hash khác |
| Tấn công **một lần cho cả bảng** | Kẻ tấn công phải dò **riêng từng người**: mỗi lần hash chỉ thử được một phỏng đoán cho một salt |

Và một thứ salt **không** chặn:

| Salt KHÔNG chặn được | Vì sao |
|---|---|
| Dò **một** người cụ thể | Salt nằm ngay trong DB bị lộ. Muốn dò mật khẩu của `an` thì cứ lấy salt của `an` ghép vào từng phỏng đoán, vẫn với tốc độ 22 tỷ lần mỗi giây |

Vì thế "SHA-256 + salt" vẫn **chưa đủ**. Ta cần làm cho **mỗi lần đoán đắt**.

### 3.5. Hash cố ý chậm: key stretching

Ý tưởng: thay vì hash một lần, làm một phép tính **đắt có chủ đích**, mất cỡ vài trăm mili giây trên server. Với người dùng thật, đăng nhập chậm thêm nửa giây không ai để ý. Với kẻ tấn công cần thử hàng tỷ phỏng đoán, mỗi phỏng đoán đắt gấp hàng chục nghìn lần là thảm họa.

Hình ảnh đời thường: ổ khóa số của va-li. Chủ va-li xoay đúng số một lần. Kẻ trộm phải thử 1.000 tổ hợp. Nếu ổ khóa được làm sao cho mỗi lần thử phải chờ 3 giây, chủ va-li chỉ chậm 3 giây, còn kẻ trộm mất gần một tiếng thay vì vài giây.

Có bốn thuật toán được chấp nhận rộng rãi:

| Thuật toán | Ra đời | Cách làm chậm | Tham số chính | Mức tối thiểu OWASP khuyến nghị |
|---|---|---|---|---|
| **Argon2id** | 2015 (thắng Password Hashing Competition) | Tốn **CPU và bộ nhớ** | `m` bộ nhớ, `t` số lượt, `p` số luồng | m = 19 MiB, t = 2, p = 1 |
| **scrypt** | 2009 | CPU và bộ nhớ | `N`, `r`, `p` | N = 2¹⁷, r = 8, p = 1 |
| **bcrypt** | 1999 | CPU (thiết lập khóa Blowfish lặp 2^cost lần) | `cost` | cost ≥ 10 |
| **PBKDF2** | 2000 | CPU (lặp HMAC nhiều lần) | số vòng lặp | 600.000 vòng với HMAC-SHA256 |

(Số liệu theo OWASP Password Storage Cheat Sheet; con số này được cập nhật theo phần cứng, khi áp dụng hãy đọc lại bản mới nhất.)

**Vì sao "tốn bộ nhớ" lại quan trọng?** GPU mạnh vì có hàng nghìn lõi nhỏ chạy song song, nhưng mỗi lõi có **rất ít** bộ nhớ nhanh. Nếu mỗi lần đoán bắt buộc phải dùng 19 MiB RAM, GPU không thể chạy hàng nghìn phỏng đoán cùng lúc nữa. bcrypt chỉ dùng khoảng 4 KB nên GPU song song hóa dễ hơn so với Argon2id; PBKDF2 gần như không dùng bộ nhớ nên yếu nhất trước GPU. Đó là lý do thứ tự ưu tiên thường được khuyên là **Argon2id → scrypt → bcrypt → PBKDF2** (PBKDF2 chủ yếu dùng khi bắt buộc theo chuẩn FIPS).

Quay lại phép tính ở 3.3 với bcrypt. Cùng nguồn benchmark hashcat trên RTX 4090, bcrypt cost 5 vào khoảng **184 nghìn** lần mỗi giây. Mỗi bậc cost tăng thì chậm gấp đôi, nên cost 12 chậm hơn cost 5 là 2⁷ = 128 lần, còn khoảng **1,4 nghìn** lần mỗi giây:

```
Mật khẩu 8 chữ thường, bcrypt cost 12:
2,1 × 10^11 / 1,4 × 10^3  ≈  1,5 × 10^8 giây  ≈  4,6 năm (một GPU, một tài khoản)
```

Từ **9,5 giây** lên **khoảng 4,6 năm**. Đó là toàn bộ giá trị của hash chậm. Nói thật: mật khẩu nằm trong danh sách phổ biến như `123456` thì vẫn bị đoán ra ở vài lần thử đầu, hash chậm cỡ nào cũng vậy. Vì thế hash chậm phải đi kèm chính sách **chặn mật khẩu đã từng bị lộ** lúc đăng ký (xem [G8.02](02-authentication.md)).

### 3.6. Tự chạy một hash chậm bằng JDK: PBKDF2

bcrypt và Argon2 cần thư viện ngoài (Spring Security, BouncyCastle). PBKDF2 thì JDK có sẵn, đủ để bạn **thấy** cơ chế salt + số vòng lặp + chuỗi lưu tự mô tả:

```java
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;
import java.util.regex.Pattern;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Hash mật khẩu bằng PBKDF2-HMAC-SHA256 (có sẵn trong JDK), có salt và số vòng lặp. */
public class Pbkdf2Demo {
  static final int ITERATIONS = 600_000; // mức OWASP khuyến nghị cho PBKDF2-HMAC-SHA256
  static final SecureRandom RANDOM = new SecureRandom();

  public static void main(String[] args) throws Exception {
    String a = hash("123456".toCharArray());
    String b = hash("123456".toCharArray());
    System.out.println("an  : " + a);
    System.out.println("chi : " + b);
    System.out.println("Cùng mật khẩu, chuỗi lưu giống nhau? " + a.equals(b));
    System.out.println("Đúng mật khẩu: " + verify("123456".toCharArray(), a));
    System.out.println("Sai mật khẩu : " + verify("123457".toCharArray(), a));

    long t0 = System.nanoTime();
    hash("rocknight2027".toCharArray());
    System.out.printf("Một lần hash mất %d ms%n", (System.nanoTime() - t0) / 1_000_000);
  }

  /** Trả về chuỗi tự mô tả: thuật toán$vòng lặp$salt$hash. */
  static String hash(char[] password) throws Exception {
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    byte[] dk = derive(password, salt, ITERATIONS);
    Base64.Encoder b64 = Base64.getEncoder().withoutPadding();
    return "pbkdf2-sha256$" + ITERATIONS + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(dk);
  }

  static boolean verify(char[] password, String stored) throws Exception {
    String[] parts = stored.split(Pattern.quote("$"));
    int iterations = Integer.parseInt(parts[1]);
    byte[] salt = Base64.getDecoder().decode(parts[2]);
    byte[] expected = Base64.getDecoder().decode(parts[3]);
    byte[] actual = derive(password, salt, iterations);
    return MessageDigest.isEqual(expected, actual); // so sánh thời gian hằng định
  }

  static byte[] derive(char[] password, byte[] salt, int iterations) throws Exception {
    KeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
    return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
  }
}
```

Một lần chạy thật (salt ngẫu nhiên nên chuỗi của bạn sẽ khác):

```
an  : pbkdf2-sha256$600000$zIRuVB3ElwDMYe5QvgyjOw$tB0EM4F5WBgIuJuzebmb8bh2Vj7UUIhHqnLQ/w80JhM
chi : pbkdf2-sha256$600000$d/dJUdnUxTvKF1ZwE7FwOQ$rUFfvLuYbADg92prkaN5LOEYOI2udWMIXlRhTFeEqCE
Cùng mật khẩu, chuỗi lưu giống nhau? false
Đúng mật khẩu: true
Sai mật khẩu : false
Một lần hash mất 1139 ms
```

Đọc từng phần:

- **Chuỗi lưu tự mô tả** gồm thuật toán, tham số, salt, hash. Lúc `verify`, ta đọc tham số **từ chuỗi đã lưu** chứ không từ hằng số trong code. Nhờ vậy sau này tăng `ITERATIONS` lên 1 triệu, các mật khẩu cũ (lưu với 600.000) vẫn kiểm tra được.
- **`an` và `chi` cùng mật khẩu nhưng chuỗi lưu khác nhau**: salt đang làm đúng việc của nó.
- **Khoảng một giây** trên một laptop phổ thông (con số phụ thuộc máy; PBKDF2 viết bằng Java chậm hơn công cụ tối ưu riêng của kẻ tấn công, đây chính là điểm yếu của PBKDF2). Trên server thật, bạn **đo** rồi chọn tham số sao cho đăng nhập vẫn chấp nhận được.
- `verify` so bằng `MessageDigest.isEqual`, không phải `Arrays.equals`. Lý do ở mục 6.
- Mật khẩu là `char[]` chứ không phải `String`: `PBEKeySpec` nhận `char[]` để bạn có thể xóa mảng sau khi dùng (`String` bất biến, nằm trong bộ nhớ tới khi GC dọn). Đây là lợi ích nhỏ, đừng quá ám ảnh.

### 3.7. bcrypt và Argon2id trông như thế nào

Trong lab Express bạn đã gọi `bcrypt.hash(password, 12)` và nhận về chuỗi 60 ký tự. Mổ xẻ nó:

```
$2b$12$R9h/cIPz0gi.URNNX3kh2OPST9/PgBkqquzi.Ss7KIUgO2t0jWMUW
 │  │  └──── 22 ký tự: salt ────┘└────── 31 ký tự: hash ──────┘
 │  └── cost = 12, tức 2^12 vòng thiết lập khóa
 └── phiên bản thuật toán (2a/2b/2y)
```

Argon2id cũng dùng định dạng tự mô tả tương tự:

```
$argon2id$v=19$m=16384,t=2,p=1$<salt base64>$<hash base64>
```

Trong Spring Security (M7), bạn không tự cài mà dùng `PasswordEncoder` (trích đoạn, cần dependency Spring Security, và BouncyCastle cho Argon2):

```java
PasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
PasswordEncoder argon2 = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8(); // m=16384 KiB, t=2, p=1

String stored = argon2.encode(rawPassword);      // salt sinh tự động bên trong
boolean ok = argon2.matches(rawPassword, stored);
```

Một giới hạn của bcrypt cần biết: nó chỉ dùng **72 byte đầu** của mật khẩu, phần sau bị bỏ qua. Với mật khẩu tiếng Việt có dấu (mỗi ký tự có dấu chiếm 2–3 byte UTF-8), 72 byte có thể chỉ khoảng 25–35 ký tự. Argon2id không có giới hạn này.

### 3.8. Hash chậm có giá: endpoint đăng nhập thành mục tiêu DoS

Mỗi lần gọi `POST /login` tốn từ vài trăm mili giây tới một giây CPU. Kẻ xấu gửi vài trăm request đăng nhập sai mỗi giây là đủ chiếm hết CPU của vài server. Đây là đánh đổi thật của hash chậm, và là lý do **rate limiting** bạn đã làm trong lab Express (trả `429 Too Many Requests` kèm `Retry-After`) không phải là tùy chọn mà là **một nửa của giải pháp**. Các thuật toán rate limit được giảng kỹ ở [G8.05](05-bao-mat-api-supply-chain.md).

### 3.9. Pepper và nâng cấp thuật toán

**Pepper** là một bí mật **chung** cho mọi mật khẩu, **không** lưu trong DB (lưu trong secret manager hoặc HSM). Thường dùng dưới dạng `HMAC(pepper, password)` trước khi đưa vào Argon2id. Nếu chỉ DB bị lộ mà server không bị chiếm, kẻ tấn công không có pepper nên không dò được gì. Giá phải trả: mất pepper là **mọi** người dùng phải đặt lại mật khẩu, và xoay vòng pepper rất khó. Ở M7 chưa cần; ghi nhận như một lựa chọn.

**Nâng cấp thuật toán mà không bắt ai đổi mật khẩu:** bạn không thể "hash lại" các hash cũ vì không có mật khẩu gốc. Nhưng lúc khách **đăng nhập thành công**, server đang cầm mật khẩu gốc trong tay. Đó là lúc hash lại bằng tham số mới và ghi đè. Spring Security hỗ trợ việc này qua `DelegatingPasswordEncoder` (chuỗi lưu có tiền tố như `{bcrypt}`, `{argon2}` để biết dùng thuật toán nào) và phương thức `upgradeEncoding`.

### 3.10. Nối lại với lab Express: JWT HS256 với secret yếu

Trong lab, bạn đã dò ra secret của một JWT ký bằng HS256 chỉ từ **một** token. Giờ bạn hiểu vì sao: HS256 chính là **HMAC-SHA256**. Cầm một token hợp lệ, kẻ tấn công có `header.payload` và chữ ký; họ thử từng secret trong danh sách, tính HMAC, so với chữ ký. Việc này diễn ra **ngoại tuyến**, không gửi request nào tới server (rate limit vô dụng), với tốc độ GPU hàng tỷ lần mỗi giây.

Bài học: **khóa không phải là mật khẩu**. Mật khẩu do người chọn nên cần hash chậm. Khóa (secret JWT, secret webhook, khóa AES) do **máy sinh ngẫu nhiên**, đủ dài (32 byte = 256 bit), nên không ai đoán được dù hash nhanh. Sinh bằng `SecureRandom` hoặc `openssl rand -base64 32`, không bao giờ là `"secret"` hay `"tickethub2027"`.

> ✅ **Tự kiểm tra 3:** (a) Salt có cần giữ bí mật không? (b) Vì sao "SHA-256 + salt" vẫn chưa đủ? (c) Vì sao secret JWT không cần bcrypt mà mật khẩu người dùng lại cần?
> <details><summary>Đáp án</summary>(a) Không. Salt lưu công khai cạnh hash; nhiệm vụ của nó là làm mỗi người dùng khác nhau, không phải giữ bí mật. (b) Salt chặn bảng tính sẵn và buộc dò riêng từng người, nhưng mỗi lần đoán vẫn rẻ (hàng tỷ lần mỗi giây trên GPU), nên mật khẩu yếu của một người vẫn bị dò ra nhanh. (c) Secret JWT sinh ngẫu nhiên 256 bit, có 2²⁵⁶ khả năng, đoán nhanh cỡ nào cũng không hết. Mật khẩu do người chọn có ít khả năng thực tế (vài tỷ, thường ít hơn nhiều) nên phải làm mỗi lần đoán thật đắt.</details>

---

## 4. Mã hóa đối xứng: AES-GCM

### 4.1. Khi nào cần đọc lại dữ liệu

Nhân viên hỗ trợ của TicketHub cần **gọi lại** cho khách. Số điện thoại phải đọc được bản gốc, nên không hash được. Ta cần **mã hóa**: khóa lại khi lưu, mở ra khi cần, và chỉ ai có khóa mới mở được.

**AES** (Advanced Encryption Standard) là thuật toán mã hóa đối xứng tiêu chuẩn: cùng một khóa (128, 192 hoặc 256 bit) để mã hóa và giải mã. Bản thân AES chỉ biết mã hóa **một khối 16 byte**. Muốn mã hóa dữ liệu dài hơn, ta cần một **chế độ** (mode) quy định cách ghép các khối. Chọn sai chế độ là lỗi phổ biến nhất.

### 4.2. Cách ngây thơ: chế độ ECB

ECB (Electronic Codebook) là cách đơn giản nhất: chia dữ liệu thành khối 16 byte, mã hóa **từng khối độc lập** bằng cùng một khóa. Vấn đề: hai khối giống nhau cho ra hai khối mã giống nhau.

```java
// Trích từ EcbVaNonce.java (file đầy đủ ở bài tập 3)
byte[] two = "SEAT=A1;PAID=YESSEAT=A1;PAID=YES".getBytes(StandardCharsets.UTF_8); // 2 khối y hệt
Cipher ecb = Cipher.getInstance("AES/ECB/PKCS5Padding");
ecb.init(Cipher.ENCRYPT_MODE, key);
String ct = hex.formatHex(ecb.doFinal(two));
System.out.println("ECB khối 1: " + ct.substring(0, 32));
System.out.println("ECB khối 2: " + ct.substring(32, 64));
```

```
ECB khối 1: 73208c6bf302f8f2d0efc3755c79f92a
ECB khối 2: 73208c6bf302f8f2d0efc3755c79f92a
```

Kẻ đọc trộm không biết nội dung, nhưng biết **hai phần này giống nhau**. Với một cột trong DB, điều đó đủ để suy ra "những khách này có cùng số điện thoại", hoặc "giá trị này lặp lại rất nhiều lần nên chắc là giá trị mặc định". Ví dụ nổi tiếng là ảnh chim cánh cụt Tux mã hóa bằng ECB vẫn nhìn rõ hình con chim.

Và điều đáng sợ: trong Java, `Cipher.getInstance("AES")` không ghi chế độ thì nhà cung cấp mặc định của JDK dùng **ECB** (đã thử: mã hóa 32 byte số 0 bằng `"AES"` ra hai khối giống hệt nhau và không có IV). Luôn ghi đầy đủ `"AES/GCM/NoPadding"`.

### 4.3. Lời giải: AES-GCM, mã hóa **có xác thực**

GCM (Galois/Counter Mode) giải quyết hai việc:

1. **Giấu nội dung, không lộ khuôn mẫu**: mỗi lần mã hóa dùng một **nonce** (number used once, 12 byte) mới, nên cùng một bản rõ cho ra bản mã khác nhau.
2. **Phát hiện bị sửa**: GCM tạo thêm một **tag xác thực** 16 byte. Ai sửa dù chỉ một bit của bản mã thì lúc giải mã tag không khớp, thao tác bị từ chối. Mã hóa kiểu này gọi là **AEAD** (authenticated encryption with associated data).

Ngoài ra GCM cho phép gắn **AAD** (associated data): dữ liệu **không** được mã hóa nhưng **được** xác thực cùng. Dùng nó để buộc bản mã vào ngữ cảnh, ví dụ "bản mã này thuộc về khách `u77`".

Hình ảnh: phong bì có **dấu niêm phong** và ghi **tên người nhận** ở mặt ngoài. Người ngoài không đọc được thư; ai bóc ra dán lại thì vết niêm phong rách; ai chuyển phong bì sang nhà người khác thì tên ngoài bìa không khớp.

```java
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Mã hóa một trường nhạy cảm bằng AES-256-GCM: nonce ngẫu nhiên 12 byte, tag 128 bit, có AAD. */
public class AesGcmDemo {
  static final SecureRandom RANDOM = new SecureRandom();
  static final int NONCE_BYTES = 12;
  static final int TAG_BITS = 128;

  public static void main(String[] args) throws Exception {
    KeyGenerator kg = KeyGenerator.getInstance("AES");
    kg.init(256);
    SecretKey key = kg.generateKey();

    byte[] aad = "customer:u77".getBytes(StandardCharsets.UTF_8);
    String phone = "0901234567";

    byte[] blob1 = encrypt(key, phone.getBytes(StandardCharsets.UTF_8), aad);
    byte[] blob2 = encrypt(key, phone.getBytes(StandardCharsets.UTF_8), aad);
    System.out.println("Lần 1: " + Base64.getEncoder().encodeToString(blob1));
    System.out.println("Lần 2: " + Base64.getEncoder().encodeToString(blob2));
    System.out.println("Độ dài: " + blob1.length + " byte = 12 nonce + 10 dữ liệu + 16 tag");
    System.out.println("Giải mã: " + new String(decrypt(key, blob1, aad), StandardCharsets.UTF_8));

    // Kẻ có quyền ghi DB sửa 1 bit trong ciphertext
    byte[] tampered = blob1.clone();
    tampered[NONCE_BYTES] ^= 0x01;
    try {
      decrypt(key, tampered, aad);
    } catch (AEADBadTagException e) {
      System.out.println("Sửa 1 bit -> " + e.getClass().getSimpleName());
    }

    // Kẻ đó chép nguyên cột phone của khách u77 sang dòng của khách u99
    try {
      decrypt(key, blob1, "customer:u99".getBytes(StandardCharsets.UTF_8));
    } catch (AEADBadTagException e) {
      System.out.println("Sai AAD   -> " + e.getClass().getSimpleName());
    }
  }

  static byte[] encrypt(SecretKey key, byte[] plaintext, byte[] aad) throws Exception {
    byte[] nonce = new byte[NONCE_BYTES];
    RANDOM.nextBytes(nonce); // MỖI LẦN MỘT NONCE MỚI
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
    c.updateAAD(aad);
    byte[] ct = c.doFinal(plaintext); // ciphertext + tag 16 byte ở cuối
    return ByteBuffer.allocate(nonce.length + ct.length).put(nonce).put(ct).array();
  }

  static byte[] decrypt(SecretKey key, byte[] blob, byte[] aad) throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, blob, 0, NONCE_BYTES));
    c.updateAAD(aad);
    return c.doFinal(blob, NONCE_BYTES, blob.length - NONCE_BYTES);
  }
}
```

Một lần chạy thật (khóa và nonce ngẫu nhiên nên bản mã của bạn khác):

```
Lần 1: 5VlB+/54ZyaggyuKdipR+M3M6zKy+81QwDaTjhuaVPrfGt3BjYk=
Lần 2: rwwSOatma31TCb7RpQ/5XrcvOsbjPPwQEI+LZgubtUwd7Qn9NaE=
Độ dài: 38 byte = 12 nonce + 10 dữ liệu + 16 tag
Giải mã: 0901234567
Sửa 1 bit -> AEADBadTagException
Sai AAD   -> AEADBadTagException
```

Bố cục bản mã ta lưu vào DB:

```
┌──────── 12 byte ────────┬──── n byte ────┬──────── 16 byte ────────┐
│ nonce (công khai)       │ ciphertext     │ tag xác thực            │
└─────────────────────────┴────────────────┴─────────────────────────┘
   lưu chung một cột BYTEA; nonce không bí mật, chỉ cần KHÔNG lặp lại
```

Ba điểm phải nhớ:

- **Nonce không bí mật nhưng tuyệt đối không được lặp lại với cùng khóa.** Nonce ngẫu nhiên 12 byte an toàn tới khoảng 2³² lần mã hóa với **một** khóa (giới hạn trong NIST SP 800-38D). Gần mức đó thì xoay khóa.
- **`AEADBadTagException` nghĩa là "đừng tin dữ liệu này"**, không phải lỗi để nuốt. Ghi log cảnh báo bảo mật và dừng.
- **AAD chặn kiểu tấn công "chép bản mã sang dòng khác"**: kẻ có quyền ghi DB không đọc được số điện thoại, nhưng nếu không có AAD, họ có thể chép bản mã số điện thoại của mình sang tài khoản nạn nhân để nhận cuộc gọi hỗ trợ thay nạn nhân.

### 4.4. Vì sao dùng lại nonce là thảm họa

GCM bên trong là chế độ **đếm** (counter): nó dùng AES để sinh ra một dải byte giả ngẫu nhiên (keystream) từ khóa và nonce, rồi XOR với bản rõ. Cùng khóa và cùng nonce thì cùng keystream. Khi đó:

```
c1 = p1 ⊕ K        c2 = p2 ⊕ K
c1 ⊕ c2 = p1 ⊕ p2           ← keystream K triệt tiêu hoàn toàn
```

Nếu kẻ tấn công đoán được một bản rõ (ví dụ nó có định dạng cố định), họ lấy luôn bản kia:

```java
// Trích từ EcbVaNonce.java
byte[] nonce = new byte[12]; // CỐ Ý dùng cùng nonce cho 2 tin nhắn
byte[] p1 = "the: 4111 1111 1111 1111".getBytes(StandardCharsets.UTF_8);
byte[] p2 = "the: 5500 0000 0000 0004".getBytes(StandardCharsets.UTF_8);
byte[] c1 = gcm(key, nonce, p1);
byte[] c2 = gcm(key, nonce, p2);
// Kẻ tấn công chỉ có c1, c2, và đoán được p1 -> khôi phục p2
byte[] recovered = new byte[p1.length];
for (int i = 0; i < p1.length; i++) recovered[i] = (byte) (c1[i] ^ c2[i] ^ p1[i]);
System.out.println("Khôi phục p2: " + new String(recovered, StandardCharsets.UTF_8));
```

```
Khôi phục p2: the: 5500 0000 0000 0004
```

Không cần biết khóa. Lặp nonce còn làm lộ khóa xác thực bên trong GCM, cho phép giả mạo tag. Java có một lưới an toàn nhỏ: cùng **một đối tượng** `Cipher` mà gọi `init` mã hóa lại với cùng khóa và cùng nonce thì nó ném `InvalidAlgorithmParameterException: Cannot reuse iv for GCM encryption`. Nhưng tạo `Cipher` mới (như ví dụ trên) thì không ai chặn bạn. Quy tắc: **nonce do code sinh ngẫu nhiên bên trong hàm mã hóa**, không bao giờ nhận từ bên ngoài, không bao giờ là hằng số.

### 4.5. Lời khuyên thực tế

- **Không tự chế thuật toán, không tự ghép chế độ.** JCA (Java Cryptography Architecture) như ví dụ trên đủ dùng nếu bạn theo đúng mẫu. Thư viện cấp cao hơn như **Google Tink** che hết chi tiết nonce, định dạng, xoay khóa, nên khó dùng sai hơn. Ở M7 nên cân nhắc Tink.
- CBC là chế độ cũ hay gặp trong code mẫu trên mạng. Nó không có xác thực; muốn an toàn phải ghép thêm HMAC đúng cách (encrypt-then-MAC). Ghép sai dẫn tới tấn công padding oracle. Không có lý do dùng CBC cho code mới.
- Mã hóa xong vẫn còn câu hỏi lớn nhất: **khóa để đâu?** Xem mục 8 và 9.

> ✅ **Tự kiểm tra 4:** (a) Vì sao hai lần mã hóa cùng số điện thoại ra bản mã khác nhau, mà vẫn giải được? (b) Nonce có cần giấu không? (c) Bạn có hai cột mã hóa `phone_enc` và `email_enc` cùng khóa. Có được dùng chung một nonce cố định cho cả hai cột của cùng một dòng không?
> <details><summary>Đáp án</summary>(a) Mỗi lần dùng nonce ngẫu nhiên khác nhau, và nonce được lưu kèm bản mã nên lúc giải mã biết dùng nonce nào. (b) Không, nó lưu công khai; điều kiện duy nhất là không lặp lại với cùng khóa. (c) Không. Cùng khóa, cùng nonce là đúng lỗi ở 4.4: XOR hai bản mã ra XOR hai bản rõ. Mỗi lần gọi mã hóa phải có nonce mới.</details>

---

## 5. Mã hóa bất đối xứng và chữ ký số

### 5.1. Vấn đề của khóa chung

Mã hóa đối xứng đòi hỏi hai bên **đã có chung một khóa**. Với TicketHub và cổng thanh toán, hai bên trao đổi secret một lần qua trang quản trị, chấp nhận được. Nhưng với hàng triệu trình duyệt chưa từng gặp server, làm sao trao khóa? Và với JWT: nếu dùng HS256, **mọi** service muốn kiểm tra token đều phải giữ secret, nghĩa là mọi service đều **tạo** được token giả.

### 5.2. Cặp khóa: công khai và bí mật

Mã hóa bất đối xứng dùng **một cặp khóa** liên quan toán học với nhau:

| Việc | Dùng khóa nào | Hình ảnh |
|---|---|---|
| **Mã hóa** cho chủ nhà | Khóa **công khai** của chủ nhà | Hòm thư có khe: ai cũng nhét thư vào được |
| **Giải mã** | Khóa **bí mật** của chủ nhà | Chỉ chủ nhà có chìa mở hòm |
| **Ký** | Khóa **bí mật** của người ký | Chỉ chính người đó ký được chữ ký của họ |
| **Kiểm tra chữ ký** | Khóa **công khai** của người ký | Ai cũng so được với mẫu chữ ký đã công bố |

Thuật toán thường gặp: **RSA** (cũ, phổ biến, khóa dài 2048–4096 bit), **ECDSA** và **Ed25519** (dựa trên đường cong elliptic, khóa ngắn, nhanh).

### 5.3. Chữ ký Ed25519 bằng JDK

```java
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;

public class KyEd25519 {
  public static void main(String[] args) throws Exception {
    byte[] msg = "{\"bookingId\":\"B-124\",\"amount\":500000}".getBytes(StandardCharsets.UTF_8);

    KeyPair kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    Signature signer = Signature.getInstance("Ed25519");
    signer.initSign(kp.getPrivate());
    signer.update(msg);
    byte[] sig = signer.sign();
    System.out.println("Chữ ký Ed25519 dài " + sig.length + " byte");

    Signature verifier = Signature.getInstance("Ed25519");
    verifier.initVerify(kp.getPublic());
    verifier.update(msg);
    System.out.println("Kiểm bằng khóa công khai: " + verifier.verify(sig));

    byte[] changed = msg.clone();
    changed[changed.length - 2] = '1'; // 500000 -> 500010
    verifier.initVerify(kp.getPublic());
    verifier.update(changed);
    System.out.println("Sửa số tiền rồi kiểm: " + verifier.verify(sig));
  }
}
```

```
Chữ ký Ed25519 dài 64 byte
Kiểm bằng khóa công khai: true
Sửa số tiền rồi kiểm: false
```

### 5.4. Ứng dụng trong TicketHub: HS256 hay RS256?

Trong lab Express bạn dùng **HS256**: một secret, server vừa ký vừa kiểm. Ở M7, nếu dùng Keycloak (xem [G8.02](02-authentication.md)), token thường ký bằng **RS256** hoặc **ES256**:

```
Keycloak ──ký bằng KHÓA BÍ MẬT──► access token ──► API TicketHub
   │                                                  │
   └── công bố KHÓA CÔNG KHAI tại URL JWKS ◄──────────┘ tải về, kiểm chữ ký
```

API TicketHub chỉ có khóa công khai. Kẻ chiếm được API cũng không tạo được token giả. Và vì khóa công khai không bí mật, không cần "quản lý secret" cho nó.

Lỗi `alg: none` bạn đã khai thác trong lab là chuyện **thư viện tin vào header của token** để chọn thuật toán. Bài học chung cho mọi chữ ký: **server quyết định thuật toán**, không để dữ liệu từ bên ngoài quyết định. Cấu hình kiểm token chỉ chấp nhận đúng thuật toán đã chọn.

### 5.5. Bất đối xứng chậm, nên thực tế luôn "lai"

Mã hóa bất đối xứng chậm hơn đối xứng rất nhiều, và RSA chỉ mã hóa trực tiếp được vài trăm byte. Vì vậy thực tế luôn **lai** (hybrid): dùng bất đối xứng để **thỏa thuận hoặc trao khóa** và **xác thực**, rồi dùng AES cho dữ liệu. TLS (mục 7) và envelope encryption (mục 8) đều theo khuôn này.

---

## 6. HMAC và so sánh thời gian hằng định

### 6.1. HMAC là gì, và vì sao không tự ghép `sha256(secret + message)`

**HMAC** (hash-based message authentication code) trả lời câu hỏi: "tin nhắn này có đúng do người giữ secret gửi, và không bị sửa không?". Hai bên giữ chung một secret. Bên gửi tính `HMAC(secret, message)` gửi kèm; bên nhận tính lại và so.

Vì sao không tự làm `sha256(secret + message)`? Vì SHA-256 có điểm yếu gọi là **length extension**: biết `sha256(secret + message)` và độ dài secret, kẻ tấn công tính được hash của `secret + message + phần_thêm` (phần thêm có kèm vài byte đệm) **mà không cần biết secret**. HMAC có cấu trúc hai lớp hash lồng nhau được thiết kế để tránh đúng điều này. Bài học chung: dùng cấu trúc chuẩn, đừng tự ghép.

```java
static byte[] hmacSha256(byte[] key, byte[] data) throws Exception {
  Mac mac = Mac.getInstance("HmacSHA256");
  mac.init(new SecretKeySpec(key, "HmacSHA256"));
  return mac.doFinal(data);
}
```

HMAC xuất hiện ở khắp nơi trong M7: chữ ký JWT HS256, chữ ký **webhook thanh toán** ([G8.05](05-bao-mat-api-supply-chain.md)), "blind index" để tìm kiếm trên dữ liệu mã hóa (bài tập 6).

### 6.2. Tấn công đo thời gian (timing attack)

Cách so sánh hai mảng byte "bình thường" (`Arrays.equals`, `String.equals`) dừng **ngay ở byte đầu tiên khác nhau**. Nghe vô hại, nhưng nó làm thời gian phản hồi **phụ thuộc vào số byte đúng**:

```
Chữ ký đúng:      a7 3f 91 0c ...
Kẻ tấn công gửi:  00 .. .. ..   → sai ở byte 0, so 1 byte, trả lời nhanh nhất
                  a7 00 .. ..   → sai ở byte 1, so 2 byte, chậm hơn một chút
                  a7 3f 00 ..   → sai ở byte 2, so 3 byte, chậm hơn chút nữa
```

Kẻ tấn công thử 256 giá trị cho byte 0, đo thời gian thật nhiều lần, giá trị nào làm server **chậm hơn một chút** là byte đúng. Rồi chuyển sang byte 1. Thay vì đoán 2²⁵⁶ khả năng, họ chỉ cần khoảng 32 × 256 = 8.192 lượt đoán (mỗi lượt cần nhiều lần đo để lọc nhiễu mạng). Chênh lệch mỗi bước chỉ vài nano giây, khó đo qua Internet, nhưng đã có những vụ khai thác thật trong mạng nội bộ. Phòng thủ rất rẻ, nên không có lý do gì để không làm.

### 6.3. Cách đúng: `MessageDigest.isEqual`

```java
if (!MessageDigest.isEqual(expectedSignature, givenSignature)) {
  // từ chối
}
```

Javadoc của `MessageDigest.isEqual` ghi rõ: hàm xem xét **mọi byte** của mảng thứ nhất, và thời gian chạy **chỉ phụ thuộc độ dài** mảng đó, không phụ thuộc nội dung. Ý tưởng bên trong giống hàm tự viết dưới đây (bạn sẽ viết ở bài tập 4): gom mọi khác biệt bằng phép OR, không thoát sớm.

```java
static boolean constantTimeEquals(byte[] a, byte[] b) {
  if (a.length != b.length) {
    return false; // độ dài chữ ký là công khai (32 byte), lộ nó không sao
  }
  int diff = 0;
  for (int i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i]; // gom mọi khác biệt, không rẽ nhánh theo dữ liệu
  }
  return diff == 0;
}
```

Hai lưu ý:

- So sánh **byte**, không so **chuỗi hex**. Đổi chữ ký nhận được từ hex sang byte (`HexFormat.of().parseHex(...)`) rồi so bằng `isEqual`.
- Với mật khẩu, bạn so **hash** chứ không so mật khẩu, nhưng vẫn dùng `isEqual` cho hash (như `Pbkdf2Demo.verify`). Các `PasswordEncoder` của Spring đã làm sẵn.

---

## 7. Mã hóa khi truyền: ôn lại TLS

Bài [G0.16](../gd0-nen-tang/16-mang-may-tinh.md) đã giảng TLS từng bước. Ở đây chỉ nối các mảnh lại với bài này:

| TLS bảo đảm | Bằng công cụ nào ở bài này |
|---|---|
| Không ai nghe lén được | Mã hóa đối xứng có xác thực (AES-GCM hoặc ChaCha20-Poly1305) với khóa phiên |
| Không ai sửa được trên đường đi | Tag xác thực của AEAD |
| Đang nói chuyện với đúng server | Chứng chỉ (chữ ký số của CA) và chữ ký của server trong lúc bắt tay |
| Khóa phiên thỏa thuận an toàn | Trao đổi khóa (ECDHE) dựa trên mật mã bất đối xứng |

Quay lại câu hỏi 2 ở mục 1: khách ở quán cà phê dùng HTTPS thì kẻ cùng Wi-Fi chỉ thấy **tên miền** và lượng dữ liệu, không thấy mật khẩu hay token.

Những chỗ hay hở trong thực tế:

- **TLS kết thúc ở load balancer.** Trình duyệt → load balancer có TLS, nhưng load balancer → app có thể là HTTP thường trong mạng nội bộ. Trên cloud thường chấp nhận được nhờ mạng riêng; với dữ liệu thanh toán, cân nhắc mã hóa lại (re-encrypt) hoặc mTLS giữa các service.
- **HSTS** (`Strict-Transport-Security`): báo trình duyệt "từ nay chỉ gọi tôi bằng HTTPS", chặn kiểu tấn công hạ cấp khi người dùng gõ `http://`.
- **Kết nối DB**: bật TLS và **kiểm tra chứng chỉ**. Với PostgreSQL JDBC là `sslmode=verify-full`; chỉ `sslmode=require` thì có mã hóa nhưng không chống được server giả.
- **Không tắt kiểm tra chứng chỉ** để "chữa" lỗi `PKIX path building failed`. Thêm đúng CA vào trust store (G0.16 có hướng dẫn đọc lỗi này).

---

## 8. Mã hóa khi lưu và envelope encryption

### 8.1. Ba tầng mã hóa khi lưu

| Tầng | Ví dụ | Chống được | Không chống được |
|---|---|---|---|
| Ổ đĩa / dịch vụ | Mã hóa volume, RDS encryption, S3 server-side encryption | Ổ đĩa hoặc bản sao vật lý bị lấy đi | Bất kỳ ai **truy vấn được DB** (vì DB tự giải mã khi đọc) |
| Database (TDE) | Transparent Data Encryption của một số hệ quản trị | Như trên, ở mức file dữ liệu | Như trên |
| **Ứng dụng (từng trường)** | App mã hóa `phone` bằng AES-GCM trước khi `INSERT` | DBA tò mò, kẻ có SQL injection, bản dump SQL bị lộ | Kẻ chiếm được **app** (vì app có quyền dùng khóa) |

Tầng 1 gần như miễn phí trên cloud: **luôn bật**. Tầng 3 tốn công (không `WHERE phone = ...` được nữa, không sắp xếp được) nên chỉ dùng cho dữ liệu thật sự nhạy cảm: số điện thoại, số giấy tờ tùy thân.

Quay lại câu hỏi 1 ở mục 1: bản `.sql.gz` bị lộ. Mã hóa ổ đĩa **không giúp gì**, vì bản dump được tạo bằng cách truy vấn DB, dữ liệu ra ở dạng rõ. Chỉ có hash mật khẩu đúng cách (mục 3) và mã hóa tầng ứng dụng mới bảo vệ được dữ liệu trong bản dump.

### 8.2. Khóa để ở đâu? Envelope encryption

Mã hóa cột `phone` bằng một khóa AES. Khóa đó để đâu?

- Trong code hoặc `application.yml` trong Git: lộ repo là lộ khóa. Loại.
- Trong biến môi trường: tốt hơn, nhưng xoay khóa thì phải **giải mã rồi mã hóa lại toàn bộ** dữ liệu cũ, và không có log ai đã dùng khóa.

**Envelope encryption** (mã hóa phong bì) giải quyết bằng hai tầng khóa:

```
                          KMS (AWS KMS, GCP KMS, Vault Transit)
                         ┌───────────────────────────────┐
                         │ MASTER KEY (KEK)              │  không bao giờ rời KMS
                         │  wrap(DEK)  / unwrap(DEK)     │
                         └──────▲────────────────┬───────┘
                                │ DEK đã gói     │ DEK rõ (chỉ trong RAM)
                                │                ▼
  DB:  ┌───────────────────────────────────┐   App: AES-GCM(DEK, dữ liệu)
       │ phone_enc | dek_wrapped | key_ver │
       └───────────────────────────────────┘
```

Từng bước khi **ghi**:

1. App sinh một **data key** (DEK) AES-256 mới (hoặc xin KMS sinh).
2. App dùng DEK mã hóa dữ liệu bằng AES-GCM.
3. App nhờ KMS **gói** (wrap) DEK bằng **master key** (KEK, key encryption key). KEK không bao giờ rời KMS; app chỉ gửi DEK vào và nhận DEK đã gói ra.
4. Lưu bản mã **cùng** DEK đã gói. Bỏ DEK rõ khỏi bộ nhớ.

Khi **đọc**: gửi DEK đã gói cho KMS mở ra, rồi giải mã dữ liệu. KMS ghi **log kiểm toán** mỗi lần mở, và kiểm tra quyền (chỉ service `tickethub-api` được gọi `unwrap`).

Thử thu nhỏ bằng JDK (KMS được giả lập bằng một `SecretKey` khác):

```java
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Envelope encryption thu nhỏ: master key (giả lập KMS) chỉ dùng để bọc data key. */
public class EnvelopeDemo {
  public static void main(String[] args) throws Exception {
    KeyGenerator kg = KeyGenerator.getInstance("AES");
    kg.init(256);
    SecretKey masterKey = kg.generateKey(); // ngoài đời: nằm trong KMS, không bao giờ rời KMS
    SecretKey dataKey = kg.generateKey();   // sinh mới cho mỗi bản ghi/tệp/ngày...

    Cipher wrap = Cipher.getInstance("AESWrap");
    wrap.init(Cipher.WRAP_MODE, masterKey);
    byte[] wrappedDataKey = wrap.wrap(dataKey);
    System.out.println("Data key gói lại dài " + wrappedDataKey.length + " byte (lưu cạnh dữ liệu)");

    Cipher unwrap = Cipher.getInstance("AESWrap");
    unwrap.init(Cipher.UNWRAP_MODE, masterKey);
    SecretKey recovered = (SecretKey) unwrap.unwrap(wrappedDataKey, "AES", Cipher.SECRET_KEY);
    System.out.println("Mở gói ra đúng data key: "
        + java.util.Arrays.equals(recovered.getEncoded(), dataKey.getEncoded()));
  }
}
```

```
Data key gói lại dài 40 byte (lưu cạnh dữ liệu)
Mở gói ra đúng data key: true
```

Lợi ích:

- **Xoay master key rẻ:** chỉ cần gói lại các DEK (mỗi cái 40 byte), không phải mã hóa lại hàng GB dữ liệu.
- **Nhanh:** dữ liệu mã hóa cục bộ bằng AES, chỉ gọi KMS cho phần nhỏ (có thể cache DEK đã mở trong thời gian ngắn).
- **Xóa bằng mật mã** (crypto-shredding): muốn xóa vĩnh viễn dữ liệu của một khách ở mọi bản backup, hủy DEK riêng của khách đó là xong.

### 8.3. Dữ liệu tốt nhất là dữ liệu không lưu

TicketHub **không** lưu số thẻ. Trang thanh toán của cổng (hoặc SDK của họ) nhận thẻ trực tiếp từ trình duyệt; TicketHub chỉ nhận lại một **token** và có thể cả 4 số cuối để hiển thị. Lưu số thẻ kéo theo yêu cầu tuân thủ **PCI DSS** rất nặng. Tương tự: cần ngày sinh để làm gì? Không cần thì đừng hỏi. Luật bảo vệ dữ liệu cá nhân (Nghị định 13/2023/NĐ-CP ở Việt Nam, GDPR ở châu Âu) đều đề cao nguyên tắc thu thập tối thiểu.

---

## 9. Quản lý secret

### 9.1. Secret là gì, và vì sao nó khó

Secret là mọi giá trị mà **ai có nó là làm được việc thay hệ thống**: mật khẩu DB, API key cổng thanh toán, secret webhook, khóa ký JWT (nếu HS256), mật khẩu SMTP, token deploy, khóa AES.

Secret khó quản lý vì nó phải **vừa bí mật vừa dùng được**: app cần đọc nó lúc chạy, CI cần nó lúc deploy, bạn cần nó lúc debug. Mỗi chỗ cần là một chỗ có thể lộ.

### 9.2. Các bậc thang, từ tệ đến tốt

| Bậc | Cách làm | Lộ khi nào | Ghi chú |
|---|---|---|---|
| 0 | Viết cứng trong code | Ai đọc được repo, ai giải nén được file `.jar` | Không bao giờ |
| 1 | File cấu hình **trong Git** | Như trên, và **mãi mãi** trong lịch sử | Không bao giờ |
| 2 | **Biến môi trường**, giá trị đặt ngoài repo | Ai xem được cấu hình máy chạy, process con, crash dump, `docker inspect` | Chuẩn 12-Factor ([G6.03](../gd6-devops/03-moi-truong-12factor.md)); đủ cho dev và nhiều hệ thống nhỏ |
| 3 | **Secret manager** (HashiCorp Vault, AWS Secrets Manager, GCP Secret Manager), app đọc lúc khởi động hoặc nền tảng tiêm vào | Ai có quyền IAM đọc secret đó (và việc đọc được ghi log) | Có phân quyền, log kiểm toán, xoay vòng |
| 4 | **Secret động** (dynamic secrets): Vault tạo user DB riêng, sống ngắn, cho mỗi instance | Lộ cũng chỉ dùng được trong thời gian ngắn | Mạnh nhất, vận hành phức tạp nhất |

Biến môi trường là điểm khởi đầu hợp lý, nhưng cần biết điểm yếu của nó:

- Trên Linux, process khác chạy **cùng user** (và root) đọc được biến môi trường qua `/proc/<pid>/environ`.
- Process con **thừa hưởng** toàn bộ biến môi trường.
- Thư viện báo lỗi hoặc trang debug đôi khi **in hết biến môi trường** ra.
- `docker inspect` hiện toàn bộ `Env` của container.

Vì vậy với secret quan trọng ở production, nhiều nền tảng ưu tiên **mount secret thành file** (Kubernetes Secret dạng volume, Docker secrets) hoặc để app gọi thẳng secret manager.

### 9.3. Ở từng môi trường của TicketHub

| Môi trường | Cách làm | Ví dụ |
|---|---|---|
| Máy dev | File `.env` **nằm trong `.gitignore`**, chứa giá trị **chỉ dùng cho dev** (DB local, key sandbox của cổng thanh toán). Commit kèm `.env.example` chỉ có tên biến | `PAYMENT_WEBHOOK_SECRET=change-me` |
| CI (GitHub Actions) | **Repository/environment secrets**, đọc bằng `${{ secrets.TEN }}`; GitHub tự che giá trị trong log | Token đẩy image ở M5 |
| Staging / production | Secret manager của cloud hoặc Vault; app đọc lúc khởi động bằng danh tính của chính nó (IAM role), không bằng một "mật khẩu để lấy mật khẩu" | `tickethub/prod/payment-webhook-secret` |

Hiện tại `.gitignore` của repo **chưa có** dòng `.env`, vì M0 chưa có secret nào. Khi bắt đầu M7, thêm nó **trước** khi tạo file `.env` đầu tiên.

### 9.4. Xoay vòng secret (rotation) không gây gián đoạn

Vì sao xoay? Secret sống càng lâu, càng nhiều người và máy từng thấy nó (nhân viên đã nghỉ, log cũ, laptop cũ). Xoay định kỳ giới hạn thiệt hại; xoay khẩn cấp khi nghi lộ.

Cách ngây thơ: đổi secret ở cổng thanh toán, rồi deploy app với secret mới. Giữa hai việc đó (vài phút deploy), mọi webhook ký bằng secret mới đều bị app từ chối. Khách đã trả tiền mà booking không được xác nhận.

Cách đúng là **giai đoạn chồng lấn**: hệ thống chấp nhận **cả hai** secret trong một thời gian.

```
Bước 1: Tạo secret MỚI ở secret manager.             App chấp nhận: [CŨ]
Bước 2: Deploy app chấp nhận cả hai.                  App chấp nhận: [CŨ, MỚI]
Bước 3: Đổi bên ký (cổng thanh toán) sang MỚI.        App chấp nhận: [CŨ, MỚI]   ← không request nào bị từ chối
Bước 4: Theo dõi: không còn request nào ký bằng CŨ.
Bước 5: Gỡ CŨ khỏi app, thu hồi CŨ ở mọi nơi.        App chấp nhận: [MỚI]
```

Với khóa ký JWT, cơ chế tương đương là trường `kid` (key ID) trong header token và tập khóa JWKS chứa nhiều khóa cùng lúc. Với webhook, [G8.05](05-bao-mat-api-supply-chain.md) có code chấp nhận danh sách nhiều secret và đã chạy thử.

---

## 10. Khi secret lọt vào lịch sử Git

### 10.1. Thí nghiệm: "xóa file rồi commit" không xóa được gì

Tạo một repo thử **ngoài** thư mục TicketHub và chạy:

```bash
mkdir leakrepo && cd leakrepo && git init -b main
echo "DB_URL=jdbc:postgresql://localhost/tickethub" > application.env
git add . && git commit -m "feat: cau hinh db"
echo "PAYMENT_API_KEY=sk_test_51DEMOxxxxxxxx" >> application.env
git add . && git commit -m "feat: them key cong thanh toan"
git rm application.env && echo "application.env" > .gitignore
git add .gitignore && git commit -m "fix: xoa file env"
```

Giờ thư mục làm việc không còn file đó. Nhưng:

```bash
git log --oneline -S sk_test_           # tìm commit thêm hoặc bớt chuỗi này
git show HEAD~1:application.env         # đọc file ở commit trước
git grep sk_test_ $(git rev-list --all) # tìm trong MỌI commit
```

Kết quả thật (mã commit của bạn sẽ khác):

```
d9c1ccf fix: xoa file env
58bcab7 feat: them key cong thanh toan

DB_URL=jdbc:postgresql://localhost/tickethub
PAYMENT_API_KEY=sk_test_51DEMOxxxxxxxx

58bcab7e644be0dbf96b6cc56f514c99d92551f0:application.env:PAYMENT_API_KEY=sk_test_51DEMOxxxxxxxx
```

Vì sao? Như [G1.01](../gd1-cong-cu/01-git-co-ban.md) đã giảng, mỗi commit là một **ảnh chụp** trỏ tới các blob nội dung. Commit "xóa file" chỉ tạo một ảnh chụp **mới** không có file đó; ảnh chụp cũ và blob cũ vẫn nguyên vẹn. Ai `clone` repo là có toàn bộ lịch sử.

Và nếu đã `push` lên GitHub công khai: có những bot quét GitHub liên tục để tìm key, nhiều khi chỉ trong vài phút sau khi push. Hãy coi secret đã push là **đã bị lộ**, bất kể repo công khai hay riêng tư.

### 10.2. Xử lý đúng thứ tự

| # | Việc | Vì sao ở vị trí này |
|---|---|---|
| 1 | **Thu hồi và thay secret ngay** (revoke/rotate): tạo key mới ở trang quản trị cổng thanh toán, vô hiệu key cũ | Đây là bước **duy nhất** thật sự chặn kẻ tấn công. Mọi bước sau chỉ là dọn dẹp |
| 2 | Cập nhật key mới vào secret manager / CI secrets, deploy | Để hệ thống chạy tiếp với key mới |
| 3 | **Điều tra**: xem log của cổng thanh toán (hoặc log truy cập DB) trong khoảng từ lúc push tới lúc thu hồi | Biết đã bị lạm dụng chưa, có cần báo cáo, hoàn tiền không |
| 4 | (Tùy) Viết lại lịch sử Git để gỡ secret, ví dụ bằng công cụ `git filter-repo` (`--replace-text` hoặc `--invert-paths --path application.env`), rồi `push --force` | Giảm rác, tránh công cụ quét báo động mãi. **Không** thay được bước 1 |
| 5 | Báo mọi người clone lại; xử lý fork, PR cũ, bản cache | Viết lại lịch sử không xóa được bản đã có trên máy người khác, trong fork, hay trong tham chiếu PR trên GitHub (có thể phải nhờ GitHub Support) |
| 6 | **Phòng lần sau**: `.env` vào `.gitignore`, gitleaks trong hook và trong CI, bật GitHub secret scanning và push protection | Chặn từ gốc |
| 7 | Viết postmortem ngắn, không đổ lỗi ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)) | Để cả team học |

Sai lầm kinh điển là làm bước 4 trước, mất cả buổi chiều viết lại lịch sử, trong khi key vẫn còn hiệu lực.

Với TicketHub: repo đã dùng `core.hooksPath .githooks` (hook `commit-msg`, `pre-push`). Ở M7 có thể thêm một hook chạy gitleaks, cộng một job gitleaks trong CI để chặn cả những ai chưa bật hook.

---

## 11. Luyện tập

Viết mọi file vào một thư mục nháp **ngoài repo**, chạy bằng `java TenFile.java`. Quy tắc tự học như bài [G0.09](../gd0-nen-tang/09-heap.md): kẹt 20 phút thì mở gợi ý; đã mở lời giải thì xóa code, đợi 10 phút, viết lại.

### Bài 1 (giấy): chọn công cụ

Với mỗi việc, chọn một trong: encoding, hash nhanh (SHA-256), hash mật khẩu (Argon2id), HMAC, AES-GCM, chữ ký bất đối xứng, không lưu.

1. Lưu mật khẩu đăng nhập của người tổ chức sự kiện.
2. Lưu số CCCD của khách khi cần đối chiếu tại cửa.
3. Mã QR trên vé: nhân viên check-in quét **offline**, phải chắc vé không bị làm giả.
4. Lưu số thẻ để "khách lần sau khỏi nhập lại".
5. Kiểm tra file SBOM tải về không bị hỏng.
6. Đưa ảnh avatar vào JSON.

<details>
<summary>🔑 Đáp án</summary>

1. Argon2id (hoặc để Keycloak lo).
2. AES-GCM với khóa trong KMS (envelope), vì cần đọc lại bản gốc để đối chiếu.
3. Chữ ký bất đối xứng (Ed25519): TicketHub ký nội dung vé bằng khóa bí mật; máy quét chỉ cần khóa công khai, không giữ bí mật gì, mất máy quét cũng không làm giả vé được. HMAC cũng chạy được nhưng mọi máy quét phải giữ secret, mất một máy là lộ.
4. Không lưu. Dùng tính năng lưu thẻ (token) của cổng thanh toán.
5. Hash nhanh SHA-256, so với checksum công bố. (Muốn chắc **ai** phát hành thì cần thêm chữ ký.)
6. Encoding Base64.

</details>

### Bài 2: dò mật khẩu, rồi thêm salt

Chạy `DoMatKhau.java` ở mục 3.2. Sau đó viết phiên bản có salt: mỗi dòng có `salt` ngẫu nhiên 16 byte, hash là `sha256(salt + password)`. Viết lại vòng dò, có đếm số lần gọi SHA-256.

**Kết quả mong đợi:** vẫn dò ra `an`, `binh`, `chi` (vì salt công khai và hash vẫn nhanh), **nhưng** hash của `an` và `chi` giờ khác nhau, và kẻ tấn công không thể tính sẵn một lần cho cả bảng nữa. Số lần gọi SHA-256 khi dò là **13** (dừng sớm khi tìm thấy; tối đa 4 × 5 = 20). Với bản không salt, chỉ cần tính sẵn 5 hash của danh sách rồi tra cho cả bảng.

<details>
<summary>💡 Gợi ý</summary>

Dùng `md.update(salt)` rồi `md.digest(passwordBytes)`. Lưu salt dạng hex trong record `LeakedRow(String email, String saltHex, String hash)`. Đặt lại bộ đếm về 0 sau khi tạo dữ liệu giả.

</details>

<details>
<summary>🔑 Lời giải</summary>

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;

public class DoMatKhauCoSalt {
  record LeakedRow(String email, String saltHex, String hash) {}

  static final SecureRandom RANDOM = new SecureRandom();
  static int calls = 0;

  public static void main(String[] args) throws Exception {
    List<LeakedRow> leaked =
        List.of(
            row("an@example.com", "123456"),
            row("binh@example.com", "matkhau"),
            row("chi@example.com", "123456"),
            row("dung@example.com", "Xq7!vR2#pLm9@wZ4"));
    calls = 0;

    List<String> wordlist = List.of("password", "123456", "qwerty", "matkhau", "iloveyou");
    for (LeakedRow r : leaked) {
      byte[] salt = HexFormat.of().parseHex(r.saltHex());
      String found = "(không tìm thấy)";
      for (String guess : wordlist) {
        if (saltedSha256Hex(salt, guess).equals(r.hash())) {
          found = guess;
          break;
        }
      }
      System.out.printf("%-18s %s...  ->  %s%n", r.email(), r.hash().substring(0, 12), found);
    }
    System.out.println("Số lần gọi SHA-256 khi dò: " + calls);
  }

  static LeakedRow row(String email, String password) throws Exception {
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    return new LeakedRow(email, HexFormat.of().formatHex(salt), saltedSha256Hex(salt, password));
  }

  static String saltedSha256Hex(byte[] salt, String s) throws Exception {
    calls++;
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    md.update(salt);
    return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
  }
}
```

Một lần chạy thật:

```
an@example.com     11ff6894308f...  ->  123456
binh@example.com   c799578f2270...  ->  matkhau
chi@example.com    d32914d19616...  ->  123456
dung@example.com   3dd8fe244865...  ->  (không tìm thấy)
Số lần gọi SHA-256 khi dò: 13
```

13 = 2 (an) + 4 (binh) + 2 (chi) + 5 (dung). Kết luận: salt **không** cứu được mật khẩu yếu khi hash nhanh. Phải dùng hash chậm (mục 3.5).

</details>

### Bài 3: lỗi ECB và lỗi lặp nonce

Gộp hai trích đoạn ở mục 4.2 và 4.4 thành `EcbVaNonce.java` và chạy. **Kết quả mong đợi:** hai khối ECB in ra giống hệt nhau; dòng cuối in `Khôi phục p2: the: 5500 0000 0000 0004`.

<details>
<summary>🔑 File đầy đủ</summary>

```java
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class EcbVaNonce {
  public static void main(String[] args) throws Exception {
    KeyGenerator kg = KeyGenerator.getInstance("AES");
    kg.init(256);
    SecretKey key = kg.generateKey();
    HexFormat hex = HexFormat.of();

    // 1. ECB: khối 16 byte giống nhau -> ciphertext giống nhau
    byte[] two = "SEAT=A1;PAID=YESSEAT=A1;PAID=YES".getBytes(StandardCharsets.UTF_8); // 2 khối y hệt
    Cipher ecb = Cipher.getInstance("AES/ECB/PKCS5Padding");
    ecb.init(Cipher.ENCRYPT_MODE, key);
    String ct = hex.formatHex(ecb.doFinal(two));
    System.out.println("ECB khối 1: " + ct.substring(0, 32));
    System.out.println("ECB khối 2: " + ct.substring(32, 64));

    // 2. GCM dùng lại nonce: c1 XOR c2 == p1 XOR p2
    byte[] nonce = new byte[12]; // CỐ Ý dùng cùng nonce cho 2 tin nhắn
    byte[] p1 = "the: 4111 1111 1111 1111".getBytes(StandardCharsets.UTF_8);
    byte[] p2 = "the: 5500 0000 0000 0004".getBytes(StandardCharsets.UTF_8);
    byte[] c1 = gcm(key, nonce, p1);
    byte[] c2 = gcm(key, nonce, p2);
    // Kẻ tấn công chỉ có c1, c2, và đoán được p1 -> khôi phục p2
    byte[] recovered = new byte[p1.length];
    for (int i = 0; i < p1.length; i++) recovered[i] = (byte) (c1[i] ^ c2[i] ^ p1[i]);
    System.out.println("Khôi phục p2: " + new String(recovered, StandardCharsets.UTF_8));
  }

  static byte[] gcm(SecretKey key, byte[] nonce, byte[] p) throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
    return c.doFinal(p);
  }
}
```

</details>

**Câu hỏi thêm:** trong ví dụ nonce, vòng lặp chỉ chạy tới `p1.length` dù `c1` dài hơn 16 byte. 16 byte thừa đó là gì?

<details><summary>Đáp án</summary>Là tag xác thực GCM, nằm ở cuối kết quả <code>doFinal</code>. Nó không phải phần bản rõ XOR keystream nên không dùng trong phép khôi phục.</details>

### Bài 4: tự viết `constantTimeEquals`

Viết `static boolean constantTimeEquals(byte[] a, byte[] b)` không thoát sớm theo nội dung. **Tự kiểm tra** với `x = {1, 2, 3, 4}`: so với `{1, 2, 3, 4}` → `true`; `{1, 2, 3, 5}` → `false`; `{9, 2, 3, 4}` → `false`; `{1, 2, 3}` → `false`. Kết quả phải trùng `MessageDigest.isEqual`.

<details><summary>🔑 Lời giải</summary>

Xem đoạn code ở mục 6.3 (đã chạy với đúng bốn ca trên, ra `true false false false`). Điểm mấu chốt: `diff |= a[i] ^ b[i]` không có `if` nào phụ thuộc vào giá trị byte, nên số bước luôn bằng `a.length`. Kiểm tra độ dài trước là chấp nhận được vì độ dài chữ ký (32 byte với HMAC-SHA256) là công khai.

</details>

### Bài 5: dọn một secret bị lộ

Làm lại thí nghiệm ở mục 10.1 trong repo thử. Sau đó **viết ra giấy** kế hoạch xử lý theo thứ tự cho tình huống: key là `sk_live_...` thật, đã push lên repo công khai 3 ngày trước.

<details><summary>🔑 Đáp án mẫu</summary>

(1) Vào trang quản trị cổng thanh toán, thu hồi key, tạo key mới. (2) Cập nhật key mới vào secret manager và CI secrets, deploy lại, kiểm tra thanh toán chạy. (3) Tải log giao dịch và log API của cổng trong 3 ngày, tìm giao dịch, hoàn tiền, thay đổi cấu hình lạ. (4) Gỡ khỏi lịch sử bằng `git filter-repo`, `push --force`, báo mọi người clone lại; liên hệ GitHub Support nếu còn trong tham chiếu PR hay fork. (5) Thêm `.env` vào `.gitignore`, bật push protection, thêm gitleaks. (6) Postmortem.

</details>

### Bài 6 (thiết kế): tìm khách theo số điện thoại mà không lưu số rõ

Nhân viên hỗ trợ cần tìm khách theo số điện thoại. Cột `phone_enc` (AES-GCM) không tìm được, vì mỗi lần mã hóa ra bản mã khác. Thiết kế thêm một cột để tìm kiếm chính xác, sao cho kẻ đọc trộm DB không dò ngược được.

<details>
<summary>💡 Gợi ý</summary>

Cần một giá trị **tất định** (cùng số thì cùng giá trị) nhưng kẻ không có khóa không tính được. Vì sao `sha256(phone)` không đủ? (Số điện thoại di động Việt Nam chỉ có cỡ vài trăm triệu khả năng.)

</details>

<details>
<summary>🔑 Lời giải</summary>

Thêm cột `phone_index = HMAC-SHA256(index_key, chuẩn_hóa(phone))`, gọi là **blind index**. `index_key` là khóa riêng (khác khóa mã hóa), nằm trong secret manager. Tìm kiếm: chuẩn hóa số nhân viên gõ, tính HMAC, `WHERE phone_index = ?`.

- **Chuẩn hóa** là bắt buộc: `0901 234 567` và `+84 901-234-567` phải ra cùng chỉ mục.
- `sha256(phone)` không đủ vì không gian số điện thoại nhỏ: dò hết vài trăm triệu khả năng chỉ mất chưa tới một giây trên GPU. HMAC có khóa thì kẻ không có khóa không dò được.
- Giá phải trả: blind index lộ ra "hai khách này cùng số điện thoại", và chỉ hỗ trợ so khớp **chính xác** (không tìm theo vài số đầu).

```java
static String phoneIndex(byte[] indexKey, String rawPhone) throws Exception {
  String digits = rawPhone.replaceAll("[^0-9]", "");
  if (digits.startsWith("84")) {
    digits = "0" + digits.substring(2);
  }
  Mac mac = Mac.getInstance("HmacSHA256");
  mac.init(new SecretKeySpec(indexKey, "HmacSHA256"));
  return HexFormat.of().formatHex(mac.doFinal(digits.getBytes(StandardCharsets.UTF_8)));
}
```

Đã chạy thử: `phoneIndex(k, "0901 234 567")` và `phoneIndex(k, "+84 901-234-567")` cho cùng một kết quả. (Hàm chuẩn hóa ở đây cố ý đơn giản; ngoài đời dùng thư viện như libphonenumber.)

</details>

---

## 12. Áp dụng vào TicketHub (M7)

Phần này đi qua các **quyết định thiết kế** cho M7. Không có code hoàn chỉnh: bạn tự làm trong story tương ứng khi tới M7.

### 12.1. Quyết định 1: ai lưu mật khẩu?

| Phương án | Ưu | Nhược |
|---|---|---|
| **Keycloak** (hoặc IdP khác) lo đăng nhập | Hash mật khẩu, khóa tài khoản, MFA, đặt lại mật khẩu có sẵn và được nhiều người kiểm tra | Thêm một hệ thống phải vận hành |
| Tự làm trong Spring Security với Argon2id | Toàn quyền, ít thành phần | Phải tự làm đúng mọi thứ ở mục 3, cộng quên mật khẩu, khóa tài khoản |

Khuyến nghị cho M7: Keycloak, vì mục tiêu của M7 là học OAuth2/OIDC ([G8.02](02-authentication.md)). Nếu tự làm: `Argon2PasswordEncoder` qua `DelegatingPasswordEncoder` để nâng cấp được sau này, và rate limit endpoint đăng nhập (mục 3.8).

### 12.2. Quyết định 2: bảng secret của M7

| Secret | Loại | Nơi lưu ở production | Xoay vòng |
|---|---|---|---|
| Mật khẩu PostgreSQL | Mật khẩu dịch vụ | Secret manager (cân nhắc secret động của Vault) | Định kỳ, hoặc tự động nếu dùng secret động |
| Khóa ký JWT | Do Keycloak giữ (RS256) | Trong Keycloak | Keycloak hỗ trợ nhiều khóa, `kid` |
| API key cổng thanh toán | API key | Secret manager | Khi nghi lộ; quy trình chồng lấn |
| **Secret webhook thanh toán** | Khóa HMAC | Secret manager | Chồng lấn: app chấp nhận danh sách secret ([G8.05](05-bao-mat-api-supply-chain.md)) |
| Khóa mã hóa dữ liệu cá nhân (KEK) | Master key | KMS, không bao giờ rời KMS | KMS hỗ trợ xoay; DEK gói lại |
| Khóa blind index | Khóa HMAC | Secret manager | Khó xoay (phải tính lại cả cột); ghi rõ trong ADR |
| Mật khẩu SMTP / API key email | API key | Secret manager | Định kỳ |

### 12.3. Quyết định 3: dữ liệu cá nhân nào mã hóa tầng ứng dụng?

- Số điện thoại: `phone_enc` (AES-GCM, AAD = id khách) + `phone_index` (blind index).
- Email: thường **không** mã hóa tầng ứng dụng vì dùng để đăng nhập và gửi vé hằng ngày; dựa vào mã hóa ổ đĩa và phân quyền DB. Đây là đánh đổi, ghi vào ADR.
- Số thẻ: **không lưu**.

### 12.4. Quyết định 4: chuẩn bị repo

- Thêm `.env` vào `.gitignore` **trước** khi có file `.env` đầu tiên; commit `.env.example` chỉ có tên biến và giá trị giả.
- Thêm gitleaks vào hook (thư mục `.githooks/`) và một job trong CI.
- Không log secret, không log header `Authorization`, không log body webhook đầy đủ nếu có dữ liệu cá nhân ([G7.01](../gd7-giam-sat/01-logging.md)).

### 12.5. Test cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | Hai khách cùng mật khẩu | Đăng ký | Hai chuỗi lưu khác nhau |
| 2 | Chuỗi lưu bằng tham số cũ (cost thấp) | Đăng nhập đúng | Thành công, và chuỗi lưu được cập nhật sang tham số mới |
| 3 | Số điện thoại đã mã hóa | Sửa 1 byte của `phone_enc` trong DB rồi đọc | Ném lỗi xác thực, không trả dữ liệu rác |
| 4 | `phone_enc` của khách A | Chép sang dòng của khách B rồi đọc | Ném lỗi xác thực (AAD) |
| 5 | Khách đăng ký với `+84 901-234-567` | Nhân viên tìm `0901234567` | Tìm thấy (chuẩn hóa) |
| 6 | Mã hóa cùng dữ liệu 1.000 lần | So nonce | Không có hai nonce trùng nhau |
| 7 | App khởi động thiếu biến `PAYMENT_WEBHOOK_SECRET` | Start | **Dừng ngay** với thông báo rõ ràng, không chạy với giá trị mặc định |

Test 7 đáng chú ý: một giá trị mặc định kiểu `@Value("${payment.webhook.secret:dev-secret}")` sẽ khiến production lặng lẽ chạy với secret ai cũng biết nếu cấu hình bị thiếu.

### 12.6. Ghi chú cho ADR

```markdown
# ADR-00xx: Lưu trữ dữ liệu nhạy cảm và secret ở M7

## Quyết định
- Mật khẩu: Keycloak (thuật toán hash theo cấu hình realm). Không lưu mật khẩu trong DB của TicketHub.
- Số điện thoại: AES-256-GCM, envelope encryption với KEK trong KMS; AAD = customer id;
  blind index HMAC-SHA256 để tìm kiếm chính xác.
- Thẻ thanh toán: không lưu, chỉ lưu token và 4 số cuối từ cổng.
- Secret: secret manager ở staging/production; .env (gitignored) ở dev; gitleaks ở hook và CI.

## Đã cân nhắc
- Mã hóa email: bỏ, vì cần tra cứu hằng ngày; dựa vào mã hóa ổ đĩa + phân quyền DB.
- Pepper: chưa cần ở M7, xem lại nếu tự quản lý mật khẩu.

## Hệ quả
- Không tìm số điện thoại theo tiền tố được.
- Xoay khóa blind index phải tính lại cả cột.
```

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| "Mã hóa" mật khẩu bằng Base64 | Base64 là encoding, ai cũng giải được (mục 2.2) | Argon2id/bcrypt |
| Lưu mật khẩu bằng SHA-256, kể cả có salt | Hash nhanh, GPU thử hàng tỷ lần mỗi giây (mục 3.3) | Hash chậm có salt |
| Mã hóa mật khẩu bằng AES | Khóa nằm trên server, lấy được khóa là đọc hết | Hash một chiều |
| Dùng chung một salt cho mọi người | Mất tác dụng chống bảng tính sẵn và lộ người trùng mật khẩu | Salt ngẫu nhiên riêng từng người |
| `Cipher.getInstance("AES")` | Mặc định là ECB, lộ khuôn mẫu (mục 4.2) | `"AES/GCM/NoPadding"` |
| Nonce GCM cố định, hoặc bộ đếm reset về 0 sau restart | Lặp nonce làm lộ dữ liệu (mục 4.4) | Nonce ngẫu nhiên sinh bên trong hàm mã hóa |
| Nuốt `AEADBadTagException` | Đó là dấu hiệu dữ liệu bị sửa | Từ chối, ghi log cảnh báo |
| So chữ ký bằng `equals` | Lộ thông tin qua thời gian (mục 6.2) | `MessageDigest.isEqual` trên byte |
| Tự ghép `sha256(secret + msg)` | Length extension (mục 6.1) | HMAC |
| Secret JWT là một từ dễ nhớ | Dò ngoại tuyến từ một token (mục 3.10) | 32 byte ngẫu nhiên, hoặc RS256/ES256 |
| Lỡ commit key, chỉ xóa file | Lịch sử Git còn nguyên (mục 10.1) | Thu hồi key trước tiên |
| Giá trị mặc định cho secret trong cấu hình | Production chạy với secret ai cũng biết | Thiếu secret thì không khởi động |
| Dữ liệu thật của khách trên staging | Staging thường được bảo vệ kém hơn | Dữ liệu giả hoặc đã ẩn danh hóa |
| Lưu số thẻ "cho tiện" | Rủi ro và gánh nặng PCI DSS | Token của cổng thanh toán |

---

## 14. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Phân biệt encoding, hashing và encryption. Cho ví dụ mỗi loại.</summary>

Encoding đổi dạng biểu diễn, ai cũng đảo ngược được, không có khóa (Base64 để đưa byte vào JSON). Hashing là một chiều, đầu ra cố định độ dài, dùng để kiểm tra toàn vẹn (SHA-256 checksum) hoặc lưu mật khẩu (Argon2id). Encryption đảo ngược được nếu có khóa, dùng để giữ bí mật dữ liệu cần đọc lại (AES-GCM cho số điện thoại, TLS cho dữ liệu trên mạng). Nói thêm HMAC (hash có khóa, chứng minh nguồn gốc) và chữ ký số (bất đối xứng, ai cũng kiểm được) là điểm cộng.

</details>

<details>
<summary><b>Q2.</b> Vì sao không dùng SHA-256 để lưu mật khẩu? Salt giải quyết được gì?</summary>

SHA-256 thiết kế để nhanh; GPU thử hàng chục tỷ phỏng đoán mỗi giây, nên mật khẩu do người chọn bị dò ra nhanh. Salt ngẫu nhiên riêng từng người chặn bảng tính sẵn (rainbow table), giấu chuyện hai người trùng mật khẩu, và buộc kẻ tấn công dò riêng từng người. Nhưng salt không làm mỗi phỏng đoán đắt hơn. Cần thêm hash cố ý chậm và tốn bộ nhớ (Argon2id, scrypt, bcrypt) với tham số chỉnh được để tăng dần theo phần cứng.

</details>

<details>
<summary><b>Q3.</b> AES-GCM khác AES-CBC thế nào? Nonce reuse nguy hiểm ra sao?</summary>

GCM là mã hóa có xác thực (AEAD): vừa giấu nội dung vừa phát hiện sửa đổi bằng tag, hỗ trợ AAD. CBC chỉ giấu nội dung, phải tự ghép MAC, ghép sai dẫn tới padding oracle. GCM dựa trên chế độ đếm: cùng khóa và nonce thì cùng keystream, XOR hai bản mã ra XOR hai bản rõ, và còn lộ khóa xác thực cho phép giả tag. Nonce 96 bit ngẫu nhiên an toàn tới khoảng 2³² lần mã hóa mỗi khóa.

</details>

<details>
<summary><b>Q4.</b> Envelope encryption là gì, vì sao các dịch vụ KMS dùng nó?</summary>

Dữ liệu mã hóa bằng data key (DEK); DEK được gói bằng master key (KEK) nằm trong KMS và không bao giờ rời KMS; lưu DEK đã gói cạnh dữ liệu. Lợi ích: KMS chỉ xử lý phần nhỏ (DEK) nên nhanh và rẻ; xoay KEK chỉ cần gói lại DEK, không mã hóa lại dữ liệu; mọi lần mở DEK đi qua KMS nên có phân quyền và log kiểm toán; hủy DEK để xóa dữ liệu bằng mật mã.

</details>

<details>
<summary><b>Q5.</b> Bạn phát hiện một API key production trong lịch sử Git. Làm gì, theo thứ tự nào?</summary>

Thu hồi và thay key ngay (bước duy nhất thật sự chặn kẻ tấn công), cập nhật key mới vào secret manager và deploy, điều tra log trong khoảng bị lộ, rồi mới dọn lịch sử Git (filter-repo, force push, xử lý fork và clone), bật secret scanning và push protection, viết postmortem. Giải thích được vì sao "xóa file rồi commit" không đủ (commit là ảnh chụp, lịch sử giữ blob cũ) là điểm cộng.

</details>

<details>
<summary><b>Q6.</b> Vì sao so sánh chữ ký phải dùng hàm thời gian hằng định?</summary>

So sánh thông thường dừng ở byte khác đầu tiên, nên thời gian phản hồi tiết lộ số byte đúng. Kẻ tấn công đo thời gian để đoán từng byte, giảm độ khó từ 2²⁵⁶ xuống cỡ vài nghìn lượt đoán (cần nhiều phép đo mỗi lượt). Hàm hằng định như `MessageDigest.isEqual` luôn xét đủ mọi byte, thời gian chỉ phụ thuộc độ dài.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt

- Encoding để chở dữ liệu, hash để lấy dấu vân tay, HMAC để chứng minh nguồn gốc bằng khóa chung, mã hóa để giữ bí mật có thể đọc lại, chữ ký số để ai cũng kiểm được mà chỉ một người ký được.
- Mật khẩu: hash **chậm**, **tốn bộ nhớ**, **có salt riêng**: Argon2id > scrypt > bcrypt > PBKDF2. Hash chậm đi kèm rate limit đăng nhập.
- Khóa do máy sinh (32 byte ngẫu nhiên) thì không cần hash chậm; secret JWT yếu bị dò ngoại tuyến.
- Mã hóa dữ liệu: AES-GCM, nonce ngẫu nhiên không bao giờ lặp, có AAD; không ECB.
- So chữ ký bằng `MessageDigest.isEqual`.
- At rest: mã hóa ổ đĩa luôn bật; mã hóa tầng ứng dụng cho dữ liệu cực nhạy cảm; envelope encryption với KMS. Tốt nhất là không lưu.
- Secret: không trong Git, code, log; `.env` gitignored ở dev; secret manager ở production; xoay vòng có giai đoạn chồng lấn; lộ thì thu hồi trước, dọn sau.

### 15.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Salt có bí mật không? | Không, lưu cạnh hash |
| Salt không chặn được gì? | Dò một người cụ thể khi hash nhanh |
| Vì sao Argon2id chống GPU tốt hơn bcrypt? | Bắt mỗi lần đoán dùng nhiều RAM |
| bcrypt bỏ qua phần nào của mật khẩu? | Sau 72 byte |
| `Cipher.getInstance("AES")` dùng chế độ gì? | ECB với nhà cung cấp mặc định của JDK |
| Bản mã GCM lưu trữ gồm những phần nào? | Nonce 12 byte + ciphertext + tag 16 byte |
| AAD để làm gì? | Buộc bản mã vào ngữ cảnh (ví dụ id khách) |
| HS256 là gì? | HMAC-SHA256 |
| Bước đầu tiên khi lộ secret? | Thu hồi và thay secret |
| Envelope encryption: khóa nào không rời KMS? | Master key (KEK) |

### 15.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao công ty bị lộ cơ sở dữ liệu mà mật khẩu của tôi vẫn có thể an toàn, nhưng nếu mật khẩu của tôi là 123456 thì không?"** Nếu bạn nói được cả ý vân tay, ý salt và ý "mỗi lần đoán tốn nửa giây", là bạn đã hiểu bài.

### 15.4. Luyện thêm

- **Cryptopals** (cryptopals.com), Set 1–2: tự phá ECB và vài lỗi mật mã kinh điển, để thấm vì sao không tự chế mật mã.
- **OWASP Juice Shop**: tìm các thử thách liên quan tới mật khẩu và mã hóa yếu.

## Đọc thêm

- OWASP Cheat Sheet Series: *Password Storage*, *Cryptographic Storage*, *Secrets Management*, *Key Management*.
- Jean-Philippe Aumasson, *Serious Cryptography* (No Starch Press): các chương về hash, mã hóa khối, chế độ mã hóa, xác thực tin nhắn.
- NIST SP 800-38D: đặc tả GCM, phần giới hạn số lần dùng nonce ngẫu nhiên.
- NIST SP 800-63B: hướng dẫn về mật khẩu (độ dài, kiểm tra danh sách mật khẩu đã lộ).
- Tài liệu Google Tink (developers.google.com/tink) và HashiCorp Vault (developer.hashicorp.com/vault).
- GitHub Docs: *Removing sensitive data from a repository*.
