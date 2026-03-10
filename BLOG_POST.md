# Rabbit R1에 커스텀 AI 에이전트를 연결해보았다

> Rabbit R1 + OpenClaw + 로컬 STT/TTS로 만드는 셀프 호스팅 AI 어시스턴트

## 왜 이걸 만들었나

Rabbit R1은 재미있는 하드웨어다. 포켓 사이즈에 카메라가 달려 있고, 터치스크린과 스크롤 휠이 있다. 하지만 공식 소프트웨어는 제한적이다. "이 하드웨어에 내가 원하는 AI 에이전트를 올릴 수 있으면 어떨까?"라는 생각에서 RabbitClaw 프로젝트가 시작되었다.

목표는 단순했다:
- Rabbit R1의 마이크와 카메라를 활용
- 내가 직접 운영하는 AI 에이전트(OpenClaw)에 연결
- 클라우드 API 비용 없이 로컬에서 STT/TTS 처리
- 음성으로 질문하면 음성으로 답변

## 전체 아키텍처

```
┌──────────────┐     ┌──────────────┐     ┌──────────────┐
│   Rabbit R1  │     │ Bridge Server│     │   OpenClaw   │
│  (Android)   │────▶│  (FastAPI)   │────▶│  (AI Agent)  │
│              │◀────│              │◀────│              │
│  음성/카메라  │ WAV │  STT → TTS   │ SSH │   LLM 추론   │
└──────────────┘     └──────────────┘     └──────────────┘
     OkHttp            Port 8420          openclaw CLI
```

세 컴포넌트가 하나의 Mac Mini에서 돌아간다. R1에서 녹음한 음성은 Bridge Server로 전송되고, 로컬 STT(mlx-whisper)로 텍스트 변환 후 OpenClaw에 전달된다. AI 응답은 로컬 TTS(mlx-audio)로 다시 음성으로 변환되어 R1에서 재생된다.

## Bridge Server: FastAPI + Apple Silicon AI

Bridge Server는 Python FastAPI로 만들었다. 핵심은 STT와 TTS를 모두 Apple Silicon에서 로컬로 처리한다는 점이다.

### STT: mlx-whisper

```python
import mlx_whisper

result = mlx_whisper.transcribe(
    audio_path,
    path_or_hf_repo="mlx-community/whisper-medium-mlx"
)
text = result["text"].strip()
```

OpenAI Whisper의 MLX 포팅 버전이다. M 시리즈 칩에서 네이티브로 동작하며, medium 모델 기준 한국어 인식이 충분히 쓸 만하다.

### TTS: mlx-audio

```python
from mlx_audio.tts.generate import generate_audio

generate_audio(
    text=reply_text,
    model_path="prince-canuma/Qwen3-TTS-0.6B-4bit",
    output_path=wav_path
)
```

Qwen3-TTS 0.6B 4bit 양자화 모델을 사용한다. 한국어와 영어 모두 자연스러운 음성을 생성하며, 양자화 덕분에 메모리 사용량이 적다.

### 왜 로컬인가?

Cloud STT/TTS API를 쓰면 간단하겠지만, 세 가지 이유로 로컬을 선택했다:

1. **비용**: 매번 API 호출 비용이 쌓인다
2. **지연 시간**: 네트워크 왕복이 없으니 체감 속도가 빠르다
3. **프라이버시**: 음성 데이터가 외부로 나가지 않는다

Mac Mini M 시리즈면 medium Whisper 모델도 2초 내로 처리된다.

## OpenClaw 연동: SSH 경유 CLI

OpenClaw는 별도 macOS 계정(`openclaw`)에서 돌아가는 AI 에이전트 프레임워크다. 연동 방식을 고민했는데:

- ❌ **OpenAI 호환 API**: 미지원
- ❌ **Webhook**: 비동기 전용(fire-and-forget)으로 동기 응답 불가
- ✅ **SSH + CLI**: 가장 안정적이고 동기적

