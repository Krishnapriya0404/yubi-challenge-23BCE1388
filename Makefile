.PHONY: run build test bench clean
run:    ; sh scripts/run.sh
build:  ; sh scripts/build.sh
test:   build ; java -cp out/main:out/test com.yubi.bond.TestRunner
bench:  build ; java -cp out/main com.yubi.bond.Main bench 200000
clean:  ; rm -rf out
