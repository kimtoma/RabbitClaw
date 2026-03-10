# RabbitClaw 작업 일지

## 프로젝트 개요

**RabbitClaw**는 Rabbit R1 디바이스를 OpenClaw AI 에이전트와 연결하는 게이트웨이 시스템이다. 음성/비전/텍스트 입력을 받아 로컬 STT/TTS를 거쳐 AI 응답을 돌려주는 구조로, 클라우드 API 없이 완전 셀프 호스팅으로 동작한다.

```
Rabbit R1 ──→ Android App ──→ Bridge Server ──→ OpenClaw
                (OkHttp)      (FastAPI:8420)    (SSH CLI)
              ←── WAV + 텍스트 ←── STT/TTS ←── AI 응답
```

---

## 아키텍처

### Bridge Server (Python, FastAPI)
| 구성 요소 | 기술 | 비고 |
|-----------|------|------|
| 프레임워크 | FastAPI + Uvicorn | port 8420 |
| STT | mlx-whisper (`whisper-medium-mlx`) | Apple Silicon 로컬 추론 |
| TTS | mlx-audio (`Qwen3-TTS-0.6B-4bit`) | Apple Silicon 로컬 추론 |
| AI 연동 | OpenClaw CLI via SSH | `ssh openclaw@localhost` |
| Python | 3.14 (venv) | ffmpeg 필요 |

**엔드포인트:**
- `GET /health` — 서버 상태 확인
- `POST /voice` — WAV → STT → OpenClaw → TTS → WAV 응답
- `POST /vision` — 이미지+프롬프트 → OpenClaw → TTS → WAV 응답
- `POST /text` — 텍스트 → OpenClaw → 텍스트 응답 (디버그용)

### Android App (Kotlin, View-based XML)
| 구성 요소 | 기술 | 버전 |
|-----------|------|------|
| 아키텍처 | MVVM (ViewModel + StateFlow) | — |
| UI | Material Design 3 Dark Theme | material 1.12.0 |
| 네트워크 | OkHttp | 4.12.0 |
| 카메라 | CameraX | 1.4.1 |
| 마크다운 | Markwon + Coil | 4.6.2 / 2.7.0 |
| 빌드 | minSdk 33, targetSdk 35, Java 17 | — |

---

## Phase별 작업 내역

### Phase 2: Bridge Server ✅
- FastAPI 서버 구축 (port 8420)
- mlx-whisper 로컬 STT 연동
- mlx-audio 로컬 TTS 연동
- OpenClaw SSH CLI 연동 (`openclaw agent --agent main --json`)
- LaunchAgent 등록 (`com.rabbitclaw.bridge`, KeepAlive)
- Bearer token 인증

### Phase 3: Android App ✅
- MVVM 아키텍처 (MainViewModel + StateFlow)
- 7가지 UI 상태: Idle, Recording, Processing, Playing, VisionPreview, VisionProcessing, Error
- CameraX 카메라 프리뷰 + JPEG 캡처
- AudioRecorder (PCM 16bit mono 16kHz → WAV)
- AudioPlayer (WAV 파싱 + AudioTrack 재생)
- R1KeyMapper (하드웨어 키 매핑, PTT 캘리브레이션)
- ConversationAdapter (RecyclerView + DiffUtil + Markwon 렌더링)
- Coil 이미지 로딩 (메모리 15%, 디스크 50MB 캐시)

### Phase 4: OpenClaw 연동 ✅
- SSH 경유 CLI 호출 방식 확정
- Webhook 비동기 모드 (`hooks.enabled=true`)
- 응답 JSON 파싱 (`payloads[*].text`)
- 타이밍 헤더 (STT/LLM/TTS/Total ms)

### Phase 5: UI 리디자인 ✅ (2026-02-23)

#### 1. 상단 타이틀 바 재배치
- **변경 전:** `[●연결상태] --- [RabbitClaw] [⚙]`
- **변경 후:** `[RabbitClaw] [●연결상태] --- [⚙]`

#### 2. 설정 페이지 분리
- **변경 전:** `showSettingsDialog()` — MaterialAlertDialogBuilder 다이얼로그
- **변경 후:** `SettingsActivity` 별도 Activity
- MaterialToolbar + 뒤로가기 네비게이션
- 뒤로가기 시 자동 저장
- PTT 키 캘리브레이션 (`dispatchKeyEvent` 오버라이드)

#### 3. M3 Search Bar 스타일 입력바
- **변경 전:** BottomNavigationView (음성/카메라/설정) + StatusIndicator
- **변경 후:** pill shape 입력바 (`MaterialCardView`, cornerRadius 28dp)
  - 좌: 카메라 아이콘 → 비전 모드
  - 중앙: EditText (메시지 입력)
  - 우: 마이크/전송/중지 아이콘 (상태에 따라 전환)

#### 4. 카메라 전체화면
- 카메라 프리뷰 시 상단바/입력바 숨김
- `FrameLayout` elevation 8dp로 전체 화면 오버레이
- 닫기(✕) + 촬영(●) 버튼만 하단에 표시

#### 5. 녹음 중지 버튼
- 마이크 탭 → 녹음 시작, 아이콘이 빨간 ■(stop)으로 변경
- 중지 탭 → 녹음 중단 + 전송
- 하드웨어 PTT 키 매핑은 그대로 유지

#### 6. 키보드 수정
- `enableImmersiveMode()`에서 `systemBars()` → `statusBars() | navigationBars()`로 분리
- EditText 포커스 시 `InputMethodManager.showSoftInput()` + `WindowInsetsController.show(IME)` 호출
- `onWindowFocusChanged`에서 EditText 포커스 중이면 immersive 재적용 방지

---

## 삭제된 파일
| 파일 | 이유 |
|------|------|
| `res/menu/bottom_nav.xml` | 하단 탭 삭제 |
| `res/color/bottom_nav_color.xml` | 하단 탭 삭제 |
| `res/values/styles.xml` | NavIndicator 스타일만 포함 |
| `res/layout/dialog_settings.xml` | SettingsActivity로 대체 |

## 추가된 파일
| 파일 | 내용 |
|------|------|
| `SettingsActivity.kt` | 설정 페이지 Activity |
| `activity_settings.xml` | 설정 페이지 레이아웃 |
| `ic_send.xml` | 전송 아이콘 (arrow) |
| `ic_stop.xml` | 녹음 중지 아이콘 (rounded square) |

---

## 커밋 이력

```
3998ee4 Add Android app with telegram-style UI redesign
f144a0e Add bridge server (FastAPI on port 8420)
```

---

## 남은 작업
- **Phase 1:** R1 CipherOS 플래싱 (mtkclient 이용)
- R1 실기기 테스트
- 에러 핸들링 개선 (네트워크 재시도, 타임아웃 UI)
- 대화 히스토리 영속화 (Room 또는 파일)
