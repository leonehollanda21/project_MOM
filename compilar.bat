@echo off
:: ============================================================
::  Compilar todos os arquivos Java do Projeto MOM
::  Instituto Federal do Ceará — Programação Paralela e Distribuída
:: ============================================================

echo.
echo  Compilando Projeto MOM...
echo  ============================================================

if not exist "bin" mkdir bin

javac -encoding UTF-8 -d bin src\Broker.java src\Sensor.java src\Cliente.java

if %errorlevel% == 0 (
    echo.
    echo  [OK] Compilacao concluida com sucesso!
    echo  Arquivos .class gerados em: bin\
    echo.
    echo  Para executar:
    echo    broker.bat     - Inicia o Broker
    echo    sensor.bat     - Inicia um Sensor
    echo    cliente.bat    - Inicia um Cliente
) else (
    echo.
    echo  [ERRO] Falha na compilacao. Verifique o JDK instalado.
)

echo.
pause
