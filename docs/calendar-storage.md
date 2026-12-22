# 달력 날짜 저장과 전환

계정별 cycle_setting의 revision으로 동시 편집을 검사한다. cycle_record의 키는 계정과 시작일이며 종료일은 진행 중에 비워 둔다. cycle_sharing은 공유를 끄면 삭제한다. 연결 ID와 동의를 매번 확인한다. 공유를 보류한 기간에는 이전 계산 기준을 유지한다.

자동 계산은 최근 시작일 사이 간격 6개와 종료된 기록의 길이 6개를 각각 반올림한다. 자료가 없으면 저장한 기준값을 쓴다. V26에 모드가 없으므로 28일과 5일은 항목별로 자동으로 전환하고 나머지는 직접 설정으로 유지한다. 표본 수와 변동 폭 기준은 앱의 표시 정책이다. [ASRM의 달력 추정법](https://www.asrm.org/practice-guidance/practice-committee-documents/optimizing-natural-fertility-a-committee-opinion-2021/)을 참고한 예상치로 피임 판단에 사용할 수 없다.

## 배포

단일 인스턴스 교체 시 새 서버가 V27 테이블을 만들고 원본을 사전 검사한다. private_cycle을 private_cycle_v26_pending으로 변경한 뒤 한 트랜잭션에서 이관하고 계정마다 다시 읽어 대조한다. 이때 구버전의 해당 API만 잠시 실패할 수 있다. 완료하면 private_cycle_v26_backup으로 바뀐다. 원본은 기존과 같은 접근 제한과 계정 삭제 연쇄 처리를 유지한다. 보관 종료 시 운영 백업 정책에 따라 별도로 폐기한다.

실패하면 현재 테이블명과 revision부터 확인한다. pending만 남은 경우 같은 버전으로 재시작해 검증을 재개한다. 원본과 백업이 동시에 있으면 자동 병합하지 않는다. 전환 후 새 기록이나 공유 철회가 발생할 수 있어 구버전 재배포나 백업 덮어쓰기를 금지하고 새 구조에서 수정한다. 진단 로그에 원문과 개인 식별자를 남기지 않는다.

## V28 내 달력 표시

cycle_setting의 display_enabled가 NULL이면 최초 설정 전이다. 이때만 같은 사용자와 연결에 속한 기존 기기 설정을 가져온다. 기존 값이 없으면 표시를 끈 상태로 시작한다. 명시적으로 끈 상태는 FALSE로 저장해 다른 기기의 옛 설정이 되살아나지 않게 한다. display_actual, display_periods, display_fertile, display_ovulation은 전체 표시를 꺼도 유지한다.

표시만 변경할 때는 PUT /cycle/display에서 본인과 연결, revision을 확인한 뒤 설정 행만 변경한다. 공유 또는 평균값도 바꾸면 PUT /cycle에서 한 트랜잭션으로 처리한다. 이전 앱에서 display를 생략하면 기존 값을 유지한다. 상대방에게는 이 값을 반환하지 않으며, 공유받은 날짜를 표시할지는 수신 기기에서 계속 정한다. API를 먼저 배포한다.
