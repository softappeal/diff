version=$(git describe)

javaTool="java -jar diff-$version.jar"
binTool=./diff-$version-macosArm64.kexe

. ./smoke-test.sh
