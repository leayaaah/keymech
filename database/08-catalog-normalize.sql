-- 08-catalog-normalize.sql | Chuẩn hóa catalog cho Custom và chatbot
-- Chạy sau 07-custom-order-delivery.sql và sau seed 03 nếu bật demo.
-- Giữ ID hiện có. MariaDB tự cấp ID cho stabilizer mới.
-- Chạy lại được. Khóa specs đã chuẩn hóa lấy giá trị từ migration, các khóa bổ sung được giữ.
-- Chạy bằng mariadb --no-defaults trong một kết nối batch để rollback khi có lỗi.
-- Giá và tồn kho của stabilizer mới là dữ liệu mẫu.
-- ZIP cũ giữ nguyên ánh xạ ID của nó. Tra sản phẩm theo tên hoặc danh mục, tránh dùng ID seed cứng.

SET NAMES utf8mb4;

-- Toàn bộ migration nằm trong một transaction: gặp lỗi ở bất kỳ câu nào thì chưa có gì được lưu
-- (chạy bằng mysql/mariadb không có --force; đóng kết nối sau lỗi sẽ rollback).
START TRANSACTION;

-- 1. Dùng slug chuẩn khi đã có. Nếu chỉ có tên chuẩn, cập nhật slug trên đúng ID cũ.
INSERT INTO categories (name, slug, description, status)
SELECT s.name, s.slug, s.description, 'ACTIVE'
FROM (
  SELECT 'PCB' AS name, 'pcb' AS slug, 'Mạch PCB rời cho kit bàn phím, hot-swap hoặc hàn switch' AS description
  UNION ALL SELECT 'Stabilizer', 'stabilizer', 'Bộ stabilizer cho phím dài (Space, Shift, Enter, Backspace), gắn plate hoặc gắn vít'
  UNION ALL SELECT 'Lube', 'lube', 'Mỡ và dầu bôi trơn cho switch và stabilizer'
  UNION ALL SELECT 'Mod và tiêu âm', 'mod-tieu-am', 'Foam, film và vật liệu giảm tiếng vang, chỉnh âm thanh gõ'
  UNION ALL SELECT 'Cáp và kê tay', 'cap-ke-tay', 'Cáp kết nối và kê tay cho bàn phím'
) s
WHERE NOT EXISTS (SELECT 1 FROM categories c WHERE c.slug = s.slug)
ON DUPLICATE KEY UPDATE slug = VALUES(slug);

UPDATE categories SET description = 'Dụng cụ tháo lắp, cọ bôi lube và bảng thử switch'
WHERE slug = 'dung-cu-phu-kien';

-- 2. Bàn phím hoàn chỉnh (id 1-15): thêm componentType và tính năng đã nêu trong mô tả
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C và Bluetooth","wireless":true,"keys":84,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 1 AND brand = 'Keychron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C và Bluetooth","wireless":true,"keys":68,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 2 AND brand = 'Keychron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C và Bluetooth","wireless":true,"keys":87,"case":"Nhựa","hotSwap":true,"backlight":"Trắng"}') WHERE id = 3 AND brand = 'Keychron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C và Bluetooth","wireless":true,"keys":104,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 4 AND brand = 'Keychron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":84,"case":"Nhôm","hotSwap":true,"backlight":"RGB","softwareRemap":true}') WHERE id = 5 AND brand = 'Keychron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C, Bluetooth và 2.4GHz","wireless":true,"keys":68,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 6 AND brand = 'Akko';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":84,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 7 AND brand = 'Akko';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C, Bluetooth và 2.4GHz","wireless":true,"keys":84,"case":"Nhựa","hotSwap":true,"backlight":"RGB","knob":true}') WHERE id = 8 AND brand = 'Akko';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":104,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 9 AND brand = 'Akko';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":87,"case":"Nhựa","hotSwap":false,"backlight":"Không"}') WHERE id = 10 AND brand = 'Leopold';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":68,"case":"Nhựa","hotSwap":false,"backlight":"Không"}') WHERE id = 11 AND brand = 'Leopold';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":61,"case":"Nhựa","hotSwap":false,"backlight":"RGB"}') WHERE id = 12 AND brand = 'Ducky';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C và Bluetooth","wireless":true,"keys":61,"case":"Nhựa","hotSwap":true,"backlight":"RGB"}') WHERE id = 13 AND brand = 'Royal Kludge';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":87,"case":"Nhựa","hotSwap":false,"backlight":"Trắng","keycapMaterial":"PBT"}') WHERE id = 14 AND brand = 'Varmilo';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keyboard","connectivity":"USB-C có dây","wireless":false,"keys":104,"case":"Nhựa","hotSwap":false,"backlight":"Không"}') WHERE id = 15 AND brand = 'Leopold';

