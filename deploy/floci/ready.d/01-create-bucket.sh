#!/bin/bash
# Floci 2.5.0 (not the -compat image) has no AWS CLI and no curl.
# CreateBucket is a PUT of the bucket name. This build accepts it without a signature.
set -eu
exec 3<>/dev/tcp/127.0.0.1/4566
printf 'PUT /acervo HTTP/1.1\r\nHost: localhost:4566\r\nContent-Length: 0\r\nConnection: close\r\n\r\n' >&3
status=$(head -n 1 <&3 || true)
echo "create bucket acervo: ${status}"
case "$status" in
  HTTP/1.[01]\ 200*|HTTP/1.[01]\ 409*) exit 0 ;;
  *) echo "unexpected bucket response: ${status}" >&2; exit 1 ;;
esac
