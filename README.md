# Good Meet Backend

Backend cho ứng dụng họp trực tuyến. Spring Boot 3.5, Java 21, PostgreSQL, LiveKit.

## Chạy

```bash
docker compose up -d
mvn spring-boot:run
```

Flyway tự chạy các file trong `src/main/resources/db/migration` khi ứng dụng khởi động.
Biến môi trường tùy chọn: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`, `GEMINI_API_KEY`, `GEMINI_MODEL` (mặc định `gemini-3.5-flash-lite`), `MAIL_USERNAME`, `MAIL_PASSWORD`, `MEETING_BASE_URL`, `MAIL_TIME_ZONE`.

## Xác định người gọi

Không dùng JWT.

- Đăng nhập trả về `userId`. Khi tạo hoặc vào phòng, client gửi `userId` (khách ẩn danh thì bỏ trống) và `displayName` trong body.
- Sau khi vào phòng, client giữ `meetingId`, `publicCode`, `participantId` và gửi `participantId` ở header `X-Participant-Id` cho mọi thao tác trong phòng.
- Token duy nhất là token LiveKit để kết nối phòng media.

## API

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/auth/register` | Đăng ký, body: `email`, `password`, `displayName`. Trả 201, không có body |
| POST | `/auth/login` | Body: `email`, `password`. Trả `{ userId }` |
| POST | `/meetings` | Tạo meeting ngay, body: `userId`, `displayName`, `title` |
| POST | `/meetings/scheduled` | Đặt lịch, thêm `scheduledStartAt`, `scheduledEndAt` |
| PUT | `/meetings/{code}/schedule` | Sửa lịch (host) |
| POST | `/meetings/{code}/cancel` | Hủy lịch (host) |
| POST | `/meetings/{code}/end-session` | Kết thúc session, đuổi mọi người khỏi phòng (host) |
| POST | `/meetings/{code}/end` | Kết thúc meeting (host) |
| GET | `/meetings/{code}` | Xem thông tin một meeting (tiêu đề, trạng thái, giờ họp, cờ ghi chú và trợ lý), không cần header |
| GET | `/meetings` | Danh sách meeting của tôi, gồm meeting tôi là host và meeting tôi được mời qua email. Header `X-User-Id`, lọc theo trạng thái bằng `?status=SCHEDULED`, `ACTIVE`, `ENDED` hoặc `CANCELLED` |
| POST, GET | `/meetings/{code}/invitations` | Thêm người được mời và gửi email mời, xem danh sách người được mời (host) |
| DELETE | `/meetings/{code}/invitations/{id}` | Xóa lời mời (host) |
| GET | `/meetings/{code}/room-participants` | Người đang trong phòng LiveKit (host) |
| POST | `/meetings/{code}/room-participants/{identity}/kick` | Kick (host) |
| POST | `/meetings/{code}/room-participants/{identity}/mute` | Mute một track, body: `trackSid` (host) |
| POST | `/meetings/{code}/join` | Vào phòng, body: `userId?`, `displayName` |
| POST | `/join-requests/{requestId}/decision` | Duyệt hoặc từ chối, body: `approved` (host) |
| GET | `/meetings/{code}/chat/messages` | Lịch sử chat của meeting (thành viên) |
| PUT | `/meetings/{code}/hand` | Giơ hoặc hạ tay của chính mình, body: `raised` |
| POST | `/meetings/{code}/hands/{participantId}/lower` | Host hạ tay của participant |
| POST | `/meetings/{code}/reactions` | Gửi reaction, body: `emoji` |
| POST | `/meetings/{code}/breakout-rooms` | Tạo phòng nhỏ, body: `name` (host) |
| PUT | `/meetings/{code}/breakout-rooms/{roomId}/participants/{participantId}` | Chuyển participant sang phòng nhỏ (host) |
| DELETE | `/meetings/{code}/breakout-rooms/{roomId}/participants/{participantId}` | Đưa participant về phòng chính (host hoặc chính participant đó) |
| POST | `/meetings/{code}/breakout-rooms/{roomId}/close` | Đóng phòng nhỏ (host) |
| PUT | `/meetings/{code}/notes` | Bật tắt ghi chú transcript, body: `enabled` (host) |
| GET | `/meetings/{code}/transcripts` | Lịch sử transcript của meeting (thành viên) |
| POST | `/internal/meetings/{code}/transcript-segments` | Agent gửi kết quả chốt, body: `participantIdentity`, `content`, `language?` |
| POST | `/meetings/{code}/minutes` | Tạo biên bản bằng Gemini từ transcript của session gần nhất, mỗi session chỉ có một biên bản (host, header `X-User-Id`) |
| GET | `/meetings/{code}/minutes/latest` | Biên bản đã tạo xong mới nhất (host, header `X-User-Id`) |
| GET | `/meetings/{code}/minutes` | Danh sách biên bản của meeting, mỗi session một biên bản, mới nhất trước (host, header `X-User-Id`) |
| PUT | `/meetings/{code}/assistant` | Bật tắt trợ lý AI, body: `enabled` (host) |
| GET | `/internal/media-rooms/{roomId}/agent-flags` | Agent lấy `publicCode` và các cờ cấu hình của meeting theo tên phòng LiveKit |
| POST | `/meetings/{code}/recordings` | Bắt đầu ghi hình cả phòng thành một file MP4 (host) |
| POST | `/meetings/{code}/recordings/stop` | Dừng bản ghi đang chạy (host) |
| GET | `/meetings/{code}/recordings` | Danh sách bản ghi của meeting, mới nhất trước (thành viên) |
| POST | `/livekit/webhooks` | LiveKit gọi vào |
| POST | `/livekit/egress-webhooks` | LiveKit báo egress kết thúc, dùng để cập nhật trạng thái bản ghi |

