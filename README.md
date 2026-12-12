# KongCrates 0.4.0
Plugin rương thưởng dành cho Paper 1.21.x, Java 21, Maven.
## Cài đặt
Chạy `mvn clean package`, chép target/KongCrates-0.4.0.jar vào plugins và khởi động lại server. Xóa JAR cũ nhưng giữ thư mục cấu hình.
## Sử dụng
- /kc editor: quản lý rương, phần thưởng, chìa khóa, vị trí và hoạt ảnh.
- /kc create <id>: tạo rương.
- /kc bind <id>: gắn rương vào block đang nhìn.
- /kc give <player> <id> [amount]: cấp chìa khóa.
- /kc preview <id>, /kc open <id>, /kc list, /kc unbind, /kc reload.
- Chuột trái xem thưởng; chuột phải mở.
- Hoạt ảnh: orbit (xoay vòng), rise (bay lên), instant (tức thì).
- Mở thử chỉ mô phỏng, không cấp vật phẩm.
- Phần thưởng thật được cấp ngay sau khi trừ chìa khóa; hoạt ảnh chỉ là trình diễn, để tránh mất thưởng khi thoát game.
- Quyền: kongcrates.admin, kongcrates.use.
- Tối đa 54 phần thưởng/rương. Trọng số là tỉ lệ tương đối.
- Dữ liệu YAML cũ được giữ nguyên. Tên rương/chìa khóa do admin đặt không tự dịch.
## Giới hạn
Chưa có model rương mở nắp riêng, resource pack, chìa khóa ảo hoặc cơ sở dữ liệu. Cần kiểm thử trên server thực tế.

## Phase 04
Chỉnh tỉ lệ trúng trực tiếp trong GUI; các phần thưởng khác tự điều chỉnh theo tỉ lệ tương đối. Với một phần thưởng, xác suất là 100%. Thêm lốc xoáy, con lắc, bùng nổ và vòng quay may mắn. Chữ nổi và particle tự cập nhật ở các vị trí đã gắn, chỉ trong chunk đang tải. Chưa có model mở nắp riêng.
