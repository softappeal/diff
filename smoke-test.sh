set -e

snapshot=build/snapshot
args="testResources SHA-256 $snapshot"

echo -------------------------------------- java --------------------------------------
rm -f $snapshot
$javaTool $args
$javaTool $args

echo -------------------------------------- bin  --------------------------------------
rm -f $snapshot
$binTool $args
$binTool $args
