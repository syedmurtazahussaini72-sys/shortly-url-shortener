@echo off
setlocal
if not exist backend\out mkdir backend\out
javac --add-modules jdk.httpserver -d backend\out backend\src\main\java\Main.java
if errorlevel 1 exit /b 1
java --add-modules jdk.httpserver -cp backend\out Main
