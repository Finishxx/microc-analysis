ARG BASE_IMAGE=ubuntu-24.04

FROM mcr.microsoft.com/devcontainers/base:$BASE_IMAGE

RUN apt update -y \
  && apt install -y \
      build-essential \
      bear \
      cmake \
      gdb \
      ninja-build \
      rr