-- 3. Kit barebone (id 16-19): đủ chuẩn switch, chân, stem, ANSI/ISO, kích thước phím, ngàm stabilizer
UPDATE products SET name = 'KBDfans Tofu65 3.0 Barebone 65%', description = 'Kit barebone 65% KBDfans Tofu65 3.0, bố trí ANSI, hot-swap, dùng switch MX 3 hoặc 5 chân, Shift phải 1.75u. Kit gồm vỏ nhôm, plate, PCB và foam; chưa kèm stabilizer nên cần mua riêng bộ plate-mount. Phù hợp người chơi custom muốn tự chọn từng thành phần.', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"platform":"Tofu65 3.0","keys":68,"includes":"Case, Plate, PCB, Foam","case":"Nhôm","hotSwap":true,"switchFamily":"MX","supportedPins":[3,5],"stem":"MX","physicalLayout":"ANSI","spacebarWidth":"6.25u","rightShiftWidth":"1.75u","stabilizerMount":"plate-mount","stabilizerSizes":["6.25u","2u","2u","2u"]}') WHERE id = 16 AND brand = 'KBDfans';
UPDATE products SET name = 'Akko ACR Pro 68 Barebone 65%', description = 'Kit 65% Akko ACR Pro 68, cấu trúc gasket mount, vỏ acrylic kết hợp CNC, plate nhôm kèm plate polycarbonate dự phòng, hot-swap, 68 phím bố trí ANSI. Đã kèm stabilizer plate-mount bôi lube sẵn nên không cần mua thêm. Dễ làm quen với custom.', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"platform":"ACR Pro 68","keys":68,"includes":"Case, Plate, PCB, Foam, Stabilizer","case":"Acrylic","hotSwap":true,"switchFamily":"MX","supportedPins":[3,5],"stem":"MX","physicalLayout":"ANSI","spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}') WHERE id = 17 AND brand = 'Akko';
UPDATE products SET description = 'Kit TKL vỏ nhôm, bố trí ANSI 87 phím, hot-swap, dùng switch MX 3 hoặc 5 chân, hỗ trợ tùy biến phím bằng phần mềm. Kit gồm vỏ, plate, PCB, foam và stabilizer đã kèm sẵn. Thích hợp người cần cụm điều hướng đầy đủ.', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"platform":"Q3","keys":87,"includes":"Case, Plate, PCB, Foam, Stabilizer","case":"Nhôm","hotSwap":true,"switchFamily":"MX","supportedPins":[3,5],"stem":"MX","physicalLayout":"ANSI","spacebarWidth":"6.25u","rightShiftWidth":"2.75u"}') WHERE id = 18 AND brand = 'Keychron';
UPDATE products SET description = 'Kit 75% vỏ nhôm, bố trí ANSI 84 phím, hot-swap, dùng switch MX 3 hoặc 5 chân, đủ phím mũi tên và hàng chức năng. Kit gồm vỏ, plate, PCB và foam; chưa kèm stabilizer nên cần mua riêng bộ plate-mount. Dành cho người đã quen lắp bàn phím.', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"platform":"Tofu84","keys":84,"includes":"Case, Plate, PCB, Foam","case":"Nhôm","hotSwap":true,"switchFamily":"MX","supportedPins":[3,5],"stem":"MX","physicalLayout":"ANSI","spacebarWidth":"6.25u","rightShiftWidth":"1.75u","stabilizerMount":"plate-mount","stabilizerSizes":["6.25u","2u","2u","2u"]}') WHERE id = 19 AND brand = 'KBDfans';

