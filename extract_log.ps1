$input = New-Object System.IO.FileStream("C:\Users\marce\Downloads\2026-12-17-4.log.gz", [System.IO.FileMode]::Open)
$gzip = New-Object System.IO.Compression.GZipStream($input, [System.IO.Compression.CompressionMode]::Decompress)
$reader = New-Object System.IO.StreamReader($gzip)
$content = $reader.ReadToEnd()
$reader.Close()
$gzip.Close()
$input.Close()
$content | Select-String -Pattern "MultiWorld|Abyss|level.dat|Generator" | Select-Object -First 100
