# KongCrates 1.0.1
Plugin rương thưởng dành cho Paper 1.21.x, Java 21, Maven.
## Cài đặt
Chạy `mvn clean package`, chép target/KongCrates-1.0.1.jar vào plugins và khởi động lại server. Xóa JAR cũ nhưng giữ thư mục cấu hình.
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

## Phase 05
Trong /kc editor chọn rương > Model rương. Có 4 model ghép BlockDisplay (gỗ, hoàng kim, pha lê, hắc ám) với nắp mở khi chạy hoạt ảnh, hoặc giữ block gốc. Model nằm trên block đã gắn; tương tác với block bên dưới. Model vật phẩm riêng sao chép từ túi đồ; chỉ nghiêng/nâng khi mở, không có khớp nắp riêng. Kích thước 0.5–1.5. Có thể dùng mẫu giấy CustomModelData 735001. /kc pack export xuất 2 ZIP mẫu vào plugins/KongCrates/resourcepacks, dành cho client 1.21–1.21.3 và 1.21.4; bản mới hơn cần pack phù hợp. Pack mẫu dùng texture vanilla, có thể xung đột với pack khác sửa paper.json; cần merge. Đưa ZIP lên hosting HTTP(S) trực tiếp, đặt resource-pack.url và resource-pack.sha1 (SHA-1 của ZIP), bật auto-send nếu muốn gửi lúc vào server. /kc pack gửi thử cho admin. Không có hosting tự động. Không cần pack cho 4 model BlockDisplay. Chưa kiểm thử trực tiếp trên server.

## Phase 05.1
Thêm 8 hoạt ảnh nhiều vật phẩm: thiên hà, xoắn kép, đài phun báu vật, vương miện, cổng không gian, mưa sao băng, hoa sen ánh sáng, vòng quay báu vật. Mở thử chỉ tại vị trí thuộc rương đang sửa; nếu nhiều vị trí, chọn trong menu. Cần đứng trong 32 ô, cùng thế giới, không tốn chìa khóa hoặc nhận thưởng. Sửa lỗi CratePacks thiếu Listener.

## Phase 05.2
Model nằm ngay tại block bind, không đặt phía trên nữa. Block thật và dữ liệu của nó giữ nguyên trên server; người chơi gần rương nhận block barrier ảo và model có Interaction hitbox. Khi bỏ model hoặc unbind, plugin gửi lại block thật. Collision vật lý vẫn theo block thật; creative cầm barrier có thể thấy biểu tượng barrier. Chưa kiểm thử trực tiếp trên client. Các tọa độ và hoạt ảnh cũ giữ nguyên.

## Phase 06
Chọn loại chìa khóa trong /kc editor > Cài đặt chìa khóa. /kc keys xem ví ảo. /kc give cấp theo loại hiện tại. /kc vkey give|take|check <player> <id> <amount> (check dùng 0). SQLite mặc định; MySQL cần tạo database và cấu hình URL, user, password rồi restart. Driver được Paper tải từ Maven Central. Chuyển loại không tự chuyển đổi chìa khóa cũ. Phần thưởng phóng lớn 2.3 lần khi công bố, giữ khoảng 3.4 giây. Chế độ tức thì không trình diễn. SQL đồng bộ trên main thread, chưa phù hợp server tải lớn; chưa có giao dịch nguyên tử giữa SQL và inventory.

## Phase 07
/kc editor > Phần thưởng > Tạo phần thưởng đặc biệt hoặc chọn phần thưởng cũ > Phần thưởng nâng cao. Hỗ trợ tiền Vault (cần Vault và economy provider), tối đa 20 lệnh console với {player}/{uuid}, tối đa 27 stack kèm, icon đại diện tùy chọn cấp thật, tên/mô tả, 5 độ hiếm và thông báo toàn server. Rank/permission/điểm sử dụng lệnh của plugin tương ứng; không có hệ thống rank riêng. Mở thử chỉ trình diễn. Rương có phần thưởng tiền mà thiếu economy hoặc phần thưởng rỗng sẽ bị khóa mở. Tiền thất bại sẽ thử hoàn key; lệnh console thất bại được ghi log và không rollback phần thưởng đã cấp. Chưa có giao dịch nguyên tử giữa inventory, database và plugin bên ngoài. Chỉ cấp quyền kongcrates.admin cho admin đáng tin cậy vì có thể cấu hình lệnh console.

