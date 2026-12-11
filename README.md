# Plagiarism Checker

Website kiểm tra đạo văn kiểu Turnitin cho bài luận, tiểu luận tiếng Anh. Bản 0.1 là giai đoạn 1 của bản thiết kế: bắt **chép nguyên văn và chép sửa nhẹ** giữa bài nộp mới và kho bài đã có, chạy hoàn toàn trên máy của bạn, không cần GPU.

## Đã làm được

- Tải bài lên (PDF, DOCX, ODT, TXT qua Apache Tika) hoặc dán văn bản.
- Kiểm tra chạy nền: tách từ (Lucene) → chuẩn hóa, gỡ trò né (chữ Cyrillic giả Latin, ký tự không độ rộng, nháy cong) → shingle k = 5 từ → winnowing w = 4 → tra chỉ mục fingerprint trong PostgreSQL → căn đoạn "gieo hạt, nối, mở rộng" → lưu đoạn trùng.
- Báo cáo: % tương đồng, % theo từng nguồn (cộng lại đúng bằng % chung), đoạn trùng tô màu theo nguồn, so đoạn bài làm với đoạn nguồn cạnh nhau.
- Bộ lọc tính lại % ngay: bỏ phần trong ngoặc kép, bỏ danh mục tài liệu tham khảo, bỏ đoạn ngắn hơn N từ.
- Chọn cho từng bài: có kiểm tra không, có đưa vào kho để so cho các bài sau không. Xóa bài sẽ xóa luôn file và fingerprint.

Ví dụ trong bản thiết kế (câu về quang hợp, 22 từ) cho đúng 19/22 ≈ 86%, nhãn "sửa nhẹ"; đây là một test tự động.

## Cấu trúc

```
backend/            Spring Boot 3 (Java 21): API, pipeline, thuật toán
  core/             thuật toán thuần Java, không phụ thuộc Spring (dễ test, dễ chỉnh)
    text/           Tokenizer, ExclusionZones (ngoặc kép, References)
    fingerprint/    Winnower (shingling + winnowing)
    match/          CandidateSelector (bước 4), PassageAligner (bước 5)
    report/         SimilarityCalculator (cách tính %)
  service/          CheckService (pipeline), ReportService, TextExtractor, ...
frontend/           ReactJS (Vite): trang tải bài, danh sách, báo cáo tô màu
embedding-service/  Python FastAPI chạy mô hình embedding trên CPU (giai đoạn 2, chưa nối vào backend)
samples/            bài luận tiếng Anh mẫu: corpus/ để nạp kho, submissions/ để kiểm tra
scripts/demo.sh     nạp kho mẫu và kiểm tra hai bài mẫu qua API
docker-compose.yml
```

## Chạy trên máy (cách nhanh nhất)

Cần Docker (Docker Desktop hoặc Docker Engine + Compose). Máy 8 GB RAM là đủ cho giai đoạn 1.

```bash
cp .env.example .env          # sửa mật khẩu DB nếu muốn
docker compose up --build -d
```

- Giao diện: http://localhost:3000
- API: http://localhost:8080/api/documents

Nạp kho mẫu và kiểm tra thử:

```bash
scripts/demo.sh
```

Script in ra % của hai bài mẫu và link báo cáo. Bài `student-essay-copied.txt` chép một đoạn nguyên văn và sửa nhẹ vài đoạn từ hai bài trong kho; bài `student-essay-original.txt` tự viết nên ra 0%.

Dừng: `docker compose down` (thêm `-v` để xóa luôn dữ liệu).

## Chạy từng phần khi phát triển

```bash
# 1. Chỉ PostgreSQL trong Docker
docker compose up -d db

# 2. Backend (Java 21, Maven)
cd backend && mvn spring-boot:run

# 3. Frontend (Node 20+), proxy /api sang localhost:8080
cd frontend && npm install && npm run dev     # http://localhost:5173
```

## Test

```bash
cd backend && mvn test
```

- `core/*Test`: tokenizer, bảo đảm của winnowing (mọi đoạn trùng từ w + k − 1 = 8 từ đều có fingerprint chung, thử 500 lần ngẫu nhiên), mật độ fingerprint ≈ 2/(w+1), căn đoạn, cách tính %.
- `EndToEndTest`: chạy cả luồng tải lên → báo cáo với PostgreSQL thật (Testcontainers). Tự bỏ qua nếu máy không có Docker.

```bash
cd embedding-service && pip install -r requirements-dev.txt && pytest
```

## Tham số

Đặt trong `backend/src/main/resources/application.yml` (mục `app.detection`), có thể ghi đè bằng biến môi trường. Đây là giá trị khởi đầu theo thiết kế, cần chỉnh lại trên bộ PAN và bài thật.

| Tham số | Mặc định | Ý nghĩa |
|---|---|---|
| shingle-size (k) | 5 | số từ mỗi shingle |
| window-size (w) | 4 | đoạn trùng từ w + k − 1 = 8 từ chắc chắn bị bắt |
| max-gap | 10 | khoảng hở tối đa khi nối hai hạt giống |
| min-passage-words | 12 | đoạn ngắn hơn coi là trùng tình cờ |
| min-shared-fingerprints | 3 | số fingerprint chung tối thiểu để thành ứng viên |
| max-candidates | 50 | số tài liệu ứng viên tối đa |
| common-fingerprint-ratio | 0.01 | bỏ fingerprint có ở hơn 1% kho (khi kho từ 100 bài) |
| verbatim-threshold | 0.9 | tỉ lệ từ khớp từ 0,9 là "nguyên văn", thấp hơn là "sửa nhẹ" |
| stemming | false | bật Porter stemmer trước khi lấy fingerprint |

## Phần để sẵn cho các giai đoạn sau

- **Bắt diễn đạt lại (giai đoạn 2):** interface `ParaphraseDetector`, hiện là `NoOpParaphraseDetector`. `embedding-service/` đã có API `POST /embed` trả vector đã chuẩn hóa, mô hình mặc định `BAAI/bge-base-en-v1.5` chạy CPU; máy yếu đổi `EMBEDDING_MODEL=sentence-transformers/all-MiniLM-L6-v2`. Bật thử: `docker compose --profile paraphrase up --build` (lần đầu tải mô hình khoảng 0,5 GB). Việc còn lại: tách câu, lưu vector vào pgvector (HNSW), tìm 5 câu gần nhất, ngưỡng cosine 0,85.
- **Tìm nguồn trên mạng (giai đoạn 3):** interface `SourceSearch`, hiện là `NoOpSourceSearch`. Hai bản cài đặt dự kiến: Anthropic API với công cụ `web_search`, hoặc Brave Search API. API key đặt trong `.env`, không commit.
- **Hàng đợi:** giai đoạn 1 chạy job nền trong Spring Boot (`CheckJobQueue`); giai đoạn 2 thay bằng RabbitMQ.
- **File gốc:** đang lưu trong volume `uploads`; sau chuyển MinIO.
- Chưa có: tài khoản và phân quyền (quản trị, giáo viên, học sinh), lớp và bài tập, xuất PDF, OCR cho PDF scan (cần cài Tesseract gói `eng`), tiếng Việt.