```bash
ssh openclaw@localhost "source ~/.zshrc; openclaw agent --agent main --json --message '오늘 날씨 어때?'"
```

Python의 `asyncio.create_subprocess_exec`로 SSH를 호출하고, JSON 응답에서 `payloads[*].text`를 파싱한다. 단순하지만 확실하게 동작한다.

## Android App: Material Design 3 + MVVM

R1에서 돌아가는 Android 앱은 전통적인 View 기반 XML + Kotlin으로 만들었다.

### 기술 스택
- **UI**: Material Design 3 Dark Theme
- **아키텍처**: MVVM (ViewModel + StateFlow)
- **카메라**: CameraX
- **네트워크**: OkHttp
- **마크다운**: Markwon + Coil

### 7가지 UI 상태

앱의 모든 UI는 `UiState` sealed interface로 관리된다:

```kotlin
sealed interface UiState {
    data object Idle : UiState
    data object Recording : UiState
    data object Processing : UiState
    data object Playing : UiState
    data object VisionPreview : UiState
    data object VisionProcessing : UiState
    data class Error(val message: String) : UiState
}
```

ViewModel에서 `StateFlow<UiState>`를 발행하면 Activity가 수집해서 UI를 갱신하는 단방향 데이터 흐름이다.

### R1 하드웨어 키 매핑

Rabbit R1의 물리 버튼을 앱 기능에 매핑했다:

```kotlin
class R1KeyMapper(var pttKeyCode: Int = KeyEvent.KEYCODE_VOLUME_DOWN) {
    fun mapKeyEvent(keyCode: Int, action: Int): Action {
        if (keyCode == pttKeyCode) {
            return when (action) {
                KeyEvent.ACTION_DOWN -> Action.PTT_DOWN
                KeyEvent.ACTION_UP -> Action.PTT_UP
                else -> Action.UNHANDLED
            }
        }
        // ...
    }
}
```

볼륨 다운 버튼을 PTT(Push-To-Talk)로 사용하며, 설정에서 다른 키로 변경할 수 있다.

## UI 리디자인: 텔레그램에서 영감을

초기 버전은 하단 3탭 네비게이션(음성/카메라/설정)이었다. 쓸 만했지만 몇 가지 문제가 있었다:

- 텍스트 입력이 불편 (탭에 텍스트 입력이 없음)
- 설정이 다이얼로그라 PTT 키 캘리브레이션이 어색
- 카메라 프리뷰가 작음

텔레그램의 입력 UI를 참고해서 전면 리디자인했다.

### M3 Search Bar 스타일 입력바

Material Design 3의 Search Bar 컴포넌트를 참고했다. `MaterialCardView`에 28dp corner radius를 적용해 pill shape를 만들고, 내부에 카메라/텍스트/액션 버튼을 배치했다.

```
┌──────────────────────────────────────────────┐
│  [📷]   메시지를 입력하세요...          [🎙]  │
└──────────────────────────────────────────────┘
```

오른쪽 아이콘은 상태에 따라 전환된다:
- **텍스트 없음**: 🎙 마이크 (탭하면 녹음 시작)
- **텍스트 입력 중**: ▶ 전송 (오렌지색)
- **녹음 중**: ■ 중지 (빨간색)

### 카메라 전체화면

카메라 프리뷰를 전체화면으로 변경했다. `FrameLayout`에 `elevation: 8dp`를 줘서 다른 뷰 위에 오버레이되고, 상단바와 입력바를 숨긴다. 닫기와 촬영 버튼만 반투명 바 위에 표시된다.

### Immersive 모드 + 키보드

R1은 풀스크린 앱으로 동작해야 하므로 Immersive 모드를 사용한다. 하지만 이 모드에서 소프트 키보드가 제대로 뜨지 않는 문제가 있었다.

