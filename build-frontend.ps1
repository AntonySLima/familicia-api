# Compila o front-end React e copia o bundle estatico para src/main/resources/static/ do Spring Boot.
# Se o Node/npm nao estiver instalado localmente, utiliza automaticamente o Docker (node:22-alpine).

$ErrorActionPreference = "Stop"
$buildDir = "$env:LOCALAPPDATA\familicia-build"

if (Test-Path "$buildDir\node-v22.14.0-win-x64") {
    $env:PATH = "$buildDir\node-v22.14.0-win-x64;$env:PATH"
}

if (Get-Command npm -ErrorAction SilentlyContinue) {
    New-Item -ItemType Directory -Force -Path "$buildDir\frontend" | Out-Null

    Write-Host "==> Sincronizando arquivos de frontend/ para $buildDir\frontend..." -ForegroundColor Cyan
    Remove-Item -Path "$buildDir\frontend\src" -Recurse -Force -ErrorAction SilentlyContinue
    Copy-Item -Path "frontend\package.json","frontend\tsconfig.json","frontend\vite.config.ts","frontend\tailwind.config.js","frontend\postcss.config.js","frontend\index.html" -Destination "$buildDir\frontend\" -Force
    Copy-Item -Path "frontend\src" -Destination "$buildDir\frontend\src" -Recurse -Force

    Push-Location "$buildDir\frontend"
    if (-not (Test-Path "node_modules")) {
        Write-Host "==> Instalando dependencias npm..." -ForegroundColor Cyan
        npm install --no-audit --no-fund
    }
    Write-Host "==> Executando tsc -b && vite build..." -ForegroundColor Cyan
    npm run build
    Pop-Location

    Write-Host "==> Copiando dist/ para src/main/resources/static/..." -ForegroundColor Green
    Remove-Item -Path "src\main\resources\static\*" -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path "src\main\resources\static" | Out-Null
    Copy-Item -Path "$buildDir\frontend\dist\*" -Destination "src\main\resources\static\" -Recurse -Force
    Write-Host "==> Front-end atualizado com sucesso em src/main/resources/static/!" -ForegroundColor Green
} else {
    Write-Host "==> Compilando front-end via Docker (estagio frontend-build do Dockerfile)..." -ForegroundColor Cyan
    docker build --target frontend-build -t familicia-frontend-build .
    if ($LASTEXITCODE -ne 0) {
        Write-Host "==> Falha no build do front-end via Docker. Pasta static/ preservada." -ForegroundColor Red
        exit 1
    }
    $cid = docker create familicia-frontend-build
    Remove-Item -Path "src\main\resources\static\*" -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path "src\main\resources\static" | Out-Null
    docker cp "${cid}:/frontend/dist/." "src/main/resources/static/"
    docker rm $cid | Out-Null
    Write-Host "==> Front-end atualizado com sucesso em src/main/resources/static/!" -ForegroundColor Green
}
