@echo off
setlocal enabledelayedexpansion

echo =======================================================
echo Building Astra Native C++ Engine (astra_engine.dll)
echo =======================================================

set "PROJECT_DIR=%~dp0"
set "CPP_DIR=%PROJECT_DIR%cpp"
set "OUT_DLL=%PROJECT_DIR%astra_engine.dll"
set "CLANG_BIN=%PROJECT_DIR%build\bin\clang++.exe"

:: Find JAVA_HOME
if not defined JAVA_HOME (
    if exist "C:\Program Files\Java\jdk-25.0.4" (
        set "JAVA_HOME=C:\Program Files\Java\jdk-25.0.4"
    ) else if exist "C:\Program Files\Java\jdk-21" (
        set "JAVA_HOME=C:\Program Files\Java\jdk-21"
    ) else if exist "C:\Program Files\Java\jdk-17" (
        set "JAVA_HOME=C:\Program Files\Java\jdk-17"
    ) else (
        echo [ERROR] JAVA_HOME is not set and default JDK directory not found.
        exit /b 1
    )
)

echo Using JAVA_HOME: %JAVA_HOME%

:: Create output directories if needed
if not exist "%PROJECT_DIR%target" mkdir "%PROJECT_DIR%target"

:: Option 1: Use project's bundled LLVM/Clang compiler if present
if exist "%CLANG_BIN%" (
    echo [INFO] Found LLVM/Clang in build\bin: %CLANG_BIN%
    echo Compiling %OUT_DLL% using Clang++...

    "%CLANG_BIN%" -O3 -shared -std=c++17 ^
        -I"%CPP_DIR%\include" ^
        -I"%JAVA_HOME%\include" ^
        -I"%JAVA_HOME%\include\win32" ^
        "%CPP_DIR%\src\Generators.cpp" ^
        "%CPP_DIR%\src\FormulaEngine.cpp" ^
        "%CPP_DIR%\src\DspStatistics.cpp" ^
        "%CPP_DIR%\src\AstraJniBridge.cpp" ^
        -o "%OUT_DLL%"

    if !ERRORLEVEL! EQU 0 (
        goto compilation_success
    ) else (
        echo [WARNING] Clang compilation failed, trying MSVC fallback...
    )
)

:: Option 2: Fallback to MSVC cl.exe
if not defined VCVARS_INITIALIZED (
    if exist "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvars64.bat" (
        call "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvars64.bat"
        set VCVARS_INITIALIZED=1
    ) else (
        echo [ERROR] Neither working Clang++ nor Visual Studio 2022 vcvars64.bat was available.
        exit /b 1
    )
)

cl.exe /nologo /O2 /EHsc /std:c++17 /LD ^
    /I"%CPP_DIR%\include" ^
    /I"%JAVA_HOME%\include" ^
    /I"%JAVA_HOME%\include\win32" ^
    "%CPP_DIR%\src\Generators.cpp" ^
    "%CPP_DIR%\src\FormulaEngine.cpp" ^
    "%CPP_DIR%\src\DspStatistics.cpp" ^
    "%CPP_DIR%\src\AstraJniBridge.cpp" ^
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

echo [SUCCESS] Native DLL staged to resources.
exit /b 0
