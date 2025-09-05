/*
🎯 목적
Spring Boot 기반의 "마피아" 웹게임(최대 15인, DB 미사용)을 구현한다.
영속성은 서버 로컬 파일(JSON)로 처리하고, 게임 진행은 WebSocket으로 실시간 동기화한다.
테스트 가능한 구조(서비스/도메인/저장소 분리)와 단일 서버 기준 안정적인 동시성 제어를 포함한다.

✅ 산출물(필수)
1) Gradle(Spring Boot 3.x / JDK 17+) 프로젝트
    - 의존성: spring-boot-starter-web, spring-boot-starter-websocket, spring-boot-starter-validation,
      jackson, lombok(optional), spring-boot-starter-test
    - (주의) JPA/H2 등 DB 관련 의존성 금지
2) 폴더 구조
    - domain: Player, Role, Phase, GameState, Vote, NightAction, Events 등
    - service: GameService, RoomService, TimerService, FileStore, EventBus 등
    - repository: FileRoomRepository(파일 기반), FileUserSessionRepository(선택)
    - websocket: WebSocketConfig(STOMP/SockJS), Message DTO, Interceptor
    - controller: RoomController(REST), HealthController(REST 헬스체크)
    - static(or frontend): 최소한의 대기실/게임 화면(HTML/JS) 샘플
    - config: AppProps(파일 경로, 타이머 설정)
3) 실행/테스트 문서(README)
    - 빌드/실행 방법, 프론트 접속 방법, 파일 저장 경로, 기본 시나리오
4) 단위/통합 테스트
    - 역할 배정, 투표/동률, 타이머 만료, 파일 저장/복구, 동시성(멀티 스레드 이벤트) 등

🧱 기능 요구사항(최소 사양)
- 대기실(룸) 생성/목록/입장/퇴장
- 최대 인원: 15 (룸별 인원 제한)
- 역할: Mafia(마피아), Doctor(의사), Detective(경찰), Villager(시민)
- 페이즈: LOBBY → NIGHT → DAY(토론) → VOTE(투표) → RESOLUTION(처형/결과) → NIGHT …
- 채팅: 공개 채팅(주간), 마피아 전용 채팅(야간), 사망자 채팅(관전/유령)
- 타이머: NIGHT/ DAY/ VOTE 에 각 N초 제한, 자동 진행
- 재접속: 같은 브라우저/토큰으로 재입장 시 동일 플레이어로 복귀
- 서버 권위(Authoritative): 모든 결정은 서버가 검증 및 확정

🗂 파일 영속화(데이터 예시/정책)
- 기본 경로: ./data
    - rooms/{roomId}.json (룸 상태: 참가자/역할/페이즈/타이머/행동/로그)
    - logs/{roomId}-{yyyyMMdd}.log (텍스트 로그)
    - backups/{roomId}/{timestamp}.json (주요 전환점 스냅샷)
- JSON 스키마(요지)
  {
  "roomId": "r-123",
  "name": "밤하늘마피아",
  "maxPlayers": 15,
  "phase": "DAY|NIGHT|VOTE|RESOLUTION|LOBBY",
  "players": [
  {"id":"p-1","nickname":"현수","role":"MAFIA|DOCTOR|DETECTIVE|VILLAGER","alive":true}
  ],
  "actions": { "night": { "mafiaKills":[...], "doctorSaves":[...], "detectiveChecks":[...] } },
  "votes": { "current": [{"from":"p-2","to":"p-1"}] },
  "createdAt": "...", "updatedAt": "..."
  }
- 동시성 안전 저장: ReentrantReadWriteLock 혹은 룸별 단일 스레드 이벤트 루프(권장)
- 손상 대비: 저장 시 tmp → atomic move, 주기적 백업(라운드 종료마다)

📡 통신(실시간/REST)
- WebSocket(STOMP, SockJS fallback 사용):
    - 클라이언트 구독:
      /topic/room/{roomId} (방 공지/상태 브로드캐스트)
      /user/queue/room/{roomId} (개인 알림: 역할/조사결과 등)
    - 클라이언트 발행:
      /app/room/{roomId}/chat.public
      /app/room/{roomId}/chat.mafia
      /app/room/{roomId}/action.vote
      /app/room/{roomId}/action.night (mafia/doctor/detective)
      /app/room/{roomId}/ready.toggle
- REST(룸/입장/진입 토큰 발급 등)
    - POST /api/rooms {name, maxPlayers<=15} → {roomId}
    - GET  /api/rooms → [{roomId,name,playersCount,maxPlayers,phase}]
    - POST /api/rooms/{roomId}/join {nickname} → {playerId, accessToken}
    - POST /api/rooms/{roomId}/leave {playerId, accessToken}
    - GET  /api/rooms/{roomId}/state (디버그/재접속용: 요약 상태)
    - POST /api/rooms/{roomId}/start (호스트 전용, 자동 역할 배정 시작)
- 인증/세션(경량)
    - 룸 입장 시 accessToken 발급(메모리+파일 동기화)
    - WebSocket handshake 시 토큰 검증(Interceptor)
    - 동일 토큰 재접속 허용(유저 교체/중복 로그인 방지)

🧠 게임 규칙(서버 권위)
- 역할 배정: 플레이어 수에 따라 마피아 수 자동 산정(예: 5~6명:1, 7~9명:2, 10~12명:3, 13~15명:3~4)
- 야간 처리 순서: Doctor → Mafia → Detective(결과는 개인 큐로 통지)
- 주간: 공개 채팅 허용(사망자는 관전 채팅만), 타이머 종료 시 투표 단계
- 투표: 과반/최다 득표; 동률 시 ‘무효처형’ 또는 재투표(설정값으로 선택)
- 승리 판정: 마피아 수 == 시민 진영 수 → 마피아 승 / 마피아 0 → 시민 승
- 이탈/재접속: 호스트 퇴장 시 임의 승계 / 인원 감소로 인한 즉시 승리 조건 재평가

⏱ 타이머/스케줄러
- Room 단위로 ScheduledExecutorService 1개(혹은 Spring @Scheduled+이벤트 큐)
- 남은 시간 브로드캐스트(초단위 or n초 간격)
- 타이머 만료 시 서버가 다음 페이즈 이벤트를 큐에 적재하고 처리

🧵 동시성 모델(권장)
- “룸별 단일 스레드 이벤트 루프(Actor-like)”
    - 모든 사용자 입력(WebSocket/REST)은 RoomEvent로 큐잉
    - 전환/연산/파일저장은 같은 루프에서 순차 처리
    - 장점: 락 최소화/정합성↑, 디버그 쉬움
- 대안: 서비스 레벨에서 ReentrantLock + 불변 DTO 복제 후 저장

🛡️ 부정행위/보안
- 서버측 검증: 페이즈/권한/생존여부 체크, 중복 액션 방지
- 메시지 속도 제한(플러딩 차단), 공격적 콘텐츠 필터(기본)
- WebSocket heartbeat/keep-alive, 고아 세션 청소

🧪 테스트 시나리오(예시)
- 5/8/12/15인 케이스 역할 배정 및 승리 조건
- 투표 동률/재투표/무효처형
- 타이머 만료 자동 진행(야간→주간→투표)
- 파일 저장/복구(강제 종료 후 재시작 시 스냅샷 로딩)
- 동시 다발 입력(같은 초에 중복 액션) 정합성 유지
- 재접속 토큰 검증, 중복 로그인 차단
- 마피아 비밀 채팅 공개 채팅과 분리 검증

🧰 설정값(AppProps 예시)
- mafia.minPlayers=5
- room.maxPlayers=15
- timer.nightSeconds=60
- timer.daySeconds=120
- timer.voteSeconds=45
- storage.basePath=./data
- storage.backupEveryPhase=true
- vote.tiePolicy=NO_LYNCH | REVOTE

📜 메시지/DTO 계약(요지)
- ChatMessage {type: PUBLIC|MAFIA|DEAD, senderId, content, ts}
- VoteCommand {fromPlayerId, toPlayerId}
- NightActionCommand {type: MAFIA_KILL|DOCTOR_SAVE|DETECTIVE_CHECK, targetPlayerId}
- PhaseChangedEvent {phase, remainingSeconds}
- GameStateSummary {phase, alivePlayers, lastDeath(optional), timer, myRole(optional)}

🖥️ 간단 프런트(최소)
- / (대기실 목록/생성/입장)
- /room/{roomId} (닉네임 설정→접속→역할 수신→채팅/버튼)
- WebSocket 연결/구독, 타이머 UI, 투표/야간 액션 버튼

🔩 구현 세부 가이드
- GameService
    - startGame(roomId): 역할 배정, NIGHT 진입, 타이머 시작
    - handleVote/handleNightAction/handleChat: 검증 → 상태 변경 → 브로드캐스트 → 파일 저장
    - nextPhase(roomId): 현재 페이즈 종료 처리 → 결과 반영 → 다음 페이즈 세팅
- RoomService
    - create/join/leave/list/getState
    - host 결정/승계, 재접속 토큰 관리
- FileStore
    - saveRoomState(roomId, GameState) / loadRoomState(roomId)
    - atomic write(tmp → move), 백업 폴리시
- WebSocketConfig
    - STOMP /app, /topic, /queue 설정
    - Interceptor에서 accessToken 검증
- 이벤트 브로드캐스트
    - convertAndSend("/topic/room/{id}", event)
    - convertAndSendToUser(playerSession, "/queue/room/{id}", privateEvent)

📎 예시(코드 스켈레톤)
class GameState {
String roomId;
Phase phase; // LOBBY, NIGHT, DAY, VOTE, RESOLUTION
List<Player> players;
Map<String, String> votes; // from -> to
NightActions actions;
Instant updatedAt;
}

enum Role { MAFIA, DOCTOR, DETECTIVE, VILLAGER }
enum Phase { LOBBY, NIGHT, DAY, VOTE, RESOLUTION }

record VoteCommand(String fromPlayerId, String toPlayerId) {}
record NightActionCommand(String type, String targetPlayerId) {}

@Service class GameService {
// 룸별 이벤트 큐(단일 스레드 실행기) 맵
private final Map<String, ExecutorService> loops = new ConcurrentHashMap<>();
public void handleVote(String roomId, VoteCommand cmd) { enqueue(roomId, () -> { /* 검증→적용→브로드캐스트→파일저장 */ }); }
public void handleNightAction(String roomId, NightActionCommand cmd) { enqueue(roomId, () -> { /* ... */ }); }
private void enqueue(String roomId, Runnable r) { loops.computeIfAbsent(roomId, k -> Executors.newSingleThreadExecutor()).submit(r); }
}

🟩 수용 기준(Definition of Done)
- 15인 방에서 3판 연속 자동/수동 진행 모두 성공(서버 리스타트 1회 포함)
- 강제 종료 후 재시작 시 마지막 스냅샷 기준으로 복구
- 동시 입력(>50 req/s)에서도 상태 일관성/파일 무결성 유지
- 단위/통합 테스트 20+개 통과, README 절차대로 재현 가능

⚠️ 제약
- 단일 서버, 단일 프로세스 기준(수평 확장/멀티 인스턴스 비대상)
- 외부 DB/메시지 브로커 미사용
- 파일 경로는 애플리케이션 루트 상대 경로 사용(환경변수로 재정의 가능)

이 명세에 따라 "코드/설정/테스트/문서"를 한 번에 생성하라.
도메인/서비스/리포지토리/웹소켓/컨트롤러/정적 리소스까지 최소 실행 가능한 상태로 구현하고,
README에 실행 절차와 플레이 흐름을 상세히 기재하라.
*/
