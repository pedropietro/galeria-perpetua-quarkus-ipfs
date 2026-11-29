#!/bin/bash
# The Floci 2.5.0 image has bash and cat, not grep.
exec 3<>/dev/tcp/127.0.0.1/4566 || exit 1
printf 'GET /_floci/init HTTP/1.0\r\nHost: localhost\r\n\r\n' >&3
response=$(cat <&3)
[[ $response == *'"ready":true'* ]]
