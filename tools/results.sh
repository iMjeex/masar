#!/bin/bash
# Waits for the build of the last commit and fetches what it left. usage: results.sh [branch] [folder]
b=${1:-ci-results}; d=${2:-/tmp/res}; sha=$(git rev-parse HEAD)
for i in $(seq 1 56); do git fetch -q origin +$b:refs/remotes/origin/$b 2>/dev/null; if git show origin/$b:RUN.txt 2>/dev/null | grep -q $sha; then rm -rf $d; mkdir -p $d; git archive origin/$b | tar x -C $d; ls $d/app-release-unsigned.apk.* > /dev/null 2>&1 && cat $d/app-release-unsigned.apk.* > $d/app-release-unsigned.apk && rm $d/app-release-unsigned.apk.*; cat $d/RUN.txt; exit 0; fi; sleep 10; done; echo "not yet"; exit 1