-- 4. Switch (id 20-29): pinCount dạng số, switchFamily, stem, silent
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 20 AND brand = 'Gateron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX","factoryLubed":true}') WHERE id = 21 AND brand = 'Gateron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 22 AND brand = 'Gateron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 23 AND brand = 'Gateron';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 24 AND brand = 'Cherry';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 25 AND brand = 'Cherry';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 26 AND brand = 'Cherry';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX","dustproof":true}') WHERE id = 27 AND brand = 'Kailh';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX","shortTravel":true}') WHERE id = 28 AND brand = 'Kailh';
UPDATE products SET specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"silent":false,"switchFamily":"MX","pinCount":5,"pack":35,"stem":"MX"}') WHERE id = 29 AND brand = 'Durock';

-- 5. Keycap (id 30-38): tên mới, loại keycap-set, layout hỗ trợ, stem, kích thước phím
UPDATE products SET name = 'Bộ keycap Akko World Tour Tokyo PBT Cherry', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"Cherry","printing":"Dye-sub","stem":"MX","physicalLayout":"ANSI","supportedLayouts":["65%","75%"],"spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}') WHERE id = 30 AND brand = 'Akko';
UPDATE products SET name = 'Bộ keycap Keychron PBT Dye-sub OEM', description = 'Bộ keycap PBT dye-sub, bề mặt nhám dễ chịu, bố trí ANSI dùng cho bàn phím 60%, TKL và fullsize.', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"OEM","printing":"Dye-sub","stem":"MX","physicalLayout":"ANSI","supportedLayouts":["60%","TKL","Fullsize"],"spacebarWidth":"6.25u","rightShiftWidth":"2.75u"}') WHERE id = 31 AND brand = 'Keychron';
UPDATE products SET name = 'Bộ keycap Ducky PBT Double-shot OEM', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"OEM","printing":"Double-shot","stem":"MX","physicalLayout":"ANSI","supportedLayouts":["60%","TKL","Fullsize"],"spacebarWidth":"6.25u","rightShiftWidth":"2.75u"}') WHERE id = 32 AND brand = 'Ducky';
UPDATE products SET name = 'Bộ keycap ABS Double-shot XDA 129 phím', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"ABS","profile":"XDA","printing":"Double-shot","keyCount":129,"stem":"MX","physicalLayout":"ANSI","supportedLayouts":["65%","75%"],"spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}') WHERE id = 33 AND brand = 'Generic';
UPDATE products SET name = 'Bộ keycap Akko PBT Cherry Shine-through', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"Cherry","printing":"Shine-through","stem":"MX","physicalLayout":"ANSI","supportedLayouts":["65%","75%"],"spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}') WHERE id = 34 AND brand = 'Akko';
UPDATE products SET name = 'Bộ keycap Akko PBT Cherry 126 phím Retro Beige', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"Cherry","keyCount":126,"stem":"MX","physicalLayout":"ANSI","supportedLayouts":["60%","TKL","Fullsize"],"spacebarWidth":"6.25u","rightShiftWidth":"2.75u"}') WHERE id = 36 AND brand = 'Akko';
UPDATE products SET name = 'Bộ keycap Epomaker PBT MDA Pastel', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"MDA","stem":"MX","physicalLayout":"ANSI","supportedLayouts":["65%","75%"],"spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}') WHERE id = 37 AND brand = 'Epomaker';
UPDATE products SET name = 'Bộ keycap Akko Limited Edition PBT Cherry', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"keycap-set","material":"PBT","profile":"Cherry","stem":"MX","physicalLayout":"ANSI","supportedLayouts":["65%","75%"],"spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}') WHERE id = 38 AND brand = 'Akko';
UPDATE products SET name = 'Keycap Artisan Resin phím ESC', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"artisan-keycap","material":"Resin","profile":"Cherry","stem":"MX","slot":"ESC","handmade":true}') WHERE id = 35 AND brand = 'Handmade';

