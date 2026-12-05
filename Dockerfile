FROM eclipse-temurin:21.0.13.1_2-jre-alpine-3.23@sha256:ede6cb5d82663c549e1656c160d25c63c3607085ea5a78005af81a72e6f62d0e
COPY tools/images/requirements.txt /opt/vvue/image-requirements.txt
RUN apk add --no-cache python3 libstdc++ && apk add --no-cache --virtual .pip py3-pip \
    && python3 -m pip install --target=/opt/vvue --no-cache-dir --only-binary=:all: --require-hashes -r /opt/vvue/image-requirements.txt \
    && apk del .pip
COPY tools/images/sanitize.py /opt/vvue/sanitize.py
ARG IDLE_PROFILE
ARG JAR_FILE=build/libs/*.jar
ENV ENV_IDLE_PROFILE=$IDLE_PROFILE
COPY ${JAR_FILE} app.jar
RUN echo "$ENV_IDLE_PROFILE"
ENTRYPOINT ["java", "-Dspring.profiles.active=${ENV_IDLE_PROFILE}", "-jar","/app.jar"]