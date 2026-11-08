#!/bin/zsh
set -euo pipefail

cd "${0:A:h}"

function build_failed() {
  local bfw_exit_code=$?
  echo
  echo "构建失败。请把本窗口中从 FAILURE 开始的内容发给我。"
  read -r "?按回车键关闭……"
  exit $bfw_exit_code
}

trap build_failed ERR

BFW_JAVA8_HOME="/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home"

if [[ ! -x "$BFW_JAVA8_HOME/bin/java" || ! -x "$BFW_JAVA8_HOME/bin/javac" ]]; then
  echo "未找到 Azul Zulu JDK 8：$BFW_JAVA8_HOME"
  echo "请先运行：brew install --cask zulu@8"
  read -r "?按回车键关闭……"
  exit 1
fi

export JAVA_HOME="$BFW_JAVA8_HOME"
export PATH="$JAVA_HOME/bin:$PATH"

echo "使用的 Java："
java -version
echo

./gradlew --no-daemon clean build

trap - ERR

echo
echo "构建完成。模组文件位于："
find build/libs -maxdepth 1 -type f -name '*.jar' -print
echo
read -r "?按回车键关闭……"
