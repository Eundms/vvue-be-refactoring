# 🤍쀼 : 보다 나은 우리를 위해🤍 : 백엔드 v2

> 부부일정추억애플리케이션 리팩토링   
> 기존 : https://github.com/VVUE-EXcITing/VVUE-BE

## New Features

- 장소별 추억 조회 기능 : 마이 탭에서 확인 가능

## Changes

- 회원 가입에서 정보 입력까지의 로직 변경
- 전체적으로 불필요한/비효율적인 조회 개선

## API Docs (Swagger)

`/back/api/swagger-ui/index.html`

## Run Projects

### 1. 로컬 DB 설정과 실행

백엔드 루트에서 처음 설정할 때 `cp -n .env.example .env`로 파일을 준비하고, `LOCAL_DATABASE_PASSWORD`와 `LOCAL_DATABASE_ROOT_PASSWORD`에 각각 다른 임의 값을 입력합니다. 앱은 `vvue_app`으로 연결합니다. 기존 MySQL 데이터 볼륨을 사용한다면 그 DB에 등록된 계정과 비밀번호를 사용하세요. Compose 초기화 변수는 새 DB에만 적용됩니다.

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
LOCAL_JWT_SECRET=;  
LOCAL_REDIS_HOST=localhost;  
LOCAL_REDIS_PASSWORD=;  
LOCAL_REDIS_PORT=6379;  

3. 배포     
PROD_DATABASE_PASSWORD=;  
PROD_DATABASE_URL=;  
PROD_DATABASE_USERNAME=;  
PROD_JWT_SECRET=;  
PROD_REDIS_HOST=;  
PROD_REDIS_PASSWORD=;  
PROD_REDIS_PORT=;  
```

### 3. 실행

## Refactored By

- EunjeongPark(Eundms)