# 버전 4 — 익명 무브먼트 통계 공유: 개인정보처리방침·Play 데이터 보안 (2026-12-02)

**정식 반영 전에 반드시 수정**: Play Console 앱 콘텐츠 → 데이터 보안, 개인정보처리방침 페이지.
버전 4를 Alpha에 올리기 전에 데이터 보안 설문을 먼저 바꾸고 올릴 것(설문과 앱 동작이 다르면 거절될 수 있음).

## 앱이 하는 일 (코드 기준)
- 사용자가 보관함의 '익명으로 측정값을 공유하고 통계 보기'를 **직접 켠 경우에만** 서버(Supabase, 서울 리전)와 통신. 기본 꺼짐, 꺼 두면 통신 없음
- 켜면 측정을 저장할 때 아래만 전송: 무브먼트 이름(목록 키, 예 `eta2824`. 목록에서 고르지 않은 시계는 `bph28800`처럼 진동수 그룹 이름), bph, 자세(눕힘/세움), 오차, 진폭, 비트 에러, 이 폰의 무작위 번호(앱이 만든 UUID)
- 시계 모델도 전송: 앱 목록에서 고른 모델은 목록 id, **직접 입력한 모델은 입력한 이름(최대 60자)과 그 이름에서 만든 키**. 이메일·링크·긴 숫자가 든 이름은 앱과 서버가 모두 거부. 직접 입력한 이름은 운영자가 승인하기 전에는 다른 사용자에게 보이지 않음
- 보내지 않는 것: 시계 이름·사진·메모·구매일·가격·착용 기록·소리(녹음)·이름·이메일·계정·위치·광고 ID
- 통신은 HTTPS. 표는 앱이 직접 읽거나 쓸 수 없고 서버 함수로만 접근. 통계는 같은 무브먼트·같은 자세 종류의 서로 다른 폰 5대 이상일 때만 공개
- 사용자가 '내가 올린 값 모두 지우기'로 서버의 자기 데이터를 지울 수 있음. 1년 지난 값은 운영자가 정리
- 안드로이드 `INTERNET` 권한 추가됨

## Play Console 데이터 보안 설문 답
| 질문 | 답 |
|---|---|
| 앱이 사용자 데이터를 수집하거나 공유하나요? | **예 (수집)**, 공유는 아니요(서비스 제공업체 Supabase에 맡기는 것은 '공유'에 해당하지 않음) |
| 수집하는 데이터 유형 | **앱 활동 → 기타 사용자 생성 콘텐츠 또는 앱 활동**(측정값, 시계 모델 이름), **기기 또는 기타 ID**(앱이 만든 무작위 번호) |
| 수집 목적 | 앱 기능(무브먼트 통계 비교) |
| 이 데이터 수집은 필수인가요, 선택인가요? | **선택**(사용자가 켠 경우에만) |
| 전송 중 암호화 | **예** |
| 사용자가 삭제를 요청할 수 있나요? | **예**(앱 안 '내가 올린 값 모두 지우기') |
| 개인 식별 가능? | 아니요 (이름·계정과 연결되지 않은 무작위 번호) |
- 마이크 소리는 기기 안에서만 분석하고 보내지 않으므로 '오디오' 수집 없음으로 유지
- 위 답은 제가 정리한 안이니 설문 화면의 설명을 읽고 다르면 화면 설명을 따를 것

## 개인정보처리방침에 추가할 문구 (한국어)
> **익명 무브먼트 통계(선택)**
> 보관함에서 '익명으로 측정값을 공유하고 통계 보기'를 직접 켠 경우에만, 측정을 저장할 때 다음 정보를 서버로 보냅니다: 무브먼트 이름, 진동수(bph), 자세(눕힘/세움), 하루 오차, 진폭, 비트 에러, 그리고 이 휴대폰에서 앱이 만든 무작위 번호. 시계 이름, 사진, 메모, 구매 정보, 착용 기록, 녹음된 소리, 이름·이메일·계정·위치·광고 ID는 보내지 않습니다. 이 정보는 같은 무브먼트를 쓰는 사용자들의 평균과 순위를 계산하는 데에만 쓰이며, 기기 5대 이상이 모인 통계만 공개됩니다. 기능을 꺼 두면 서버와 통신하지 않습니다. 사용자는 앱의 '내가 올린 값 모두 지우기'로 언제든 자신이 올린 값을 삭제할 수 있고, 1년이 지난 값은 삭제합니다. 데이터는 Supabase(서울 리전)에 저장되며 전송 중 암호화(HTTPS)됩니다.

## Privacy policy addition (English)
> **Anonymous movement statistics (optional)**
> Only if you turn on "Share my results anonymously and see statistics" in the Watch Box, saving a measurement sends: the movement name, beat rate (bph), position (flat/upright), daily rate, amplitude, beat error, and a random number the app created on this phone. Watch names, photos, notes, purchase details, wear records, recorded sound, name, email, account, location and advertising ID are never sent. The data is used only to compute averages and rankings among users of the same movement, and statistics are shown only once 5 or more phones have contributed. While the option is off, the app does not contact the server. You can delete everything you uploaded at any time with "Delete everything I uploaded" in the app; values older than one year are deleted. Data is stored with Supabase (Seoul region) and encrypted in transit (HTTPS).