## Phase 08
/kc menu: menu người chơi, số key, lượt mở, mở 1/5/10 khi đứng gần rương. /kc skip bật/tắt hoạt ảnh. Editor hiển thị model hiện tại và block bind. Bảo hiểm và mốc thưởng chỉnh trong editor; bảo hiểm chỉ chọn Huyền thoại/Thần thoại, cần có ít nhất một phần thưởng loại này. Thống kê bắt đầu từ phiên bản này. PlaceholderAPI tùy chọn: %kongcrates_keys_vip%, %kongcrates_opens_vip%, %kongcrates_pity_vip% (thay vip bằng ID rương). Placeholder chỉ trả dữ liệu trên main thread; async trả chuỗi rỗng. Hologram số key theo từng người và âm thanh tùy chỉnh chưa triển khai. SQL và mở nhiều rương vẫn đồng bộ; chưa có giao dịch nguyên tử giữa các hệ thống.

## Phase 09
/kc history hoặc Nhật ký trong /kc editor: lọc theo UUID/tên đã cache, ID rương, lịch sử mở và thay đổi key, phân trang. Thống kê tỷ lệ trúng thực tế từ dữ liệu ghi nhận kể từ 0.9.0; không hồi tạo lịch sử cũ. Nhật ký key vật lý chỉ theo các thao tác của KongCrates, không theo trao đổi bên ngoài. Danh sách rương trong editor dùng item model hiện tại (model ghép dùng icon đại diện). Thêm 8 hoạt ảnh BlockDisplay: máy quay dọc, cổng kho báu, lồng hắc ám, trụ ánh sáng, pha lê nở, băng vỡ, máy cơ khí, vòng thiên quang. SQL vẫn đồng bộ; chưa có rollback nguyên tử giữa database và inventory/plugin khác.

## Phase 10 (1.0.0)
Trong /kc editor > rương > Hoạt ảnh > Màu sắc và âm thanh: chọn 7 bảng màu, mật độ 0–3, tên Sound hoặc none. Giữ 23 chế độ. Hologram key cá nhân trong 24 block (hologram.show-keys: false để tắt), cache số dư làm mới 5 giây. limits.animations mặc định 24 phiên. /kc backup lưu config.yml, vi.yml và snapshot SQLite; MySQL dùng mysqldump riêng. Khôi phục thủ công: tắt server, sao lưu dữ liệu hiện có, thay file từ cùng thư mục backup rồi bật server. vi.yml hiện chỉ hỗ trợ prefix và ghi đè thông báo bằng khóa Base64 URL-safe của nội dung gốc UTF-8; GUI vẫn dùng tiếng Việt tích hợp. Nhập cancel/huy/hủy để thoát nhập chat. Các truy vấn ghi và lịch sử vẫn đồng bộ; chưa có giao dịch nguyên tử với inventory/Vault/console. Cần kiểm thử trực tiếp trước khi dùng production. Không có Animation Studio.

## Phase 10.1
Tám hoạt ảnh từng dùng BlockDisplay nay dùng ItemDisplay sao chép icon phần thưởng thực tế của rương, giữ metadata và tỷ lệ đồng nhất. Thêm tám hoạt ảnh: lốc báu vật, đồng hồ cát, cánh bướm, chòm sao, sóng vật phẩm, đoàn tàu báu vật, quỹ đạo nguyên tử, hội tụ ánh sáng. Tổng 31 chế độ (30 hoạt ảnh và tức thì). Thống kê bỏ lore gốc và ẩn thuộc tính vật phẩm trên bản sao GUI; giữ số lần trúng, tỷ lệ thực tế và cấu hình. Không đổi model thân rương, cơ chế cấp thưởng hoặc database. Cần kiểm thử hình ảnh trong game.
