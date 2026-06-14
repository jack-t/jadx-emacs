#!/usr/bin/env bash

# ./test-dot-emacs is meant to 

exec emacs --init-directory test-dot-emacs/ \
      -L . \
      --eval '(require '"'"'jadx)' \
      --eval '(jadx-open "test/facebook-list.apk")'
