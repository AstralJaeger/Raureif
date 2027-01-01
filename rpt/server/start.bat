@echo off
rem Starts a server with the modpack "Raureif: Public Test". Before that, it takes the newest version of the pack. It needs Java 21.
rem Help: @address@
cd /d "%~dp0"

java -cp packwiz-installer.jar link.infra.packwiz.installer.Main -g -s server @address@pack.toml
if errorlevel 1 echo The update did not work. If there is an older version of the pack, the server starts with that.

rem The update brings this file, and another one if the pack needs another NeoForge.
set "installer="
for %%f in (neoforge-*-installer.jar) do set "installer=%%f"
if not defined installer (
  echo The pack is not here yet. Is Java 21 installed, and can the website be reached?
  pause
  exit /b 1
)
set "neoforge=%installer:neoforge-=%"
set "neoforge=%neoforge:-installer.jar=%"
set "folder=libraries\net\neoforged\neoforge\%neoforge%"
if not exist "%folder%\win_args.txt" java -jar "%installer%" --installServer

rem At the first start, Minecraft writes eula.txt and stops. Only you can agree to that.
java @user_jvm_args.txt "@%folder%\win_args.txt" nogui %*
pause
