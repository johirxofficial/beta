$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$target = Join-Path $root 'bin\mpv'
$exe = Join-Path $target 'mpv.exe'

if (Test-Path $exe) {
    Write-Host "mpv is already available at $exe"
    exit 0
}

$headers = @{
    'User-Agent' = 'beta-desktop-mpv-fetch'
    'Accept' = 'application/vnd.github+json'
}

# CI passes a token so the GitHub API lookup does not hit the anonymous rate limit.
$token = $env:GITHUB_TOKEN
if (-not $token) { $token = $env:GH_TOKEN }
if ($token) {
    $headers['Authorization'] = "Bearer $token"
}

Write-Host 'Looking up the latest Windows mpv build...'
$release = Invoke-RestMethod -Uri 'https://api.github.com/repos/shinchiro/mpv-winbuild-cmake/releases/latest' -Headers $headers
$asset = $release.assets |
    Where-Object { $_.name -match '^mpv-x86_64-.*\.7z$' -and $_.name -notmatch '(v3|dev|arm64|aarch64)' } |
    Select-Object -First 1

if (-not $asset) {
    throw 'Could not find a Windows x86_64 mpv archive in the latest release.'
}

$temp = Join-Path $env:TEMP ('beta-mpv-' + [Guid]::NewGuid().ToString('N'))
$archive = Join-Path $temp 'mpv.7z'
New-Item -ItemType Directory -Force -Path $temp | Out-Null

try {
    Write-Host "Downloading $($asset.name)..."
    Invoke-WebRequest -UseBasicParsing -Uri $asset.browser_download_url -OutFile $archive -Headers $headers

    $seven = Get-Command 7z -ErrorAction SilentlyContinue
    if ($seven) {
        $sevenPath = $seven.Source
    } else {
        $candidates = @()
        if ($env:ProgramFiles) {
            $candidates += Join-Path $env:ProgramFiles '7-Zip\7z.exe'
        }
        if (${env:ProgramFiles(x86)}) {
            $candidates += Join-Path ${env:ProgramFiles(x86)} '7-Zip\7z.exe'
        }
        $sevenPath = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
    }

    $extract = Join-Path $temp 'extract'
    New-Item -ItemType Directory -Force -Path $extract | Out-Null

    if ($sevenPath) {
        & $sevenPath x $archive "-o$extract" -y | Out-Null
    } else {
        $tar = Get-Command tar -ErrorAction SilentlyContinue
        if (-not $tar) {
            throw '7-Zip is required to extract mpv. Install 7-Zip or make 7z available in PATH.'
        }
        & $tar.Source -xf $archive -C $extract
        if ($LASTEXITCODE -ne 0) {
            throw 'Could not extract the mpv archive. Install 7-Zip and try again.'
        }
    }

    $found = Get-ChildItem -Path $extract -Recurse -Filter mpv.exe | Select-Object -First 1
    if (-not $found) {
        throw 'The downloaded mpv archive did not contain mpv.exe.'
    }

    New-Item -ItemType Directory -Force -Path $target | Out-Null
    Copy-Item (Join-Path $found.DirectoryName '*') $target -Recurse -Force

    if (-not (Test-Path $exe)) {
        throw 'mpv.exe was not copied to desktop/bin/mpv.'
    }

    Write-Host "mpv installed at $exe"
} finally {
    Remove-Item $temp -Recurse -Force -ErrorAction SilentlyContinue
}
