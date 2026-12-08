<div align="center">

# 🌱 EverGarden

**여행이 정원이 되는 앱 · 안드로이드**

다녀온 지역을 인증하면 정원에 식물이 자라고,<br>
여행 계획 · 기록 · 미래의 나에게 쓰는 편지까지 한 곳에 모아요.

<br>

<img src="docs/screenshots/garden.png" width="230" alt="정원">&nbsp;&nbsp;
<img src="docs/screenshots/trip-detail.png" width="230" alt="여행 일정">&nbsp;&nbsp;
<img src="docs/screenshots/capsule-detail.png" width="230" alt="타임캡슐 편지">

<br><br>

![Android](https://img.shields.io/badge/Android-8.0+-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Backend](https://img.shields.io/badge/Backend-Spring%20Boot-6DB33F?logo=springboot&logoColor=white)

<sub>iOS 앱([evergarden-ios](https://github.com/evergarden-labs/evergarden-ios))과 같은 서버를 쓰고, 화면 · 색 · 글꼴 · 오류 처리를 똑같이 맞춰요.</sub>

</div>

---

## 목차

- [화면 둘러보기](#-화면-둘러보기)
  - [정원](#-정원--garden) · [플래너](#-플래너--planner) · [아카이브](#-아카이브--archive) · [타임캡슐](#-타임캡슐--capsule) · [커뮤니티](#-커뮤니티--community) · [마이](#-마이--my-menu)
- [시작하기](#-시작하기)
- [출시 빌드](#-출시-빌드)
- [프로젝트 구조](#-프로젝트-구조)
- [관련 저장소](#-관련-저장소)

---

## 📱 화면 둘러보기

### 🌷 정원 · GARDEN

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/garden.png" width="220" alt="정원"></td>
    <td align="center"><img src="docs/screenshots/travel-map.png" width="220" alt="여행 지도"></td>
    <td align="center"><img src="docs/screenshots/collection.png" width="220" alt="정원 도감"></td>
  </tr>
  <tr>
    <td align="center"><b>나의 정원</b></td>
    <td align="center"><b>여행 지도</b></td>
    <td align="center"><b>정원 도감</b></td>
  </tr>
</table>

- 지금 있는 곳에서 **지역 인증**을 하면 그 지역의 식물이 정원에 심어지고, 다시 인증할수록 자라요.
- **여행 지도**에서 16개 시 · 도 중 어디를 다녀왔는지 한눈에 보고, 지역별 둘러볼 곳을 추천받아요.
- **도감**에는 지역마다 하나씩 있는 식물을 모아요. 아직 안 간 곳은 `???`로 남아 있어요.

### 🗓️ 플래너 · PLANNER

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/planner.png" width="220" alt="여행 플래너"></td>
    <td align="center"><img src="docs/screenshots/trip-detail.png" width="220" alt="여행 일정 상세"></td>
    <td align="center"><img src="docs/screenshots/place-search.png" width="220" alt="장소 검색"></td>
  </tr>
  <tr>
    <td align="center"><b>여행 목록</b></td>
    <td align="center"><b>일정 · 동선 지도</b></td>
    <td align="center"><b>장소 담기</b></td>
  </tr>
</table>

- 여행을 만들면 날짜에 맞춰 **예정 · 여행 중 · 완료**로 알아서 나뉘어요.
- 일차별로 장소를 담으면 카카오맵 위에 **순서와 이동 거리**가 그려져요.
- 한국관광공사 데이터로 **관광지 · 음식점 · 숙박**을 찾고, **주변 5km 추천**과 **AI 순서 정리**로 동선을 다듬어요.

### 📚 아카이브 · ARCHIVE

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/archive.png" width="220" alt="나의 아카이브"></td>
    <td valign="middle">
      <ul>
        <li>여행 기록을 <b>책 · 폴라로이드 · 앨범 · 스크랩북</b> 네 가지 모양으로 꾸며요.</li>
        <li>여행 일정과 연결하면 날짜별로 페이지가 나뉘어요.</li>
        <li>친구를 초대해 <b>실시간으로 함께 편집</b>할 수 있어요 (OkHttp WebSocket 위에 STOMP를 직접 구현).</li>
        <li>이름이나 여행 기간(예: <code>2026.12</code>)으로 찾아요.</li>
      </ul>
    </td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/archive-book.png" width="180" alt="책"></td>
    <td align="center"><img src="docs/screenshots/archive-polaroid.png" width="180" alt="폴라로이드"></td>
    <td align="center"><img src="docs/screenshots/archive-album.png" width="180" alt="앨범"></td>
    <td align="center"><img src="docs/screenshots/archive-scrapbook.png" width="180" alt="스크랩북"></td>
  </tr>
  <tr>
    <td align="center" valign="top"><b>📖 책</b><br><sub>하루가 한 쪽이 되는 여행 일기.<br>사진 아래에 그날의 이야기를<br>손글씨로 적어요.</sub></td>
    <td align="center" valign="top"><b>📸 폴라로이드</b><br><sub>마음에 든 순간을 한 장씩<br>집게로 걸어 두는 사진 벽.<br>한 줄 메모가 함께 걸려요.</sub></td>
    <td align="center" valign="top"><b>🍊 앨범</b><br><sub>여행 일차별로 차곡차곡<br>끼워 넣는 포켓 앨범.<br>친구와 함께 채울 수 있어요.</sub></td>
    <td align="center" valign="top"><b>✂️ 스크랩북</b><br><sub>마스킹테이프로 붙이고<br>스티커로 꾸미는 콜라주.<br>제일 자유로운 모양이에요.</sub></td>
  </tr>
</table>

### 🫙 타임캡슐 · CAPSULE

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/capsule.png" width="220" alt="봉인된 캡슐"></td>
    <td align="center"><img src="docs/screenshots/capsule-opened.png" width="220" alt="열어본 기록"></td>
    <td align="center"><img src="docs/screenshots/capsule-detail.png" width="220" alt="캡슐 편지"></td>
  </tr>
  <tr>
    <td align="center"><b>봉인된 캡슐</b></td>
    <td align="center"><b>열어본 기록</b></td>
    <td align="center"><b>편지 읽기</b></td>
  </tr>
</table>

- **날짜가 되거나 그 장소에 다시 가면** 열리는 편지를 묻어요.
- **미래의 나**에게, 또는 **소중한 사람**에게 보낼 수 있어요. 받는 사람에게는 도착 · 열림 알림이 가요.
- 열어본 편지에는 **답장 캡슐**을 묻을 수 있어요.

### 💬 커뮤니티 · COMMUNITY

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/community.png" width="220" alt="커뮤니티"></td>
    <td align="center"><img src="docs/screenshots/post-detail.png" width="220" alt="게시물"></td>
    <td valign="middle">
      <ul>
        <li>내 여행 코스와 아카이브를 공유해요.</li>
        <li><b>인기 · 최근 30일</b>과 <b>최신</b>, 지역별로 둘러봐요.</li>
        <li>마음에 드는 코스는 <b>내 일정으로 가져오기</b> 한 번이면 내 플래너에 들어와요.</li>
        <li>좋아요 · 댓글 · 신고</li>
      </ul>
    </td>
  </tr>
</table>

### 🧚 마이 · MY MENU

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/mypage.png" width="220" alt="마이 메뉴"></td>
    <td valign="middle">
      <ul>
        <li>기록 · 정원 · 커뮤니티 · 타임캡슐 현황을 한눈에 봐요.</li>
        <li>내 게시물 · 좋아요한 게시물 · 알림 설정</li>
        <li>카카오 · 네이버 · 구글 로그인</li>
        <li>회원 탈퇴는 <b>30일 안에 복구</b>할 수 있어요. 30일이 지나면 기록이 모두 지워져요.</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🚀 시작하기

### 필요한 것

- Android Studio (JDK 17) · Android 8.0(API 26) 이상 기기나 에뮬레이터
- 백엔드 서버 — 로컬로 띄우거나 운영 서버를 써요 ([evergarden-backend](https://github.com/evergarden-labs/evergarden-backend))

| | |
| --- | --- |
| 언어 · UI | Kotlin · Jetpack Compose (Material 3) |
| 화면 이동 | Navigation 3 |
| 서버 통신 | OkHttp · kotlinx.serialization |
| 지도 · 이미지 | 카카오맵 SDK · Coil |
| 토큰 저장 | Android Keystore로 암호화 (iOS의 Keychain 자리) |
| 대상 API | 36 (최소 26) |

### 1. 소셜 로그인 키 넣기

저장소 맨 위 `local.properties`(git에 올라가지 않아요)에 카카오 · 네이버 키를 넣어요.

```properties
KAKAO_NATIVE_APP_KEY=...
NAVER_CLIENT_ID=...
NAVER_CLIENT_SECRET=...
```

키가 없어도 빌드는 되지만, 그 로그인은 동작하지 않아요.

- **카카오** — 카카오 개발자 콘솔에 이 PC 서명의 **키 해시**가 등록돼 있어야 해요.
- **구글** — 앱에 넣는 키가 없어요. Google Cloud의 안드로이드 OAuth 클라이언트(패키지 이름 + 서명 SHA-1)와 자동으로 짝지어져요.
  다른 PC의 디버그 키처럼 등록하지 않은 서명이면 `DEVELOPER_ERROR`로 실패해요.

### 2. 실행하기

Android Studio로 이 폴더를 열고 ▶ 실행해요. 명령줄로는:

```bash
./gradlew installDebug          # 에뮬레이터 · 연결된 기기에 설치
./gradlew testDebugUnitTest     # 단위 테스트
```

### 3. 어느 서버에 붙을지

| 실행 방법 | 붙는 서버 |
| --- | --- |
| `installDebug` (Android Studio ▶) | 로컬 백엔드 `http://10.0.2.2:8080` (에뮬레이터에서 맥의 localhost) |
| `installDebug -PegApiHost=<주소>` | 그 주소 (예: `https://evergarden-api.space`) |
| `installR8Check` | 로컬 백엔드 — 출시용처럼 R8로 줄인 빌드 |
| Play 스토어 (release) | 운영 서버 |

```bash
./gradlew installDebug -PegApiHost=https://evergarden-api.space
```

> 로컬 서버와 운영 서버는 로그인 정보가 따로라서, 서버를 바꾸면 한 번 다시 로그인해요.

---

## 📦 출시 빌드

- 출시 빌드는 **R8로 코드를 줄이고** 안 쓰는 리소스를 빼요. 규칙은 [`app/proguard-rules.pro`](app/proguard-rules.pro)에 있어요.
- `./gradlew installR8Check`는 출시 빌드와 똑같이 줄이되 디버그 키로 서명하고 로컬 서버를 봐요.
  디버그 앱 위에 덮어 깔아도 로그인이 그대로 남아서, 출시 전에 화면이 깨지지 않는지 확인하기 좋아요.
- 업로드 키 서명 · Play Console 내부 테스트 올리기는 [docs/release.md](docs/release.md)를 봐요.

---

## 🗂️ 프로젝트 구조

```
app/src/main/kotlin/com/ysj/evergarden/
├── app/            앱 시작 · 로그인 상태 · 첫 화면 고르기
├── network/        API 클라이언트 · 응답 봉투 · 오류 코드 · 날짜 형식
│   └── auth/       토큰 저장(Keystore) · 자동 재발급 (동시에 여러 요청이 와도 한 번만)
├── auth/           카카오 · 네이버 · 구글 로그인
├── garden/         정원 · 지역 인증 · 도감
├── planner/        여행 · 장소 검색 · 동선
├── archive/        아카이브 · 실시간 공동 편집 (STOMP)
├── capsule/        타임캡슐 · 현재 위치
├── community/      피드 · 게시물 · 댓글
├── notification/   알림 · 안 읽은 알림 수
├── media/          사진 · 영상 올리기
├── designsystem/   색 · 글꼴 · 픽셀 배경 (iOS DesignSystem과 같은 이름)
└── ui/             화면 (탭별 폴더)
    ├── tabs/       하단 탭 6칸
    └── theme/      Material 테마
```

설계 문서는 백엔드 저장소에 있어요.

- [API 명세](https://github.com/evergarden-labs/evergarden-backend/blob/main/src/main/resources/static/evergardenapi.yaml) · [에러 코드](https://github.com/evergarden-labs/evergarden-backend/blob/main/docs/error-codes.md) · [ERD](https://github.com/evergarden-labs/evergarden-backend/blob/main/docs/erd.md)
- [설계 결정 기록](https://github.com/evergarden-labs/evergarden-backend/blob/main/docs/decisions.md) · [실시간 공동 편집](https://github.com/evergarden-labs/evergarden-backend/blob/main/docs/realtime-editing.md) · [장소 데이터 동기화](https://github.com/evergarden-labs/evergarden-backend/blob/main/docs/place-data-sync.md)

---

## 🔗 관련 저장소

| 저장소 | 설명 |
| --- | --- |
| [evergarden-ios](https://github.com/evergarden-labs/evergarden-ios) | iOS 앱 (SwiftUI) — 같은 화면 · 같은 서버 |
| [evergarden-backend](https://github.com/evergarden-labs/evergarden-backend) | Spring Boot API 서버 · EC2 blue/green 배포 |
| [evergarden-admin](https://github.com/evergarden-labs/evergarden-admin) | 운영자용 관리자 웹 (회원 · 신고 · 콘텐츠 관리) |

---

<div align="center">

📄 [개인정보 처리방침](https://evergarden-api.space/privacy) · [계정 삭제 안내](https://evergarden-api.space/account-deletion) · [글꼴 라이선스](licenses/fonts)

<sub>장소 정보: 한국관광공사 · 지도: 카카오맵 · 글꼴: Jua, Gaegu, Noto Sans KR (SIL OFL)</sub>

</div>

<details>
<summary><sub>아카이브 예시 화면에 쓴 사진 출처 (Wikimedia Commons)</sub></summary>

<sub>

- 해운대 해수욕장 — Mobius6, [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Haeundae_Beach_20200522_005.jpg)
- 경복궁 벚꽃 · 경복궁 벚나무 — WorldContributor, [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Cherry_flowers_during_the_cherry_blossom_at_the_Gyeongbokgung_Palace,_South_Korea.jpg) · [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Cherry_trees_at_the_Gyeongbokgung_Palace_with_traditional_dressed_women_in_the_background,_Seoul,_South_Korea.jpg)
- 북촌 한옥마을 (2장) — Basile Morin, [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Bukchon-ro_11-gil_street_with_hanok_houses_and_blue_sky_in_Bukchon_Hanok_Village_Seoul.jpg) · [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Traditional_hanok_houses_at_golden_hour_in_Bukchon_Hanok_Village_in_Seoul.jpg)
- 성산일출봉 · 첨성대 · 월정교 — Bernard Gagnon, [CC0](https://commons.wikimedia.org/wiki/File:Seongsan_Ilchulbong_01.jpg) · [CC0](https://commons.wikimedia.org/wiki/File:Cheomseongdae_Observatory_01.jpg) · [CC0](https://commons.wikimedia.org/wiki/File:Woljeonggyo_Bridge_01.jpg)
- 고기국수 — 신동혁, [CC0](https://commons.wikimedia.org/wiki/File:Gogi-guksu.jpg)
- 제주 귤밭 — Jeju Olle Foundation, [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Jejuolle-route-07(4).jpg)
- 협재 해수욕장 — Lcarrion88, [CC BY-SA 4.0](https://commons.wikimedia.org/wiki/File:Hyeopjae_Beach_Scenery.jpg)
- 보문호 — Grete Howard, [CC BY 3.0](https://commons.wikimedia.org/wiki/File:Korea-Gyeongju-Bomun_Lake_in_autumn-01.jpg)
- 불국사 연못 — Beth Del Vecchio, [CC BY 2.0](https://commons.wikimedia.org/wiki/File:Bulguksa_Lake_scenery.jpg)

</sub>
</details>