-- 6. Dụng cụ và phụ kiện (id 39-47): tên chuẩn và thông số có cấu trúc
UPDATE products SET name = 'Dụng cụ tháo switch (Switch Puller)', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"tool","toolType":"switch-puller","compatibleWith":"Bàn phím hot-swap"}') WHERE id = 39 AND brand = 'Generic';
UPDATE products SET name = 'Dụng cụ tháo keycap (Keycap Puller) vòng thép', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"tool","toolType":"keycap-puller","material":"Thép"}') WHERE id = 40 AND brand = 'Generic';
UPDATE products SET name = 'Lube Krytox 205g0 (hũ 3g)', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"lube","lubeType":"Krytox 205g0","volumeG":3,"usedFor":["switch","stabilizer"]}') WHERE id = 41 AND brand = 'Krytox';
UPDATE products SET name = 'Bộ cọ bôi lube (3 cây)', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"tool","toolType":"lube-brush","quantity":3}') WHERE id = 42 AND brand = 'Generic';
UPDATE products SET name = 'Switch Tester 9 loại', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"switch-tester","switchCount":9,"switchTypes":["Linear","Tactile","Clicky"]}') WHERE id = 43 AND brand = 'Generic';
UPDATE products SET name = 'Kê tay gỗ TKL', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"wrist-rest","material":"Gỗ","finish":"Phủ dầu","fitsLayout":"TKL"}') WHERE id = 44 AND brand = 'Generic';
UPDATE products SET name = 'Cáp USB-C xoắn lò xo 1m', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"cable","connector":"USB-C","style":"Xoắn lò xo","lengthM":1,"aviatorConnector":true}') WHERE id = 45 AND brand = 'Generic';
UPDATE products SET name = 'Foam tiêu âm case 65%', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"case-foam","fitsLayout":"65%"}') WHERE id = 46 AND brand = 'Generic';
UPDATE products SET name = 'Switch Film (gói 100 miếng)', specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(specs) AND LEFT(LTRIM(specs), 1) = '{' THEN specs ELSE '{}' END, '{"componentType":"switch-film","quantity":100}') WHERE id = 47 AND brand = 'Generic';

-- 7. Chuyển sản phẩm sang danh mục mới (Dụng cụ và phụ kiện giữ id 39, 40, 42, 43)
UPDATE products SET category_id = (SELECT id FROM categories WHERE slug = 'lube')
WHERE id = 41 AND brand = 'Krytox';
UPDATE products SET category_id = (SELECT id FROM categories WHERE slug = 'cap-ke-tay')
WHERE id IN (44, 45) AND brand = 'Generic';
UPDATE products SET category_id = (SELECT id FROM categories WHERE slug = 'mod-tieu-am')
WHERE id IN (46, 47) AND brand = 'Generic';
UPDATE products SET category_id = (SELECT id FROM categories WHERE slug = 'pcb')
WHERE brand = 'KeyMech Demo' AND name = 'KeyMech Demo PCB KM75 Hot-swap 75%';
UPDATE products SET category_id = (SELECT id FROM categories WHERE slug = 'stabilizer')
WHERE brand = 'KeyMech Demo' AND name IN ('KeyMech Demo Stabilizer KM75', 'KeyMech Demo Stabilizer KMTKL gắn vít');

