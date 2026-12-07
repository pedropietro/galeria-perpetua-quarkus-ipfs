#Requires -Version 5.1
# Upload one file and check the catalog record, IPFS, S3, and the optional Kubo pin.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http

function Invoke-RoundtripRequest {
    param(
        [System.Net.Http.HttpClient] $Client,
        [string] $Uri,
        [string] $Method = 'GET',
        [System.Net.Http.HttpContent] $Content,
        [int] $ExpectedStatus
    )

    $request = [System.Net.Http.HttpRequestMessage]::new([System.Net.Http.HttpMethod]::new($Method), $Uri)
    $request.Content = $Content
    try {
        $response = $Client.SendAsync($request).GetAwaiter().GetResult()
        try {
            $status = [int] $response.StatusCode
            if (-not $response.IsSuccessStatusCode -or ($ExpectedStatus -and $status -ne $ExpectedStatus)) {
                throw "$Method $Uri returned HTTP $status."
            }

            [pscustomobject] @{
                Status = $status
                Body = $response.Content.ReadAsByteArrayAsync().GetAwaiter().GetResult()
            }
        } finally {
            $response.Dispose()
        }
    } finally {
        $request.Dispose()
    }
}

function Assert-RoundtripBytes {
    param(
        [byte[]] $Actual,
        [byte[]] $Expected,
        [string] $Source
    )

    if ([Convert]::ToBase64String($Actual) -cne [Convert]::ToBase64String($Expected)) {
        throw "$Source did not return the uploaded bytes."
    }
}

$baseUrl = if ($env:BASE) { $env:BASE.TrimEnd('/') } else { 'http://127.0.0.1:8080' }
$s3Url = if ($env:S3) { $env:S3.TrimEnd('/') } else { 'http://127.0.0.1:4566' }
$kuboUrl = if ($env:KUBO) { $env:KUBO.TrimEnd('/') } else { 'http://127.0.0.1:5001' }
$bucket = if ($env:BUCKET) { $env:BUCKET } else { 'acervo' }

$utf8 = [System.Text.Encoding]::UTF8
$timestamp = [DateTime]::UtcNow.ToString("yyyy-MM-ddTHH:mm:ss'Z'", [System.Globalization.CultureInfo]::InvariantCulture)
$payload = $utf8.GetBytes("acervo-cid roundtrip $timestamp`n")

$client = [System.Net.Http.HttpClient]::new()
try {
    $form = [System.Net.Http.MultipartFormDataContent]::new()
    $file = [System.Net.Http.ByteArrayContent]::new($payload)
    $file.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::new('text/plain')
    $form.Add($file, 'file', 'roundtrip.txt')
    $form.Add([System.Net.Http.StringContent]::new('Roundtrip'), 'name')

    Write-Output "POST $baseUrl/api/media"
    $upload = Invoke-RoundtripRequest -Client $client -Method POST -Uri "$baseUrl/api/media" -Content $form
    $uploadJson = $utf8.GetString($upload.Body)
    Write-Output $uploadJson
    $record = ($uploadJson | ConvertFrom-Json).item
    $cid = $record.cid
    $kuboCid = $record.kuboCid
    if ([string]::IsNullOrWhiteSpace($cid)) {
        throw 'The upload response did not include a CID.'
    }

    Write-Output "identity cid: $cid"
    if ($kuboCid) {
        Write-Output "kubo cid: $kuboCid"
    } else {
        Write-Output 'kubo cid: <none>'
    }

    $cidPath = [Uri]::EscapeDataString($cid)
    $mediaUrl = "$baseUrl/api/media/$cidPath"
    $null = Invoke-RoundtripRequest -Client $client -Uri $mediaUrl
    foreach ($route in @('content', 'ipfs')) {
        $download = Invoke-RoundtripRequest -Client $client -Uri "$mediaUrl/$route"
        Assert-RoundtripBytes -Actual $download.Body -Expected $payload -Source "$mediaUrl/$route"
    }

    $null = Invoke-RoundtripRequest -Client $client -Uri "$mediaUrl/thumbnail"
    $verification = Invoke-RoundtripRequest -Client $client -Method POST -Uri "$mediaUrl/verify"
    $report = $utf8.GetString($verification.Body) | ConvertFrom-Json
    if ($report.intact -isnot [bool] -or -not $report.intact) {
        throw 'The verification response did not report intact: true.'
    }

    $bucketUrl = "$s3Url/$([Uri]::EscapeDataString($bucket))"
    $original = Invoke-RoundtripRequest -Client $client -Uri "$bucketUrl/originals/$cidPath" -ExpectedStatus 200
    Write-Output "s3 original HTTP $($original.Status)"
    Assert-RoundtripBytes -Actual $original.Body -Expected $payload -Source 'S3 original'
    $thumbnail = Invoke-RoundtripRequest -Client $client -Uri "$bucketUrl/thumbs/$cidPath.jpg" -ExpectedStatus 200
    Write-Output "s3 thumb HTTP $($thumbnail.Status)"

    if ($kuboCid) {
        $pinArg = [Uri]::EscapeDataString($kuboCid)
        $pinResponse = Invoke-RoundtripRequest -Client $client -Method POST -Uri "$kuboUrl/api/v0/pin/ls?arg=$pinArg&type=all"
        $pins = $utf8.GetString($pinResponse.Body) | ConvertFrom-Json
        if ($pins.Keys.PSObject.Properties.Name -cnotcontains $kuboCid) {
            throw "Kubo pin/ls did not include $kuboCid."
        }
        Write-Output 'kubo pin/ls ok'
    }

    Write-Output 'roundtrip ok'
} finally {
    $client.Dispose()
}