`join` trả 200 kèm thông tin vào phòng nếu là host. Người khác nhận 202 kèm `{ requestId }`.

## Phòng chờ qua WebSocket

Kết nối STOMP tại `/ws`.

- Host subscribe `/topic/meetings/{meetingId}/waiting-room` để nhận `REQUESTED` và `RESOLVED`.
- Người xin vào subscribe `/topic/join-requests/{requestId}` để nhận `{ approved, result }`. `result` chứa `meetingId`, `publicCode`, `participantId`, `displayName`, `role`, `mediaUrl`, `mediaToken`, `mediaTokenExpiresAt`.

## Chat qua WebSocket

- Gửi tin: STOMP SEND tới `/app/meetings/{code}/chat`, body `{ "participantId": "...", "content": "..." }`. Chỉ gửi được khi meeting có session đang hoạt động.
- Nhận tin: subscribe `/topic/meetings/{meetingId}/chat`, mỗi tin gồm `id`, `meetingId`, `senderParticipantId`, `senderName`, `content`, `sentAt`.

## Giơ tay và reaction qua WebSocket

- Subscribe `/topic/meetings/{meetingId}/hands` để nhận mỗi lần có người giơ hoặc hạ tay: `{ meetingId, participantId, raised, raisedParticipantIds }`. `raisedParticipantIds` là toàn bộ người đang giơ tay, theo thứ tự giơ.
- Subscribe `/topic/meetings/{meetingId}/reactions` để nhận reaction: `{ meetingId, participantId, displayName, emoji }`.
- Trạng thái giơ tay lưu trong bộ nhớ và bị xóa khi session kết thúc.

## Phòng nhỏ qua WebSocket

Mỗi participant subscribe `/topic/participants/{participantId}/room` để biết khi nào phải đổi phòng. Tin nhận được có dạng `{ type, breakoutRoomId, roomName, mediaUrl, mediaToken, mediaTokenExpiresAt }`.

- `type = BREAKOUT`: client ngắt phòng chính và kết nối phòng nhỏ bằng token nhận được.
- `type = MAIN`: client ngắt phòng nhỏ và kết nối lại phòng chính bằng token nhận được. Gửi khi bị đưa về hoặc khi phòng nhỏ đóng.
- Khi session kết thúc, các phòng nhỏ tự đóng và mọi người bị ngắt kết nối.
- Việc ai đang ở phòng nhỏ nào được giữ trong bộ nhớ, mất khi khởi động lại server.

## Cấu trúc

Các module nghiệp vụ nằm trong `modules`, cùng cấp với `shared`. Mỗi module chia `api / application / domain / infrastructure`, và `contract` là phần duy nhất module khác được gọi vào.

