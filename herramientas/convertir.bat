@echo off
setlocal
REM ==========================================================
REM  Mi Cine - Convierte videos a MP4 compatible con navegador
REM  - Video: se copia sin perder calidad (no se recodifica)
REM  - Audio: todas las pistas se pasan a AAC estereo
REM  - Subtitulos de texto incluidos en el MKV: se extraen a .srt
REM  Uso: copia este archivo en la carpeta de los videos y haz doble clic.
REM  Requiere ffmpeg:  winget install Gyan.FFmpeg
REM ==========================================================

REM Trabajar siempre en la carpeta donde esta este archivo
cd /d "%~dp0"
echo Carpeta: %CD%

ffmpeg -version >nul 2>&1
if errorlevel 1 (
  echo No encontre ffmpeg. Instalalo con:  winget install Gyan.FFmpeg
  echo Luego cierra y vuelve a abrir esta ventana.
  pause & exit /b
)

if not exist "convertidas" mkdir "convertidas"
if not exist "convertidas" (
  echo No pude crear la carpeta "convertidas" aqui.
  pause & exit /b
)

set /a TOTAL=0, BIEN=0, YA=0, MAL=0
for %%F in (*.mkv *.mp4 *.avi *.mov *.m4v) do (
  set "ENT=%%F"
  set "NOM=%%~nF"
  call :convertir
)

echo.
if %TOTAL%==0 (
  echo No encontre videos en esta carpeta. Pon convertir.bat junto a los videos.
  pause & exit /b
)
echo Videos: %TOTAL%   Convertidos: %BIEN%   Ya estaban: %YA%   Con error: %MAL%
echo Sube a Drive lo que quedo en la carpeta "convertidas".
pause
exit /b

:convertir
set /a TOTAL+=1
set "SAL=convertidas\%NOM%.mp4"
set "SUB=convertidas\%NOM%.srt"
set "TMPV=convertidas\_en_proceso.mp4"
if exist "%SAL%" (
  echo [ya existe] "%NOM%"
  set /a YA+=1
  exit /b
)
echo.
echo === Convirtiendo: "%ENT%" ===
ffmpeg -nostdin -hide_banner -loglevel error -stats -y -i "%ENT%" -map 0:v:0 -map 0:a? -c:v copy -c:a aac -b:a 192k -ac 2 -movflags +faststart "%TMPV%"
if not errorlevel 1 goto listo
echo   ! No se pudo copiar directo, recodificando con la GPU NVIDIA...
ffmpeg -nostdin -hide_banner -loglevel error -stats -y -i "%ENT%" -map 0:v:0 -map 0:a? -c:v h264_nvenc -preset p5 -cq 21 -pix_fmt yuv420p -c:a aac -b:a 192k -ac 2 -movflags +faststart "%TMPV%"
if not errorlevel 1 goto listo
echo   ! No se pudo convertir "%ENT%"
if exist "%TMPV%" del "%TMPV%"
set /a MAL+=1
exit /b

:listo
move /y "%TMPV%" "%SAL%" >nul
set /a BIEN+=1
REM Extrae la primera pista de subtitulos de texto, si existe
ffmpeg -nostdin -hide_banner -loglevel quiet -y -i "%ENT%" -map 0:s:0 "%SUB%" >nul 2>&1
if exist "%SUB%" for %%S in ("%SUB%") do if %%~zS==0 del "%SUB%"
exit /b
