# 달력 날짜 저장과 전환

계정별 cycle_setting의 revision으로 동시 편집을 검사한다. cycle_record의 키는 계정과 시작일이며 종료일은 진행 중에 비워 둔다. cycle_sharing은 공유를 끄면 삭제한다. 연결 ID와 동의를 매번 확인한다. 공유를 보류한 기간에는 이전 계산 기준을 유지한다.

자동 계산은 마지막 두 시작일의 간격과 가장 최근에 끝난 기록의 길이를 각각 사용한다. 진행 중인 기록은 시작일만 반영한다. 자료가 없으면 저장한 기준값을 쓴다. V26에 모드가 없으므로 28일과 5일은 항목별로 자동으로 전환하고 나머지는 직접 설정으로 유지한다. 표본 수와 변동 폭 기준은 앱의 표시 정책이다. [ASRM의 달력 추정법](https://www.asrm.org/practice-guidance/practice-committee-documents/optimizing-natural-fertility-a-committee-opinion-2021/)을 참고한 예상치로 피임 판단에 사용할 수 없다.

## 코드 구조

- `controller/CycleController`는 인증된 사용자 ID를 전달하고 처리 결과를 HTTP 응답으로 변환한다.
- `service/CycleService`는 연결과 편집 권한을 확인하고 트랜잭션 안에서 조회와 저장을 조율한다.
- `domain/CycleHistory`와 `CycleSettings`는 기록과 설정으로 계산 기준을 결정한다. `CycleSharing`은 이전 예측을 언제까지 유지할지 결정한다.
- `domain/CyclePredictionPolicy`는 본인과 상대방의 예측을 별도로 만든다. 상대방 경로에서는 현재 연결에 대한 동의를 먼저 확인하고 공개 가능한 기준만 사용한다.
- `repository/CycleRepository`는 SQL과 버전 검사를 담당한다. V26 원문 해석은 `CycleSchema`에만 남긴다.

## 배포

단일 인스턴스 교체 시 새 서버가 V27 테이블을 만들고 원본을 사전 검사한다. private_cycle을 private_cycle_v26_pending으로 변경한 뒤 한 트랜잭션에서 이관하고 계정마다 다시 읽어 대조한다. 이때 구버전의 해당 API만 잠시 실패할 수 있다. 완료하면 private_cycle_v26_backup으로 바뀐다. 원본은 기존과 같은 접근 제한과 계정 삭제 연쇄 처리를 유지한다. 보관 종료 시 운영 백업 정책에 따라 별도로 폐기한다.

실패하면 현재 테이블명과 revision부터 확인한다. pending만 남은 경우 같은 버전으로 재시작해 검증을 재개한다. 원본과 백업이 동시에 있으면 자동 병합하지 않는다. 전환 후 새 기록이나 공유 철회가 발생할 수 있어 구버전 재배포나 백업 덮어쓰기를 금지하고 새 구조에서 수정한다. 진단 로그에 원문과 개인 식별자를 남기지 않는다.

## V28 내 달력 표시

cycle_setting의 display_enabled가 NULL이면 최초 설정 전이다. 이때만 같은 사용자와 연결에 속한 기존 기기 설정을 가져온다. 기존 값이 없으면 표시를 끈 상태로 시작한다. 명시적으로 끈 상태는 FALSE로 저장해 다른 기기의 옛 설정이 되살아나지 않게 한다. display_actual, display_periods, display_fertile, display_ovulation은 전체 표시를 꺼도 유지한다.

표시만 변경할 때는 PUT /cycle/display에서 본인과 연결, revision을 확인한 뒤 설정 행만 변경한다. 공유 또는 예측 기준도 바꾸면 PUT /cycle에서 한 트랜잭션으로 처리한다. 이전 앱에서 display를 생략하면 기존 값을 유지한다. 상대방에게는 이 값을 반환하지 않으며, 공유받은 날짜를 표시할지는 수신 기기에서 계속 정한다. API를 먼저 배포한다.

## V29 주기별 범위

최근 최대 6개 시작일 간격에서 최장과 최단의 차이가 7일을 넘거나 21~35일을 벗어나면 변동 폭을 고려한다. 자동 주기의 다음 시작일 범위는 마지막 시작일에 관측된 최단·최장 간격을 각각 더한다. 주기 간격이 하나뿐이면 단일 시작일을 사용한다. 15~365일 밖의 간격은 범위에서 제외하고 직전 간격 자체가 이 범위를 벗어나면 자동 예측을 보류한다.

주기 변동이 큰 경우 [NHS 안내](https://www.nhs.uk/conditions/periods/fertility-in-the-menstrual-cycle/)를 참고해 가장 이른 시작일 16일 전부터 가장 늦은 시작일 10일 전까지를 참고 범위로 표시한다. 가임기 범위는 처음 5일을 추가로 포함한다. 실제 배란 여부를 확인하거나 피임에 사용할 수 없다. 직전 기록 사용과 범위 산식은 앱의 표시 정책이며 임상적으로 검증된 예측 모델이 아니다.

공유 보류 중에는 cycle_sharing의 held_shortest, held_longest에 당시 범위 계산에 쓰인 일수를 유지한다. 실제 기록을 수정해도 보류가 끝나기 전에는 상대방에게 새 범위를 보내지 않는다. 각 범위의 공개 여부는 해당 항목의 기존 공유 권한을 따른다.