| Module | Vai trò |
|---|---|
| `shared` | CORS, STOMP WebSocket, `Clock`, tên header |
| `modules/identity` | Đăng ký, đăng nhập |
| `modules/participant` | Participant và vai trò. Cổng: `ParticipantDirectory` |
| `modules/meeting` | Meeting, phòng chờ, LiveKit. Cổng: `MeetingLookup`, `MeetingSettings`, `MediaRoomAccess`, `MeetingSessionEndedEvent` |
| `modules/chat` | Gửi tin nhắn qua WebSocket, xem lịch sử chat |
| `modules/presence` | Giơ tay, hạ tay, reaction (trong bộ nhớ, không có bảng) |
| `modules/breakout` | Phòng nhỏ: tạo, chuyển người vào và ra, đóng |
| `modules/transcript` | Ghi chú transcript: nhận kết quả chốt từ agent, debounce, lưu `transcripts`. Cổng: `TranscriptReader` |
| `modules/assistant` | Bật tắt trợ lý AI, cung cấp cờ cấu hình cho agent. Không có bảng |
| `modules/recording` | Ghi hình bằng LiveKit egress (Room Composite) ra file MP4, lưu `recordings` |
| `modules/summary` | Biên bản cuộc họp do Gemini tạo từ transcript, lưu `meeting_minutes` |

## Biên bản cuộc họp

Module `summary` chỉ đọc transcript qua `TranscriptReader`, không ghi vào bảng `transcripts`. Cấu hình Gemini nằm ở `application.gemini` (`api-key`, `model`, `base-url`, `timeout`).

- Mỗi session có tối đa một biên bản: bảng `meeting_minutes` có ràng buộc duy nhất `session_id`. Không có tạo lại và không có phiên bản.
- Tự động tạo: khi session kết thúc, server tự tạo biên bản ở luồng nền sau khi transcript còn trong bộ nhớ đã được ghi xuống. Session không có dòng transcript nào hoặc đã có biên bản thì bỏ qua.
- Tạo thủ công: host gọi `POST /meetings/{code}/minutes`. Server lấy các câu đã chốt của session gần nhất có transcript, gửi cho Gemini và trả về biên bản. Chưa có transcript thì trả 409. Session đó đã có biên bản (kể cả biên bản `FAILED`) thì trả 409.
- Gemini lỗi thì biên bản của session đó có `status = FAILED` kèm `errorMessage` và không thể thử lại.
- Kết thúc session chỉ phát `MeetingSessionEndedEvent` một lần: `closeSession` khóa dòng session đang hoạt động (`SELECT ... FOR UPDATE`), nên khi host kết thúc session và webhook `room_finished` của LiveKit đến gần như cùng lúc thì chỉ một bên đóng session và phát sự kiện. Nếu hai lần tạo vẫn chạy đồng thời thì ràng buộc duy nhất `session_id` chỉ cho một bên thành công.
- Cả ba endpoint biên bản xác định host bằng `userId` qua header `X-User-Id` (`requireHostByUser`), không dùng `X-Participant-Id`.
- Xem: `latest` trả biên bản `COMPLETED` mới nhất, trả 404 nếu chưa có. Danh sách trả mọi biên bản của meeting kể cả `FAILED`, mới nhất trước.

Biên bản trả về gồm `id`, `meetingId`, `sessionId`, `status` (`GENERATING`, `COMPLETED`, `FAILED`), `summaryText`, `discussionPoints`, `decisions`, `actionItems` (`assignee`, `task`, `deadline`), `errorMessage`, `createdAt`.

## Danh sách meeting

`GET /meetings` trả các meeting liên quan tới user trong header `X-User-Id`:

- Meeting user là host (có dòng participant vai trò `HOST`).
- Meeting user được mời, tức email tài khoản có trong `meeting_invitations`. Email được so sánh sau khi chuẩn hóa chữ thường.

Mỗi phần tử gồm `publicCode`, `title`, `status`, `scheduledStartAt`, `scheduledEndAt`, `createdAt` và `relation` (`HOST` hoặc `INVITED`). Meeting vừa là host vừa được mời chỉ xuất hiện một lần với `relation = HOST`. Danh sách sắp xếp mới nhất trước theo giờ bắt đầu dự kiến, meeting họp ngay (không có giờ dự kiến) dùng thời điểm tạo. Meeting chỉ vào bằng link mà không được mời thì không có trong danh sách.

`GET /meetings/{code}` dùng cho trang trước khi vào phòng, không cần đăng nhập, không trả mã phòng media hay mã nội bộ.

## Email lời mời

Khi host thêm một email vào danh sách người được mời (`POST /meetings/{code}/invitations`), backend gửi một email chứa tên cuộc họp, giờ bắt đầu và kết thúc (nếu là cuộc họp đặt lịch), mã cuộc họp và liên kết tham gia. Email được gửi ở luồng nền nên không làm chậm request, gửi lỗi chỉ ghi một dòng cảnh báo vào log. Thêm lại một email đã có trong danh sách thì không gửi lại, muốn gửi lại thì xóa email đó rồi thêm lại. Đổi lịch và hủy lịch chưa gửi email.

