FROM eclipse-temurin:17-alpine

RUN apk add --no-cache \
  bash \
  ca-certificates \
  curl \
  git \
  make

ARG SBT_VERSION=1.8.2

RUN curl -fsL https://github.com/sbt/sbt/releases/download/v${SBT_VERSION}/sbt-${SBT_VERSION}.tgz | tar xfz - -C /opt && \
  ln -s /opt/sbt/bin/sbt /usr/local/bin/sbt

# Warm up the image by downloading project dependencies
WORKDIR /tmp/microc

COPY / .

RUN sbt update

WORKDIR /
RUN rm -fr /tmp/microc
