# Plagiarism Checker

Website kiểm tra đạo văn kiểu Turnitin cho bài luận, tiểu luận tiếng Anh. Bản 0.2 gồm giai đoạn 1 đến 3 của bản thiết kế: bắt **chép nguyên văn, chép sửa nhẹ và diễn đạt lại**, so với kho bài đã có, với Wikipedia và (nếu bật) với trang web tìm được. Chạy trên máy của bạn, không cần GPU.

## Đã làm được

- Tải bài lên (PDF, DOCX, ODT, TXT qua Apache Tika) hoặc dán văn bản.
- Kiểm tra chạy nền: tách từ (Lucene) → chuẩn hóa, gỡ trò né (chữ Cyrillic giả Latin, ký tự không độ rộng, nháy cong) → shingle k = 5 từ → winnowing w = 4 → tra chỉ mục fingerprint trong PostgreSQL → căn đoạn "gieo hạt, nối, mở rộng" → lưu đoạn trùng.
- Báo cáo: % tương đồng, % theo từng nguồn (cộng lại đúng bằng % chung), đoạn trùng tô màu theo nguồn, so đoạn bài làm với đoạn nguồn cạnh nhau.
- Bộ lọc tính lại % ngay: bỏ phần trong ngoặc kép, bỏ danh mục tài liệu tham khảo, bỏ đoạn ngắn hơn N từ.
- Chọn cho từng bài: có kiểm tra không, có đưa vào kho để so cho các bài sau không. Xóa bài sẽ xóa luôn file và fingerprint.

Giai đoạn 2:

- **Diễn đạt lại:** tách câu, gửi sang `embedding-service` (bge-base-en-v1.5, CPU), lưu vector vào pgvector có chỉ mục HNSW, tìm 5 câu gần nhất. Cosine từ 0,85 là diễn đạt lại; 0,75 đến 0,85 chỉ tính khi câu liền trước hoặc liền sau đã khớp mạnh với cùng nguồn. Câu đã bị bắt là chép thì không tính lại.
- **Ba nhãn có % riêng:** nguyên văn, sửa nhẹ, diễn đạt lại; ba số cộng lại đúng bằng % chung. Trên báo cáo: tô đậm là nguyên văn, gạch đứt là sửa nhẹ, gạch chấm và chữ nghiêng là diễn đạt lại.
- **Loại trừ đề bài:** dán đề bài khi nộp; đoạn chép lại đề không bị tính (bật tắt được trên báo cáo). Cùng với bỏ ngoặc kép và bỏ danh mục tham khảo.
- **Xuất PDF:** nút "Download PDF" trên báo cáo, `GET /api/documents/{id}/report.pdf` (theo đúng bộ lọc đang chọn).
- **RabbitMQ:** API (`APP_ROLE=api`) chỉ nhận bài và đẩy job vào hàng `check.jobs`; worker riêng (`APP_ROLE=worker`) chạy kiểm tra, thử lại 3 lần, lỗi hẳn thì vào `check.jobs.dlq`. Chạy một tiến trình không cần RabbitMQ: `APP_QUEUE_MODE=inline`.

Giai đoạn 3:

- **Tìm nguồn trên mạng** (bật cho từng bài bằng ô "Also search the web"): chọn 10 đến 20 câu hiếm nhất của bài (theo IDF trên kho), tìm bằng Claude web search (`anthropic`) hoặc Brave Search (`brave`), tải trang về (chặn địa chỉ nội bộ, giới hạn 5 MB), lưu thành nguồn loại WEB rồi chạy đúng các bước 2 đến 6 như mọi nguồn khác. Trang đã tải được dùng lại, không tải lần hai.
- **MinHash + LSH:** 128 hàm băm, 32 dải × 4 hàng, để tìm thêm ứng viên giống nhau tổng thể bên cạnh chỉ mục fingerprint.
- **OCR:** PDF scan và ảnh (PNG, JPG, TIFF) đọc bằng Tesseract (gói `eng`), đã cài sẵn trong image backend.
- **Nhập Wikipedia** vào kho từ file dump (xem mục bên dưới).

