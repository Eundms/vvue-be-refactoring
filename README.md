# 🤍쀼 : 보다 나은 우리를 위해🤍 : 백엔드 v2

> 부부일정추억애플리케이션 리팩토링   
> 기존 : https://github.com/VVUE-EXcITing/VVUE-BE

## 배포

`master`에 푸시하면 GitHub Actions에서 Gradle 빌드만 실행한다. API 회귀 테스트와 서울 운영 배포는 Jenkins에서 진행하고 Argo CD가 변경 사항을 적용한다.

## New Features

- 장소별 추억 조회 기능 : 마이 탭에서 확인 가능

## Changes

- 회원 가입에서 정보 입력까지의 로직 변경
- 전체적으로 불필요한/비효율적인 조회 개선

## 백엔드 기능 설계

- [시즌 이벤트와 예약 개봉 편지](docs/seasonal-events.md) — 캠페인·회차·편지 모델, 공개 시각, 접근 권한과 검증 사례

## API Docs (Swagger)

`/back/api/swagger-ui/index.html`

## Run Projects

### 1. 로컬 DB 설정과 실행

백엔드 루트에서 처음 설정할 때 `cp -n .env.example .env`로 파일을 준비하고, `LOCAL_DATABASE_PASSWORD`와 `LOCAL_DATABASE_ROOT_PASSWORD`에 각각 다른 임의 값을 입력합니다. 앱은 `vvue_app`으로 연결합니다. 기존 MySQL 데이터 볼륨을 사용한다면 그 DB에 등록된 계정과 비밀번호를 사용하세요. Compose 초기화 변수는 새 DB에만 적용됩니다.

Redis 비밀번호와 테스트용 비밀번호는 `.env.example`에 있는 이름으로 각각 설정하세요. `LOCAL_JWT_KEY`는 `openssl rand -base64 32`로 만든 값을 사용합니다. K3s는 기존 Secret의 `VVUE_JWT_KEY`를 사용합니다.

사설 Nexus 인증이 필요하면 `NEXUS_USERNAME`, `NEXUS_PASSWORD`를 셸 또는 CI 자격 증명으로 주입하거나 개인 `~/.gradle/gradle.properties`에 설정하세요.

같은 디렉터리에서 `docker compose up -d`로 실행합니다. Spring의 `local` 프로필도 이 디렉터리의 `.env`를 읽습니다.

- MySql 8.0
- Redis : latest

### 2. Environment Variables 설정

```
1. 공통  
AWS_IAM_ACCESSKEY=;  
AWS_IAM_SECRETKEY=;  
KEYCLOAK_ISSUER=http://localhost:18080/identity/realms/vvue
KEYCLOAK_JWKS=http://localhost:18080/identity/realms/vvue/protocol/openid-connect/certs

2. 로컬  
1) -Dspring.profiles.active=local 설정  
2)   
LOCAL_GOOGLE_REDIRECT_URL=http://localhost:3000;  
LOCAL_KAKAO_REDIRECT_URL=http://localhost:3000;  
LOCAL_JWT_KEY=;
LOCAL_REDIS_HOST=localhost;  
LOCAL_REDIS_PASSWORD=;
LOCAL_REDIS_PORT=6379;  

3. 배포     
PROD_DATABASE_PASSWORD=;  
PROD_DATABASE_URL=;  
PROD_DATABASE_USERNAME=;  
VVUE_JWT_KEY=;
PROD_REDIS_HOST=;  
PROD_REDIS_PASSWORD=;  
PROD_REDIS_PORT=;  
```

### 3. 실행

## Refactored By

- EunjeongPark(Eundms)
## 공통 HTTP 로깅 선택 빌드

기본 빌드에는 비공개 라이브러리가 필요하지 않습니다. 공통 로깅을 포함하려면 GitHub Packages 읽기 권한이 있는 계정의 사용자명과 토큰을 환경 변수 `GPR_USER`, `GPR_TOKEN` 또는 사용자 Gradle 속성 `gpr.user`, `gpr.key`로 제공합니다. 저장소에는 인증 정보를 기록하지 않습니다.

```sh
./gradlew -PvvueLogging=true bootJar
```

신뢰하는 CI 빌드에서는 `ORG_GRADLE_PROJECT_vvueLogging=true`로 같은 옵션을 설정할 수 있습니다. 외부 PR에는 자격 증명을 제공하지 않습니다. 실행 환경에는 패키지 토큰이 필요하지 않습니다. 런타임에 필터를 끄려면 `VVUE_LOGGING_ENABLED=false`를 설정합니다.
