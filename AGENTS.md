# AGENTS.md — Weather App

## Cách giải thích khi tôi hỏi kiến thức
- Trả lời bằng tiếng Việt.
- Khi tôi muốn học một chủ đề, hãy giải thích rõ từ cơ bản đến cách áp dụng, không chỉ đưa ra bản tóm tắt.
- Giải thích lý do và cơ chế khi chúng quan trọng để hiểu vấn đề.
- Dùng ví dụ Java/Spring Boot và liên hệ code trong project nếu phù hợp.
- Nếu chưa kiểm tra code, không khẳng định project đang hoạt động thế nào.
- Cuối câu trả lời, tóm tắt những ý quan trọng cần nhớ.
- Khi tôi chỉ hỏi kiến thức, không tự sửa code nếu tôi chưa yêu cầu.

## Project
Learning project in Java 21, Spring Boot 3.5.x, Maven. Collect daily forecasts from WMO World Weather Information Service pages, persist the latest snapshot per city as JSON, expose local REST APIs. Single monolith; timebox ~3 hours for the approved MVP.

## Source of truth and approval
Read these in order before implementing:
1. `docs/specs/requirements.md` — behavior, scope, acceptance criteria.
2. `docs/specs/design.md` — architecture, contracts and decisions.
3. `docs/specs/tasks.md` — ordered implementation work.
4. `docs/specs/verification.md` — lightweight delivery checks and actual results.

The user approved the WMO forecast collection plan. Execute the approved tasks and record verification evidence. If any material decision conflicts with existing requirements, ask for clarification before changing behavior. Keep requirements, design, and tasks consistent when a change is approved.

## Engineering rules
- Keep the design simple. Use plain static frontend assets and package the same monolith with Docker for Render. No database, cache infrastructure, message broker, auth, or extra framework.
- Use constructor injection; clear names; focused classes. Do not add an interface or abstraction without a concrete need.
- Centralize configurable values in Spring configuration. Explicit timeouts on the outbound client.
- Keep external response DTOs separate from the storage/API contract. Do not blindly expose provider payload.
- API reads local files; it must never call the external API as a side effect.
- Preserve last known good data. No truncated, malformed, or partial snapshots.
- Respect WMO forecast attribution and usage conditions. Keep attribution for existing Open-Meteo files.
- No secrets in the repository; no sample JSON masquerading as live data.

## Verification
- Use the synthetic provider/expected JSON fixtures in `src/test/resources/fixtures/`, a fixed clock, mocked browser access and temporary directories. Focus on happy path, key failure behavior and basic API statuses; do not build an elaborate test suite.
- Run `mvn clean verify` before final delivery, and focused tests as useful during implementation. Use the IDE Maven integration or installed Maven; generate a standard wrapper only if convenient and verified.
- Use `requests/weather.http` for a quick live smoke test if network permits; otherwise record it as blocked in verification.md. No mandatory coverage or load-test targets.
- Do not remove, skip, or weaken a test to make it pass. Do not mark a task or acceptance criterion complete without evidence.
- Report what changed, test command(s) and results, and any limitations. A failed environment check is not a passing build.