Cấu hình dùng Gmail qua SMTP (`smtp.gmail.com`, cổng 587):

1. Bật xác minh 2 bước cho tài khoản Gmail dùng để gửi.
2. Tạo mật khẩu ứng dụng tại trang Mật khẩu ứng dụng của tài khoản Google (16 ký tự).
3. Đặt biến môi trường trước khi chạy backend: `MAIL_USERNAME` là địa chỉ Gmail, `MAIL_PASSWORD` là mật khẩu ứng dụng (viết liền, không dấu cách).
4. Đặt `MEETING_BASE_URL` là địa chỉ trang tham gia phòng của frontend, mặc định `http://localhost:5173/meetings/`. Liên kết trong email là địa chỉ này nối với mã cuộc họp.
5. `MAIL_TIME_ZONE` là múi giờ dùng để hiển thị giờ họp trong email, mặc định `Asia/Ho_Chi_Minh`.

Chưa đặt `MAIL_USERNAME` thì backend bỏ qua việc gửi và chỉ ghi log. Gmail giới hạn khoảng 500 email mỗi ngày cho tài khoản thường.

## Ghi hình

Module `recording` dùng LiveKit egress kiểu Room Composite: egress chạy Chrome, dựng giao diện phòng theo layout rồi ghi cả phòng thành một file MP4 duy nhất, gồm mọi người và video, người vào sau cũng được ghi.

- Bắt đầu: host gọi `POST /meetings/{code}/recordings` khi meeting đang có session. Mỗi meeting chỉ có một bản ghi đang chạy, gọi lại khi đang ghi trả 409.
- Dừng: host gọi `POST /meetings/{code}/recordings/stop`. Mọi người rời phòng hoặc session kết thúc thì egress tự dừng, LiveKit gọi `/livekit/egress-webhooks` để cập nhật `status` thành `COMPLETED` hoặc `FAILED`.
- Xem: `GET /meetings/{code}/recordings` trả các bản ghi mới nhất trước, gồm `status` (`RECORDING`, `COMPLETED`, `FAILED`), `fileLocation` và `filePath`.
- Layout chọn bằng biến `RECORDING_LAYOUT`: `grid` (mặc định), `speaker`, `single-speaker`. Thêm hậu tố `-light` để đổi nền sang trắng, ví dụ `grid-light`.

Nơi lưu file: egress ghi vào `/out` trong container, được mount từ thư mục máy thật `RECORDINGS_DIR` (mặc định `D:/good-meet-recordings`). File nằm ở `<RECORDINGS_DIR>/<publicCode>/<recordingId>.mp4`. API trả `fileLocation` (đường dẫn tương đối) và `filePath` (đường dẫn đầy đủ trên máy). Đặt `RECORDINGS_DIR` trong môi trường trước khi chạy `docker compose up` nếu muốn thư mục khác, backend cũng đọc biến này.

Hạ tầng: `compose.yaml` có thêm `redis` và `egress` (cùng `network_mode: host` như `livekit`). `docker/livekit/livekit.yaml` khai báo Redis và thêm URL webhook thứ hai. `docker/egress/egress.yaml` là cấu hình của egress, trong đó `room_composite_cpu_cost` hạ xuống 2.0 để máy cá nhân ít nhân CPU vẫn nhận được yêu cầu ghi.

Lưu ý: Room Composite chạy Chrome nên nặng, mỗi instance egress chỉ ghi được một phòng tại một thời điểm. Template giao diện mặc định do chính egress phục vụ ở cổng 7980 (`template_base` là `http://localhost:7980/`), không cần Internet. Mức log của egress chỉnh ở khóa `logging.level` trong `docker/egress/egress.yaml` (đang để `debug` để chẩn đoán, đổi về `info` khi chạy bình thường). Dừng egress không đúng cách (kill container) có thể để lại file MP4 hỏng, nên dừng bằng endpoint `stop` hoặc `docker compose stop`.

## LiveKit Agent

Mã agent nằm trong thư mục `agent`, viết bằng TypeScript với `@livekit/agents` (agents-js), dùng Deepgram cho STT, Gemini cho LLM và TTS của trợ lý. Agent là tiến trình riêng, dùng chung cho ghi lời thoại và trợ lý, STT chạy một lần cho mỗi người nói. Backend không đẩy gì xuống agent, agent tự gọi backend.

Chạy:

```bash
cd agent
cp .env.example .env.local
npm install
npm run dev
```

