# Run locally on the repository owner's Windows PC. Never run in public CI.
$ErrorActionPreference = 'Stop'
$repo = 'moyassin1000/VideoGrab-Android'
$dir = Join-Path $env:USERPROFILE 'VideoGrab-signing-private'
$key = Join-Path $dir 'videograb.p12'
$alias = 'videograb'
function Check-Native($message) { if ($LASTEXITCODE -ne 0) { throw $message } }
function Set-Secret([string]$name,[string]$value) {
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = (Get-Command gh -CommandType Application).Source
    $info.Arguments = "secret set $name --repo $repo"
    $info.UseShellExecute = $false
    $info.RedirectStandardInput = $true
    $proc = [System.Diagnostics.Process]::Start($info)
    $proc.StandardInput.Write($value)
    $proc.StandardInput.Close()
    $proc.WaitForExit()
    if ($proc.ExitCode -ne 0) { throw "Could not set $name" }
    $proc.Dispose()
}
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw 'Install GitHub CLI from https://cli.github.com/ and run gh auth login first.' }
if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) { throw 'Install JDK 17 or newer and put keytool on PATH first.' }
$login = (& gh api user --jq '.login')
Check-Native 'GitHub login failed. Run gh auth login.'
if ($login.Trim() -ne 'moyassin1000') { throw "Wrong GitHub account: $login. Use gh auth switch --user moyassin1000." }
$vars = & gh variable list --repo $repo --json name,value
Check-Native 'Cannot read repository variables'
$remote = @($vars | ConvertFrom-Json | Where-Object { $_.name -eq 'VG_CERT_SHA256' })
$secretsJson = & gh secret list --repo $repo --json name
Check-Native 'Cannot read repository secrets'
$existing = @($secretsJson | ConvertFrom-Json | Where-Object { $_.name -in @('VG_KEYSTORE_B64','VG_STORE_PASSWORD','VG_KEY_ALIAS','VG_KEY_PASSWORD') })
if ($remote.Count -eq 0 -and $existing.Count -gt 0) { throw 'Existing signing secrets without a pinned certificate. Do not replace them; recover the original keystore first.' }
if ($remote.Count -gt 0 -and -not (Test-Path -LiteralPath $key)) { throw "A permanent key already exists on GitHub. Restore the original keystore to $key. Do not create another key." }
New-Item -ItemType Directory -Force -Path $dir | Out-Null
Write-Host "Private keystore: $key"
$secure = Read-Host 'Enter a strong keystore password (at least 16 characters). Keep it in your password manager' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $pass = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    if ($pass.Length -lt 16) { throw 'Password must contain at least 16 characters.' }
    $env:VG_LOCAL_KEY_PASSWORD = $pass
    if (-not (Test-Path -LiteralPath $key)) {
        & keytool -genkeypair -storetype PKCS12 -keystore $key -alias $alias -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=VideoGrab, O=VideoGrab' -storepass:env VG_LOCAL_KEY_PASSWORD -keypass:env VG_LOCAL_KEY_PASSWORD
        Check-Native 'Keystore generation failed'
    }
    $cert = Join-Path $dir 'certificate.der'
    & keytool -exportcert -storetype PKCS12 -keystore $key -alias $alias -storepass:env VG_LOCAL_KEY_PASSWORD -file $cert
    Check-Native 'Wrong password, alias, or inaccessible keystore'
    $fingerprint = (Get-FileHash -Algorithm SHA256 -LiteralPath $cert).Hash.ToLowerInvariant()
    if ($remote.Count -gt 0 -and $remote[0].value.ToLowerInvariant() -ne $fingerprint) { throw 'Local key does not match the pinned certificate. Nothing uploaded.' }
    Write-Host "SHA-256 certificate fingerprint: $fingerprint"
    Write-Host 'Back up the private .p12 file securely and save its password separately. Never upload it to a public repository.'
    $confirm = Read-Host 'Type YES after you have made a secure backup to configure GitHub signing'
    if ($confirm -cne 'YES') { throw 'Stopped before updating GitHub. Local key is preserved.' }
    if ($remote.Count -eq 0) {
        & gh variable set VG_CERT_SHA256 --body $fingerprint --repo $repo
        Check-Native 'Could not pin fingerprint'
    }
    Set-Secret 'VG_KEYSTORE_B64' ([Convert]::ToBase64String([IO.File]::ReadAllBytes($key)))
    Set-Secret 'VG_STORE_PASSWORD' $pass
    Set-Secret 'VG_KEY_ALIAS' $alias
    Set-Secret 'VG_KEY_PASSWORD' $pass
    Write-Host 'Permanent signing configured. Starting Android build...'
    & gh workflow run build.yml --ref main --repo $repo
    Check-Native 'Signing configured, but automatic workflow dispatch failed. Start Android build manually.'
    Write-Host 'Open https://github.com/moyassin1000/VideoGrab-Android/actions to check the build.'
} finally {
    Remove-Item Env:VG_LOCAL_KEY_PASSWORD -ErrorAction SilentlyContinue
    $pass = $null
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    $secure.Dispose()
}
