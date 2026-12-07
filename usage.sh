tool="java -jar build/libs/diff.jar"

$tool create     testResources SHA3-256 > build/snapshot.old
$tool create     src           SHA3-256 > build/snapshot.new

$tool print                             < build/snapshot.old
$tool duplicates                        < build/snapshot.old

$tool diff       build/snapshot.old     < build/snapshot.new
$tool diffExpDel build/snapshot.old     < build/snapshot.new
