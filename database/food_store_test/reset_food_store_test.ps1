<#
Rebuilds food_store_test from the main schema and seed scripts.

  (no switch)  Build the combined SQL and check it. Does NOT contact MySQL.
  -Execute     Also run it, as food_store_test_app. MySQL asks for the password.

The target is fixed. This is the only script allowed to contain DROP DATABASE.
#>
param([switch]$Execute, [string]$MySqlPath)

$ErrorActionPreference = 'Stop'
$mainName = '`food_store`'
$testName = '`food_store_test`'
$dbDir = Split-Path -Parent $PSScriptRoot
$utf8 = New-Object System.Text.UTF8Encoding($false)

function Read-Sql([string]$path) { [IO.File]::ReadAllText($path, $utf8) }

function Get-Retargeted([string]$relativePath, [int]$expected) {
    $text = Read-Sql (Join-Path $dbDir $relativePath)
    $found = [regex]::Matches($text, [regex]::Escape($mainName)).Count
    if ($found -ne $expected) { throw "$relativePath names $mainName $found times, expected $expected. Stopping." }
    $text.Replace($mainName, $testName)
}

$schema = Get-Retargeted 'food_store\01_schema.sql' 2
$seed   = Get-Retargeted 'food_store\02_seed.sql' 1
$dev    = Get-Retargeted 'food_store\dev\dev_accounts.sql' 1
$verify = Read-Sql (Join-Path $PSScriptRoot 'verify.sql')

# Rollback test: the same seed with a wrong expected count, so it fails at the
# very end. Every table must still be empty afterwards.
$goodCheck = '(SELECT COUNT(*) FROM products) <> 45'
$call = 'CALL load_food_store_seed();'
if (-not $seed.Contains($goodCheck) -or -not $seed.Contains($call)) { throw 'Seed layout changed; update the rollback test.' }
$badSeed = $seed.Substring(0, $seed.IndexOf($call)).Replace($goodCheck, '(SELECT COUNT(*) FROM products) <> 46')
$rollbackTest = $badSeed + @'

DROP PROCEDURE IF EXISTS check_rollback;
DELIMITER $$
CREATE PROCEDURE check_rollback()
BEGIN
    DECLARE failed INT DEFAULT 0;
    BEGIN
        DECLARE CONTINUE HANDLER FOR SQLEXCEPTION SET failed = 1;
        CALL load_food_store_seed();
    END;
    IF failed = 0
        OR (SELECT COUNT(*) FROM categories) <> 0
        OR (SELECT COUNT(*) FROM products) <> 0
        OR (SELECT COUNT(*) FROM recipes) <> 0
        OR (SELECT COUNT(*) FROM media_assets) <> 0
    THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Rollback test failed: a bad seed left data behind';
    END IF;
END$$
DELIMITER ;
CALL check_rollback();
DROP PROCEDURE check_rollback;
'@

$sql = @("DROP DATABASE IF EXISTS $testName;", $schema, $rollbackTest, $seed, $dev, $verify) -join "`n`n"

# Safety check: every database named in the combined file must be the test one.
$targets = [regex]::Matches($sql, '(?im)^\s*(?:DROP\s+DATABASE|CREATE\s+DATABASE|USE)\b[^;]*;')
foreach ($t in $targets) {
    if (-not $t.Value.Contains($testName)) { throw "Unsafe statement: $($t.Value)" }
}
if ($sql.Contains($mainName)) { throw "The main database name is still present. Stopping." }
Write-Host "Checked: $($targets.Count) database statements, all for food_store_test."

$file = Join-Path ([IO.Path]::GetTempPath()) 'food_store_test_reset.sql'
[IO.File]::WriteAllText($file, $sql, $utf8)

if (-not $Execute) {
    Write-Host "Not executed. Review the combined SQL here: $file"
    exit 0
}

if (-not $MySqlPath) {
    $MySqlPath = Get-ChildItem "$env:ProgramFiles\MySQL\MySQL Server *\bin\mysql.exe" -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $MySqlPath -or -not (Test-Path $MySqlPath)) { throw 'mysql.exe not found. Pass its location with -MySqlPath.' }

# Without --force, mysql stops at the first error and returns a failure code.
$p = Start-Process -FilePath $MySqlPath -NoNewWindow -Wait -PassThru -RedirectStandardInput $file -ArgumentList `
    '--no-defaults', '--host=localhost', '--user=food_store_test_app', '--password', '--default-character-set=utf8mb4', '--table'
Remove-Item $file
if ($p.ExitCode -ne 0) { throw "MySQL reported an error (exit code $($p.ExitCode)). food_store_test is incomplete; food_store was not touched." }
Write-Host 'food_store_test is ready.'
