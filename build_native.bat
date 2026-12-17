@echo off
setlocal enabledelayedexpansion

echo =======================================================
echo Building Astra Native C++ Engine (astra_engine.dll)
echo =======================================================

set "PROJECT_DIR=%~dp0"
if exist "%PROJECT_DIR%src\main\cpp" (
    set "CPP_DIR=%PROJECT_DIR%src\main\cpp"
) else if exist "%PROJECT_DIR%src\cpp" (
    set "CPP_DIR=%PROJECT_DIR%src\cpp"
) else (
    set "CPP_DIR=%PROJECT_DIR%cpp"
)
set "OUT_DLL=%PROJECT_DIR%astra_engine.dll"

:: Find JAVA_HOME dynamically from environment, PATH (javac.exe), or installed JDK directories
if not defined JAVA_HOME (
    for /f "delims=" %%J in ('where javac 2^>nul') do (
        if not defined JAVA_HOME (
            for %%D in ("%%~dpJ..") do (
                if exist "%%~fD\include\jni.h" set "JAVA_HOME=%%~fD"
            )
        )
    )
)
if not defined JAVA_HOME (
    for /f "delims=" %%K in ('dir /b /ad /o-n "C:\Program Files\Java\jdk*" 2^>nul') do (
        if not defined JAVA_HOME (
            if exist "C:\Program Files\Java\%%K\include\jni.h" set "JAVA_HOME=C:\Program Files\Java\%%K"
        )
    )
)
if not defined JAVA_HOME (
    echo [ERROR] JAVA_HOME is not set and no JDK with include\jni.h was found.
    exit /b 1
)

echo Using JAVA_HOME: %JAVA_HOME%

:: Create output directories if needed
if not exist "%PROJECT_DIR%target" mkdir "%PROJECT_DIR%target"

:: Check whether sources are directly in CPP_DIR or under a nested src folder
if exist "%CPP_DIR%\Generators.cpp" (
    set "CPP_SRC_DIR=%CPP_DIR%"
) else (
    set "CPP_SRC_DIR=%CPP_DIR%\src"
)

:: Option 1: Use project's Clang++ compiler if present
set "CLANG_BIN="
if exist "%CPP_DIR%\bin\clang++.exe" (
    set "CLANG_BIN=%CPP_DIR%\bin\clang++.exe"
) else if exist "%PROJECT_DIR%build\bin\clang++.exe" (
    set "CLANG_BIN=%PROJECT_DIR%build\bin\clang++.exe"
)

if defined CLANG_BIN (
    echo [INFO] Found Clang++: !CLANG_BIN!
    echo Compiling %OUT_DLL% using Clang++...
    "!CLANG_BIN!" -O3 -shared -std=c++17 ^
        -I"%CPP_DIR%\include" ^
        -I"%JAVA_HOME%\include" ^
        -I"%JAVA_HOME%\include\win32" ^
        "%CPP_SRC_DIR%\Generators.cpp" ^
        "%CPP_SRC_DIR%\FormulaEngine.cpp" ^
        "%CPP_SRC_DIR%\DspStatistics.cpp" ^
        "%CPP_SRC_DIR%\AdcDacEngine.cpp" ^
        "%CPP_SRC_DIR%\AstraJniBridge.cpp" ^
        -o "%OUT_DLL%"
    if !ERRORLEVEL! EQU 0 (
        goto compilation_success
    ) else (
        echo [WARNING] Clang compilation failed, falling back to MSVC cl.exe...
    )
)

:: Option 2: Fallback to MSVC cl.exe
where cl.exe >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    if exist "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvars64.bat" (
        call "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvars64.bat"
    ) else if exist "C:\Program Files\Microsoft Visual Studio\2022\Professional\VC\Auxiliary\Build\vcvars64.bat" (
        call "C:\Program Files\Microsoft Visual Studio\2022\Professional\VC\Auxiliary\Build\vcvars64.bat"
    ) else if exist "C:\Program Files\Microsoft Visual Studio\2022\Enterprise\VC\Auxiliary\Build\vcvars64.bat" (
        call "C:\Program Files\Microsoft Visual Studio\2022\Enterprise\VC\Auxiliary\Build\vcvars64.bat"
    ) else if exist "C:\Program Files (x86)\Microsoft Visual Studio\2022\BuildTools\VC\Auxiliary\Build\vcvars64.bat" (
        call "C:\Program Files (x86)\Microsoft Visual Studio\2022\BuildTools\VC\Auxiliary\Build\vcvars64.bat"
    ) else (
        echo [ERROR] Neither working Clang++ nor Visual Studio 2022 vcvars64.bat was available.
        exit /b 1
    )
)

echo Compiling %OUT_DLL% using MSVC cl.exe...
cl.exe /nologo /O2 /EHsc /std:c++17 /LD ^
    /I"%CPP_DIR%\include" ^
    /I"%JAVA_HOME%\include" ^
    /I"%JAVA_HOME%\include\win32" ^
    "%CPP_SRC_DIR%\Generators.cpp" ^
    "%CPP_SRC_DIR%\FormulaEngine.cpp" ^
    "%CPP_SRC_DIR%\DspStatistics.cpp" ^
    "%CPP_SRC_DIR%\AdcDacEngine.cpp" ^
    "%CPP_SRC_DIR%\AstraJniBridge.cpp" ^
    /Fe"%OUT_DLL%" ^
    /Fo"%PROJECT_DIR%target\\"

if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Compilation of astra_engine.dll failed!
    exit /b %ERRORLEVEL%
)

:compilation_success

echo [SUCCESS] astra_engine.dll built successfully at: %OUT_DLL%

:: Copy to resources folder for packaging
if not exist "%PROJECT_DIR%src\main\resources\native\win64" (
    mkdir "%PROJECT_DIR%src\main\resources\native\win64"
)
copy /Y "%OUT_DLL%" "%PROJECT_DIR%src\main\resources\native\win64\astra_engine.dll" >nul
if not exist "%PROJECT_DIR%build" mkdir "%PROJECT_DIR%build"
copy /Y "%OUT_DLL%" "%PROJECT_DIR%build\astra_engine.dll" >nul

echo [SUCCESS] Native DLL staged to resources and build folder.
exit /b 0