해결 방법:
```kotlin
editMessage.setOnFocusChangeListener { view, hasFocus ->
    if (hasFocus) {
        window.insetsController?.show(
            WindowInsets.Type.ime() or WindowInsets.Type.navigationBars()
        )
        view.postDelayed({
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }, 200)
    } else {
        enableImmersiveMode()
    }
}
```

EditText가 포커스를 얻으면 IME와 네비게이션 바를 명시적으로 보여주고, 포커스를 잃으면 Immersive 모드로 복귀한다.

## 실행 화면

540×720 해상도의 R1 에뮬레이터에서 테스트한 결과:

**메인 화면**
- 상단: `RabbitClaw ● 연결 끊김 ⚙`
- 대화 영역: 사용자(오렌지 버블) / AI(다크 버블) + 마크다운 렌더링
- 하단: pill shape 입력바

**카메라 모드**
- 전체화면 프리뷰
- 닫기 + 촬영 FAB 버튼

**녹음 모드**
- "녹음 중..." 상태 텍스트 (빨간색)
- 중지 버튼 (■) 으로 아이콘 전환

**설정 페이지**
- 별도 Activity로 전환
- 서버 주소, 인증 토큰, 언어, PTT 키 설정

## 데이터 흐름 상세

음성 대화의 전체 흐름을 따라가보면:

1. 사용자가 마이크 버튼을 탭 (또는 R1 PTT 키를 누름)
2. `AudioRecorder`가 PCM 16bit mono 16kHz로 녹음 시작
3. 버튼에서 손을 떼면 (또는 중지 탭) 녹음 종료, WAV 인코딩
4. `BridgeClient.sendVoice(wavBytes)` → Bridge Server `/voice`로 POST
5. Bridge Server: WAV → mlx-whisper STT → 텍스트
6. 텍스트 → SSH → OpenClaw CLI → AI 응답
7. AI 응답 → mlx-audio TTS → WAV 생성
8. WAV 파일 + 헤더(사용자 텍스트, AI 응답, 타이밍) 반환
9. 앱: 헤더에서 텍스트 추출 → 대화 버블에 표시
10. `AudioPlayer`가 응답 WAV 재생
11. 재생 완료 → Idle 상태로 복귀

전체 과정이 하나의 HTTP 요청 안에서 완결된다.

## 비용

| 항목 | 비용 |
|------|------|
| STT (mlx-whisper) | 무료 (로컬) |
| TTS (mlx-audio) | 무료 (로컬) |
| AI (OpenClaw) | 무료 (로컬 또는 자체 API) |
| 서버 | Mac Mini (기존 보유) |
| **총 운영 비용** | **전기세** |

## 남은 과제

- **Phase 1: CipherOS 플래싱** — R1 실기기에 커스텀 롬을 올려야 이 앱을 설치할 수 있다. mtkclient를 이용한 부트로더 언락이 필요하다.
- **대화 히스토리 영속화** — 현재는 앱을 종료하면 대화가 사라진다
- **스트리밍 응답** — TTS 완료를 기다리지 않고 점진적 재생
- **다국어 지원** — 현재 한국어 중심이지만 Whisper가 다국어를 지원하므로 확장 가능

## 마무리

Rabbit R1이라는 소형 디바이스에 나만의 AI 에이전트를 연결하는 과정은 예상보다 재미있었다. Apple Silicon의 로컬 추론 성능 덕분에 STT/TTS를 클라우드 없이 처리할 수 있었고, 안드로이드 앱 + FastAPI + SSH라는 단순한 조합으로 실용적인 파이프라인을 만들 수 있었다.

하드웨어를 직접 고르고, 소프트웨어를 직접 짜고, AI 에이전트를 직접 연결하는 — "나만의 AI 디바이스"를 만드는 경험을 추천한다.

---

*RabbitClaw 프로젝트는 [GitHub](https://github.com/kimtoma/RabbitClaw)에서 확인할 수 있다.*
