param(
    [string]$VersionCatalogPath = (
        Join-Path $PSScriptRoot "../../gradle/libs.versions.toml"
    )
)

$ErrorActionPreference = "Stop"

$catalog = Get-Content -Raw -LiteralPath $VersionCatalogPath
$pinnedMatch = [regex]::Match(
    $catalog,
    '(?m)^geckoview\s*=\s*"(?<version>[^"]+)"\s*$'
)
if (-not $pinnedMatch.Success) {
    throw "Unable to find the GeckoView version in $VersionCatalogPath"
}

$pinnedVersion = $pinnedMatch.Groups["version"].Value
$firefoxVersions = Invoke-RestMethod `
    -Uri "https://product-details.mozilla.org/1.0/firefox_versions.json"
$stableTrain = [string]$firefoxVersions.LATEST_FIREFOX_VERSION
if ([string]::IsNullOrWhiteSpace($stableTrain)) {
    throw "Mozilla Product Details did not return LATEST_FIREFOX_VERSION"
}

# Artifacts are named <major>.<minor>.<build id>, so a dot release such as 162.0.2 is published as
# a newer 162.0 build.
$train = ($stableTrain -split '\.')[0..1] -join '.'
[xml]$metadata = (Invoke-WebRequest -UseBasicParsing `
    -Uri "https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/maven-metadata.xml"
).Content
$stableArtifacts = @(
    $metadata.metadata.versioning.versions.version |
        Where-Object { $_ -match "^$([regex]::Escape($train))\.\d+$" } |
        Sort-Object -Descending
)

if ($stableArtifacts.Count -eq 0) {
    throw "No GeckoView artifact was found for stable Firefox train $stableTrain"
}

$latestArtifact = $stableArtifacts[0]
if ($pinnedVersion -ne $latestArtifact) {
    throw (
        "GeckoView $pinnedVersion is behind Mozilla's current stable artifact " +
        "$latestArtifact. Security releases must be adopted within seven days."
    )
}

Write-Output "GeckoView $pinnedVersion matches Mozilla stable Firefox $stableTrain."
