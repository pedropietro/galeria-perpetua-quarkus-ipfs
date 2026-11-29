#!/bin/bash
# Upload one file against a running Acervo CID and check CID, S3, H2 (via the API) and the Kubo pin.
set -eu
BASE=${BASE:-http://127.0.0.1:8080}
S3=${S3:-http://127.0.0.1:4566}
KUBO=${KUBO:-http://127.0.0.1:5001}
BUCKET=${BUCKET:-acervo}

payload=$(mktemp)
trap 'rm -f "$payload"' EXIT
printf 'acervo-cid roundtrip %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" > "$payload"

echo "POST $BASE/api/media"
response=$(curl -fsS -F "file=@${payload};filename=roundtrip.txt;type=text/plain" -F "name=Roundtrip" "$BASE/api/media")
echo "$response"
cid=$(printf '%s' "$response" | sed -n 's/.*"cid":"\([^"]*\)".*/\1/p' | head -n 1)
kubo=$(printf '%s' "$response" | sed -n 's/.*"kuboCid":"\([^"]*\)".*/\1/p' | head -n 1)
test -n "$cid"
echo "identity cid: $cid"
echo "kubo cid: ${kubo:-<none>}"

curl -fsS "$BASE/api/media/$cid" >/dev/null
curl -fsS "$BASE/api/media/$cid/content" | cmp -s - "$payload"
curl -fsS "$BASE/api/media/$cid/ipfs" | cmp -s - "$payload"
curl -fsS -o /dev/null "$BASE/api/media/$cid/thumbnail"
curl -fsS -X POST "$BASE/api/media/$cid/verify" | grep -q '"intact":true'

code=$(curl -s -o /tmp/acervo-s3-object -w '%{http_code}' "$S3/$BUCKET/originals/$cid")
echo "s3 original HTTP $code"
test "$code" = "200"
cmp -s /tmp/acervo-s3-object "$payload"

thumb=$(curl -s -o /tmp/acervo-s3-thumb -w '%{http_code}' "$S3/$BUCKET/thumbs/$cid.jpg")
echo "s3 thumb HTTP $thumb"
test "$thumb" = "200"

if [ -n "$kubo" ]; then
  curl -fsS -X POST "$KUBO/api/v0/pin/ls?arg=${kubo}&type=all" | grep -q "$kubo"
  echo "kubo pin/ls ok"
fi

echo "roundtrip ok"