Cần Node.js 20 trở lên. `npm run dev` build rồi chạy `node dist/main.js dev`, `npm run start` chạy chế độ production. Agent không đặt `agentName` nên LiveKit tự điều phối agent vào mọi phòng mới (dispatch tự động).

Biến môi trường (xem `.env.example`): `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`, `BACKEND_URL`, `FLAGS_INTERVAL_MS`, `DEEPGRAM_API_KEY`, `DEEPGRAM_STT_MODEL`, `DEEPGRAM_STT_LANGUAGE`, `DEEPGRAM_ENDPOINTING_MS`, `GOOGLE_API_KEY` (hoặc `GEMINI_API_KEY`), `GEMINI_MODEL`, `GEMINI_TTS_MODEL` (mặc định `gemini-3.8-flash-lite-tts`), `GEMINI_TTS_VOICE`, `ASSISTANT_WAKE_WORDS`, `ASSISTANT_TIMEZONE`, `ASSISTANT_REPLY_LANGUAGE`, `ASSISTANT_API_TIMEOUT_MS`, `ASSISTANT_MAX_CONTEXT_CHARS`, `ASSISTANT_QUESTION_WINDOW_MS`.

Luồng hoạt động:

- Khi vào phòng, agent gọi `GET /internal/media-rooms/{roomId}/agent-flags` với `roomId` là tên phòng LiveKit (`mediaRoomId`). Backend trả `{ "publicCode": "...", "captionsEnabled": false, "notesEnabled": true, "assistantEnabled": false }`. Nếu trả 404 (ví dụ phòng nhỏ của breakout) thì agent rời phòng.
- Agent gọi lại endpoint này mỗi `FLAGS_INTERVAL_MS` và lưu cờ trong biến. Cờ đổi thì agent nhận được sau tối đa một chu kỳ.
- Với mỗi track microphone của participant có identity `user_<participantId>` hoặc `guest_<participantId>`, agent mở một luồng STT Deepgram riêng. Identity khác (kể cả agent) bị bỏ qua.
- Mỗi kết quả chốt của STT: nếu `notesEnabled` là true thì gửi `POST /internal/meetings/{publicCode}/transcript-segments` với `{ "participantIdentity", "content", "language" }`. Kết quả tạm thời không được yêu cầu từ Deepgram và không được gửi.
- Nếu `assistantEnabled` là true thì kết quả chốt được cộng dồn vào ngữ cảnh trong bộ nhớ của agent, giới hạn `ASSISTANT_MAX_CONTEXT_CHARS` ký tự gần nhất. Việc này không đi qua backend, không ghi vào `transcripts` và không phụ thuộc `notesEnabled`.
- Trợ lý chỉ trả lời khi câu nói có chứa từ khóa, ở vị trí bất kỳ trong câu, thuộc `ASSISTANT_WAKE_WORDS` (mặc định `trợ lý`, `chợ lý`, `lý ơi`, `assistant`, gồm cả các cách STT hay nghe nhầm). Agent gom các câu chốt tiếp theo của cùng người đó trong `ASSISTANT_QUESTION_WINDOW_MS` thành một câu hỏi, đưa kèm ngữ cảnh cuộc họp cho Gemini, đọc câu trả lời bằng Gemini TTS và phát vào phòng. Văn bản trả lời cũng được gửi qua kênh transcription của LiveKit.
- Khi cờ trợ lý chuyển sang false, agent đóng phiên trợ lý và xóa ngữ cảnh. Agent tự rời khi phòng LiveKit đóng. Agent không tự rời khi phòng tạm thời trống, vì LiveKit giữ phòng một lúc sau khi người cuối rời đi và không giao lại job cho agent nếu người dùng vào lại phòng đó. Agent khởi động lại giữa cuộc họp thì mất ngữ cảnh.
- Endpoint `/internal/...` hiện không xác thực.

Giới hạn cần biết:

- Deepgram STT hỗ trợ tiếng Việt (`vi`) với `nova-3` và `nova-2`. Nếu luồng streaming báo lỗi với `nova-3`, đổi `DEEPGRAM_STT_MODEL=nova-2`.
- Trợ lý nói bằng Gemini TTS (`google.beta.TTS`) qua Gemini API, dùng chung `GOOGLE_API_KEY` với LLM. Gemini TTS có hỗ trợ tiếng Việt, nhưng cần nghe thử để chọn giọng phù hợp qua `GEMINI_TTS_VOICE`. Deepgram TTS không được dùng vì giọng Aura-2 chỉ có tiếng Anh.
