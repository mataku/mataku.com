.PHONY: generate dev deploy new feed build-worker serve clean

generate:
	./gradlew :generator:run --no-daemon

dev:
	DEV=1 ./gradlew :generator:run -q

new:
	@if [ -z "$(filter-out $@,$(MAKECMDGOALS))" ]; then \
		echo "Usage: make new <article-name>"; \
		echo "Example: make new my-new-article"; \
		exit 1; \
	fi
	./gradlew :generator:new --args="$(filter-out $@,$(MAKECMDGOALS))" --no-daemon -q

%:
	@:

build-worker:
	./gradlew :worker:compileProductionExecutableKotlinWasmJsOptimize --no-daemon

serve: build-worker dev
	npx cf build
	npx vite preview

clean:
	rm -rf output

deploy: build-worker generate
	npx cf deploy
