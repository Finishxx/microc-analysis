FROM mcr.microsoft.com/devcontainers/base:ubuntu-24.04

RUN DEBIAN_FRONTEND=noninteractive apt-get update \
  && apt-get upgrade -y -qq \
  && apt-get install -y \
    git-delta

ENV MISE_DATA_DIR="/mise"
ENV MISE_CONFIG_DIR="/mise"
ENV MISE_CACHE_DIR="/mise/cache"
ENV MISE_INSTALL_PATH="/usr/local/bin/mise"
ENV PATH="/mise/shims:$PATH"

COPY .tool-versions /
RUN RUST_BACKTRACE=1 curl https://mise.run | sh \
# java has to be installed before scala
  && mise install java \
  && mise install
