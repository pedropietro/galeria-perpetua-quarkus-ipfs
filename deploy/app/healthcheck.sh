#!/bin/bash
# Quarkus pretty-prints /q/health, so the first status field may contain a space.
exec 3<>/dev/tcp/127.0.0.1/8080 || exit 1
printf 'GET /q/health/ready HTTP/1.0\r\nHost: localhost\r\n\r\n' >&3
response=$(cat <&3)
[[ $response =~ \"status\"[[:space:]]*:[[:space:]]*\"([A-Z]+)\" ]] || exit 1
[[ ${BASH_REMATCH[1]} == UP ]]
