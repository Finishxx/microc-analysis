.PHONY: all
all: assembly

.PHONY: build
build: assembly

.PHONY: assembly
assembly:
	sbt assembly

.PHONY: test
test:
	sbt test

.PHONY: itest
itest: assembly
	../tests/test.sh --uc uc --suite all

.PHONY: docker
docker:
	sbt docker
	docker push fikovnik/microc

.PHONY: docker-build
docker-build:
	docker build -t fikovnik/microc-build -f project/microc-build-image/Dockerfile .
	docker push fikovnik/microc-build