Ví dụ trong bản thiết kế (câu về quang hợp, 22 từ) cho đúng 19/22 ≈ 86%, nhãn "sửa nhẹ"; đây là một test tự động.

## Cấu trúc

```
backend/            Spring Boot 3 (Java 21): API, pipeline, thuật toán
  core/             thuật toán thuần Java, không phụ thuộc Spring (dễ test, dễ chỉnh)
    text/           Tokenizer, ExclusionZones (ngoặc kép, References)
    fingerprint/    Winnower (shingling + winnowing)
    match/          CandidateSelector (bước 4), PassageAligner (bước 5), PromptExclusion
    report/         SimilarityCalculator (cách tính %)
    paraphrase/     ParaphraseMatcher (luật ngưỡng 0,85 / 0,75)
    minhash/        MinHasher (128 hàm, 32 × 4)
    search/         RareSentenceSelector (chọn câu để tìm trên mạng)
    wiki/           đọc dump Wikipedia, gỡ mã wikitext
  service/          CheckService (pipeline), ReportService, ReportPdfWriter, TextExtractor (Tika + Tesseract)
    paraphrase/     EmbeddingParaphraseDetector, HttpEmbeddingClient
    search/         SourceSearch: AnthropicWebSearchSourceSearch, BraveSourceSearch; PageFetcher, WebSourceDiscovery
    queue/          hàng đợi inline hoặc RabbitMQ, CheckJobListener (worker)
    wiki/           WikipediaImportService, WikipediaImportRunner
frontend/           ReactJS (Vite): trang tải bài, danh sách, báo cáo tô màu
embedding-service/  Python FastAPI chạy mô hình embedding trên CPU
samples/            bài luận tiếng Anh mẫu: corpus/ để nạp kho, submissions/ để kiểm tra
scripts/demo.sh     nạp kho mẫu và kiểm tra hai bài mẫu qua API
docker-compose.yml
```

## Chạy trên máy (cách nhanh nhất)

Cần Docker (Docker Desktop hoặc Docker Engine + Compose). Nên có 8 GB RAM trở lên; bge-base dùng khoảng 1 GB khi chạy. Máy yếu đổi sang `EMBEDDING_MODEL=sentence-transformers/all-MiniLM-L6-v2` và `EMBEDDING_DIM=384` trước lần chạy đầu tiên.

```bash
cp .env.example .env          # sửa mật khẩu DB nếu muốn
docker compose up --build -d
```

- Giao diện: http://localhost:3000
- API: http://localhost:8080/api/documents
- RabbitMQ: http://localhost:15672 (tài khoản trong `.env`)

Lần kiểm tra đầu tiên có diễn đạt lại sẽ chậm vì `embedding-service` tải mô hình khoảng 0,5 GB.

### Bật tìm nguồn trên mạng

Trong `.env` chọn một trong hai:

```bash
# Claude web search (Anthropic API)
APP_WEB_SEARCH_PROVIDER=anthropic
ANTHROPIC_API_KEY=...        # khóa API từ console.anthropic.com (cần khi chạy bằng Docker)

# hoặc Brave Search API
APP_WEB_SEARCH_PROVIDER=brave
BRAVE_SEARCH_API_KEY=...     # tạo ở api-dashboard.search.brave.com
```

Rồi `docker compose up -d`.

Khi chạy backend trực tiếp trên máy (`mvn spring-boot:run`) với `anthropic`, cách nhanh nhất là đăng nhập một lần bằng trình duyệt: `ant auth login` (tài khoản Claude Console, không cần tạo khóa), rồi để trống `ANTHROPIC_API_KEY`. Cách thứ hai là đặt `ANTHROPIC_API_KEY`. Trong Docker, container không thấy phiên đăng nhập của `ant`, nên dùng khóa trong `.env`. Nếu bạn dùng Claude Code và nó báo phiên `/login` của nó sắp hết hạn, hãy chạy `/login` trước, nếu không Claude Code có thể tự chuyển sang phiên `ant auth login` này và tính phí vào tổ chức Console.