-- 8a. Stabilizer Tofu65 và ACR68 đã nạp từ bản trước (nếu có): đổi sang tên mới, không tạo bản trùng
UPDATE products legacy LEFT JOIN products normalized ON normalized.name = 'Stabilizer plate-mount cho KBDfans Tofu65 3.0'
SET legacy.name = 'Stabilizer plate-mount cho KBDfans Tofu65 3.0', legacy.description = 'Bộ stabilizer gắn plate gồm một thanh 6.25u và ba thanh 2u, dùng cho kit KBDfans Tofu65 3.0.', legacy.specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(legacy.specs) AND LEFT(LTRIM(legacy.specs), 1) = '{' THEN legacy.specs ELSE '{}' END, '{"componentType":"stabilizer","platform":"Tofu65 3.0","mount":"plate-mount","sizes":["6.25u","2u","2u","2u"]}')
WHERE legacy.name = 'Stabilizer plate-mount cho KBDfans Tofu65' AND legacy.brand = 'Generic' AND normalized.id IS NULL;
UPDATE products legacy LEFT JOIN products normalized ON normalized.name = 'Stabilizer plate-mount cho Akko ACR Pro 68'
SET legacy.name = 'Stabilizer plate-mount cho Akko ACR Pro 68', legacy.description = 'Bộ stabilizer gắn plate gồm một thanh 6.25u và ba thanh 2u, bán làm linh kiện thay thế cho kit Akko ACR Pro 68 (kit đã kèm stabilizer).', legacy.specs = JSON_MERGE_PATCH(CASE WHEN JSON_VALID(legacy.specs) AND LEFT(LTRIM(legacy.specs), 1) = '{' THEN legacy.specs ELSE '{}' END, '{"componentType":"stabilizer","platform":"ACR Pro 68","mount":"plate-mount","sizes":["6.25u","2u","2u","2u"]}')
WHERE legacy.name = 'Stabilizer plate-mount cho Akko ACR68' AND legacy.brand = 'Generic' AND normalized.id IS NULL;

-- 8. Stabilizer bán rời cho 4 kit ngoài demo (giá và tồn kho mẫu, image_url để NULL cho tới khi có ảnh)
INSERT INTO products (category_id, name, brand, price, stock_quantity, layout, switch_type, status, description, specs, image_url, created_at)
SELECT c.id, s.name, 'Generic', s.price, s.stock_quantity, s.layout, NULL, 'ACTIVE', s.description, s.specs, NULL, '2026-12-01 00:00:00'
FROM (
  SELECT 'Stabilizer plate-mount cho KBDfans Tofu65 3.0' AS name, 150000 AS price, 15 AS stock_quantity, '65%' AS layout, 'Bộ stabilizer gắn plate gồm một thanh 6.25u và ba thanh 2u, dùng cho kit KBDfans Tofu65 3.0.' AS description, '{"componentType":"stabilizer","platform":"Tofu65 3.0","mount":"plate-mount","sizes":["6.25u","2u","2u","2u"]}' AS specs
  UNION ALL SELECT 'Stabilizer plate-mount cho Akko ACR Pro 68', 150000, 15, '65%', 'Bộ stabilizer gắn plate gồm một thanh 6.25u và ba thanh 2u, bán làm linh kiện thay thế cho kit Akko ACR Pro 68 (kit đã kèm stabilizer).', '{"componentType":"stabilizer","platform":"ACR Pro 68","mount":"plate-mount","sizes":["6.25u","2u","2u","2u"]}'
  UNION ALL SELECT 'Stabilizer gắn vít cho Keychron Q3', 165000, 12, 'TKL', 'Bộ stabilizer gắn vít vào PCB gồm một thanh 6.25u và ba thanh 2u, bán làm linh kiện thay thế cho kit Keychron Q3 (kit đã kèm stabilizer).', '{"componentType":"stabilizer","platform":"Q3","mount":"pcb-screw-in","sizes":["6.25u","2u","2u","2u"]}'
  UNION ALL SELECT 'Stabilizer plate-mount cho KBDfans Tofu84', 150000, 15, '75%', 'Bộ stabilizer gắn plate gồm một thanh 6.25u và ba thanh 2u, dùng cho kit KBDfans Tofu84.', '{"componentType":"stabilizer","platform":"Tofu84","mount":"plate-mount","sizes":["6.25u","2u","2u","2u"]}'
) s
JOIN categories c ON c.slug = 'stabilizer'
WHERE NOT EXISTS (SELECT 1 FROM products p WHERE p.name = s.name);

COMMIT;

-- 9. Kiểm tra nhanh (bỏ comment để chạy)
-- SELECT id, name FROM products WHERE specs IS NULL OR specs = '' OR NOT JSON_VALID(specs);
-- SELECT c.slug, COUNT(*) FROM products p JOIN categories c ON c.id = p.category_id GROUP BY c.slug;