Mỗi bài có tick "Also search the web" sẽ gửi 10 đến 20 câu của bài sang nhà cung cấp tìm kiếm đã chọn. Với `anthropic`, yêu cầu dùng mô hình `claude-opus-5-5`, mức effort thấp, và bật dự phòng phía máy chủ (`fallbacks: "default"`): nếu yêu cầu bị từ chối, máy chủ tự thử lại bằng mô hình khác. Không có khóa hoặc tìm kiếm lỗi thì bài vẫn được kiểm tra với kho, và báo cáo ghi rõ là chưa tìm trên mạng.

### Nhập Wikipedia vào kho

Tải `enwiki-latest-pages-articles.xml.bz2` (khoảng 22 GB) từ dumps.wikimedia.org, rồi:

```bash
java -jar backend/target/plagiarism-checker-backend-*.jar \
  --import-wikipedia=/duong/dan/enwiki-latest-pages-articles.xml.bz2 --import-limit=10000
```

`--import-limit` giới hạn số bài (bỏ đi để nhập hết, mất nhiều giờ và nhiều chục GB trong PostgreSQL). Thêm `--import-embeddings=true` nếu muốn bắt cả diễn đạt lại từ Wikipedia (chậm hơn nhiều trên CPU). Bài đã nhập được bỏ qua, nên có thể dừng rồi chạy tiếp.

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

- `core/*Test`: tokenizer, bảo đảm của winnowing (mọi đoạn trùng từ w + k − 1 = 8 từ đều có fingerprint chung, thử 500 lần ngẫu nhiên), mật độ fingerprint ≈ 2/(w+1), căn đoạn, cách tính %, tách câu, luật diễn đạt lại, MinHash (ước lượng Jaccard và đường cong S của LSH), chọn câu hiếm, loại trừ đề bài, đọc dump Wikipedia mẫu tự viết (có cả .bz2).
- `service/*Test`: PDF báo cáo (đọc lại bằng PDFBox), OCR (vẽ chữ vào ảnh rồi đọc lại; tự bỏ qua nếu không có Tesseract), chặn địa chỉ nội bộ khi tải trang, Brave và Claude web search chạy với **máy chủ giả trả dữ liệu mẫu tự viết**, không gọi dịch vụ thật.
- `EndToEndTest`, `ParaphraseEndToEndTest`, `RabbitQueueEndToEndTest`, `WebSourceEndToEndTest`: chạy cả luồng với PostgreSQL + pgvector và RabbitMQ thật (Testcontainers). Lớp diễn đạt lại dùng một bộ "embedding" băm từ thay cho bge-base, nên test này kiểm tra đường đi dữ liệu và luật ngưỡng, không kiểm tra chất lượng mô hình. Tự bỏ qua nếu máy không có Docker.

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
| paraphrase.high-threshold | 0.85 | cosine từ mức này là diễn đạt lại |
| paraphrase.low-threshold | 0.75 | 0,75 đến 0,85 chỉ tính khi câu bên cạnh khớp mạnh cùng nguồn |
| paraphrase.neighbors | 5 | số câu gần nhất lấy từ pgvector |
| minhash.max-candidates | 20 | số ứng viên thêm từ MinHash |
| web-search.max-pages | 10 | số trang web tối đa tải cho mỗi bài |

## Chưa làm

- Chưa chạy thử với mô hình bge-base thật và với API tìm kiếm thật trong môi trường phát triển; ngưỡng 0,85 / 0,75 cần chỉnh lại trên bộ PAN và bài thật.
- Tài khoản và phân quyền (quản trị, giáo viên, học sinh), lớp và bài tập.
- Lưu file gốc trên MinIO (đang dùng volume `uploads`).
- Tiếng Việt.
